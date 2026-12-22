package bo.edu.univalle.sgcp

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.gson.JsonParser
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.math.BigDecimal

/**
 * Sprint 6 · Catálogo del dueño sin señal: Room real en memoria y un servidor falso con las mismas reglas que la API
 * (clave única, «antes» contra lo actual, 12 horas, código duplicado).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogoSinSenalTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var base: BaseLocal
    private lateinit var servidor: ServidorFalso
    private lateinit var cola: ColaCatalogo
    private var ahora = 1_766_400_000_000L // 22/12/2025 10:40 UTC
    private val hora = 60 * 60 * 1000L

    /** Servidor con un producto (costilla, Bs 45) y las reglas de la API. */
    private class ServidorFalso {
        data class Prod(var codigo: String, var nombre: String, var presentacion: String, var descripcion: String, var precio: BigDecimal?, var version: Int = 1, val fotos: MutableList<String> = mutableListOf())
        val productos = linkedMapOf("p1" to Prod("COST", "Costilla", "Pieza", "", BigDecimal("45.00")))
        val aplicados = mutableMapOf<String, CambioPeticion>()
        val fotosPorClave = mutableMapOf<String, String>()
        var conSenal = true
        /** Aplica el cambio pero la respuesta se pierde (la señal se corta justo después). */
        var cortarDespuesDeAplicar = false
        var pedidos = 0

        private fun sinSenal(): Nothing = throw FalloApi(0, null, "Sin conexión con el servidor.")

        val cliente = object : ClienteCatalogo {
            override suspend fun descargar(): CatalogoDescarga {
                if (!conSenal) sinSenal()
                return CatalogoDescarga(
                    "", 12, true, listOf(ClasificacionDescarga("c1", "CERDO", "Cerdo")),
                    productos.map { (id, p) -> ProductoDescarga(id, p.codigo, p.nombre, p.presentacion, "kg", p.descripcion, true, "c1", "Cerdo", p.version, p.precio, BigDecimal("30.00"), p.precio, null, p.fotos.toList()) }
                )
            }

            override suspend fun cambio(p: CambioPeticion): CambioRespuesta {
                if (!conSenal) sinSenal()
                pedidos++
                if (p.claveUnica in aplicados) return CambioRespuesta(p.claveUnica, "YA_APLICADO", p.productoId, mensaje = "Ya estaba aplicado.")
                val escrito = java.time.Instant.parse(p.escritoEn).toEpochMilli()
                val enviado = java.time.Instant.parse(p.enviadoEn).toEpochMilli()
                if (enviado - escrito > 12 * 60 * 60 * 1000L && !p.sigueValiendo) return CambioRespuesta(p.claveUnica, "CONFIRMAR", p.productoId, mensaje = "¿Sigue valiendo?")
                val r = when (p.tipo) {
                    "CREAR" -> {
                        val d = p.despues!!
                        if (productos.values.any { it.codigo == d.codigo }) throw FalloApi(409, "CODIGO_DUPLICADO", "Ya existe un producto con el código ${d.codigo}.")
                        productos[p.productoId] = Prod(d.codigo!!, d.nombre!!, d.presentacion!!, d.descripcion.orEmpty(), p.precioVenta)
                        CambioRespuesta(p.claveUnica, "APLICADO", p.productoId, 1, "Producto creado.")
                    }
                    "EDITAR" -> {
                        val x = productos.getValue(p.productoId)
                        val a = p.antes!!; val d = p.despues!!
                        val choques = buildList {
                            if (d.nombre != null && d.nombre != x.nombre && a.nombre != x.nombre) add(Choque("Nombre", "Nombre", a.nombre, d.nombre, x.nombre))
                            if (d.descripcion != null && d.descripcion != x.descripcion && a.descripcion != x.descripcion) add(Choque("Descripcion", "Descripción", a.descripcion, d.descripcion, x.descripcion))
                        }
                        if (choques.isNotEmpty()) return CambioRespuesta(p.claveUnica, "CONFLICTO", p.productoId, x.version, "Cambiaron lo mismo.", choques)
                        d.nombre?.let { x.nombre = it }; d.presentacion?.let { x.presentacion = it }; d.descripcion?.let { x.descripcion = it }
                        x.version++
                        CambioRespuesta(p.claveUnica, "APLICADO", p.productoId, x.version, "Datos actualizados.")
                    }
                    else -> {
                        val x = productos.getValue(p.productoId)
                        if (x.precio?.compareTo(p.precioAntes) != 0)
                            return CambioRespuesta(p.claveUnica, "CONFLICTO", p.productoId, x.version, "Otra persona puso Bs ${x.precio}.", listOf(Choque("PrecioVenta", "Precio", p.precioAntes?.toPlainString(), p.precioVenta?.toPlainString(), x.precio?.toPlainString())))
                        x.precio = p.precioVenta
                        CambioRespuesta(p.claveUnica, "APLICADO", p.productoId, x.version, "Precio Bs ${p.precioVenta}, rige desde que llegó.")
                    }
                }
                aplicados[p.claveUnica] = p
                if (cortarDespuesDeAplicar) { cortarDespuesDeAplicar = false; sinSenal() }
                return r
            }

            override suspend fun subirFoto(productoId: String, clave: String, bytes: ByteArray): String {
                if (!conSenal) sinSenal()
                return fotosPorClave.getOrPut(clave) { "f${fotosPorClave.size + 1}".also { productos.getValue(productoId).fotos += it } }
            }

            override suspend fun portada(productoId: String, fotoId: String, portadaBase: String?) {
                if (!conSenal) sinSenal()
                val fotos = productos.getValue(productoId).fotos
                val actual = fotos.firstOrNull()
                if (actual != portadaBase && actual != fotoId) throw FalloApi(409, "PORTADA_CAMBIADA", "Cambiaron la portada.")
                fotos.remove(fotoId); fotos.add(0, fotoId)
            }

            override suspend fun quitarFoto(productoId: String, fotoId: String) {
                if (!conSenal) sinSenal()
                if (!productos.getValue(productoId).fotos.remove(fotoId)) throw FalloApi(404, "NO_ENCONTRADO", "No existe.")
            }
        }
    }

    @Before fun preparar() = runTest {
        base = Room.inMemoryDatabaseBuilder(context, BaseLocal::class.java).allowMainThreadQueries().build()
        servidor = ServidorFalso()
        cola = ColaCatalogo(base.catalogo(), servidor.cliente, { ByteArray(10) }, { ahora })
        cola.descargar()
    }

    @After fun cerrar() = base.close()

    private val catalogo get() = cola.catalogo
    private suspend fun cambios() = base.catalogo().cambios()
    private suspend fun costilla() = catalogo.producto("p1")!!

    @Test fun elViernesDeLaCostilla_elPrecioSeGuardaEnElTelefonoYRigeAlSubir() = runTest {
        servidor.conSenal = false
        catalogo.guardar("p1", CamposProducto(nombre = "Costilla", presentacion = "Pieza", descripcion = ""), "50.00", null, null, false)
        // En el teléfono ya se ve el precio nuevo, marcado como sin subir; en el servidor sigue el de antes.
        assertEquals(BigDecimal("50.00"), costilla().precio)
        assertEquals(1, costilla().sinSubir)
        assertEquals(BigDecimal("45.00"), servidor.productos.getValue("p1").precio)

        val sinRed = cola.sincronizar()
        assertNotNull(sinRed.mensaje)
        assertEquals(EstadoCambio.PENDIENTE, cambios().single().estado)

        ahora += 3 * hora // a la 1 de la tarde vuelve la señal
        servidor.conSenal = true
        val r = cola.sincronizar()
        assertEquals(1, r.subidos)
        assertEquals(BigDecimal("50.00"), servidor.productos.getValue("p1").precio)
        assertEquals(EstadoCambio.SUBIDO, cambios().single().estado)
        assertEquals(0, costilla().sinSubir)
        assertEquals("45.00", servidor.aplicados.values.single().precioAntes?.toPlainString())
    }

    @Test fun variasEdicionesSinSenalQuedanEnUnSoloCambioYVolverAlOriginalLoQuita() = runTest {
        catalogo.guardar("p1", CamposProducto(nombre = "Costilla de cerdo", presentacion = "Pieza", descripcion = ""), null, null, null, false)
        catalogo.guardar("p1", CamposProducto(nombre = "Costilla ahumada", presentacion = "Pieza", descripcion = "Ahumada en leña"), null, null, null, false)
        val editar = cambios().single()
        val d = ReglasCatalogo.datos(editar)
        assertEquals("Costilla", d.antes?.nombre)
        assertEquals("", d.antes?.descripcion)
        assertEquals("Costilla ahumada", d.despues?.nombre)
        assertEquals("Ahumada en leña", d.despues?.descripcion)
        assertNull("La presentación no se tocó", d.despues?.presentacion)

        catalogo.guardar("p1", CamposProducto(nombre = "Costilla", presentacion = "Pieza", descripcion = ""), null, null, null, false)
        assertTrue("Volver a lo del servidor deja de ser un cambio", cambios().isEmpty())

        catalogo.guardar("p1", CamposProducto(nombre = "Costilla", presentacion = "Pieza", descripcion = ""), "52.00", null, null, false)
        catalogo.guardar("p1", CamposProducto(nombre = "Costilla", presentacion = "Pieza", descripcion = ""), "45.00", null, null, false)
        assertTrue("Volver al precio del servidor también", cambios().isEmpty())
    }

    @Test fun siOtraPersonaCambioElPrecioNoSePisaYElDuenoElige() = runTest {
        catalogo.guardar("p1", CamposProducto(nombre = "Costilla", presentacion = "Pieza", descripcion = ""), "50.00", null, null, false)
        servidor.productos.getValue("p1").precio = BigDecimal("44.00") // Finanzas lo cambió desde la web
        val r = cola.sincronizar()
        assertEquals(1, r.atencion)
        val c = cambios().single()
        assertEquals(EstadoCambio.CONFLICTO, c.estado)
        assertEquals("44.00", ReglasCatalogo.choques(c).single().actual)
        assertEquals(BigDecimal("44.00"), servidor.productos.getValue("p1").precio)
        assertTrue(costilla().atencion)

        // «Dejar el mío»: se descarga lo de ahora y se reenvía sobre eso.
        cola.descargar()
        catalogo.quedarseConElMio(c.clave)
        val nuevo = cambios().single { it.estado == EstadoCambio.PENDIENTE }
        assertEquals("44.00", ReglasCatalogo.datos(nuevo).precioAntes)
        assertTrue(nuevo.sigueValiendo)
        assertEquals(1, cola.sincronizar().subidos)
        assertEquals(BigDecimal("50.00"), servidor.productos.getValue("p1").precio)
    }

    @Test fun dejarElDeAhoraDescartaElCambio() = runTest {
        catalogo.guardar("p1", CamposProducto(nombre = "Costilla", presentacion = "Pieza", descripcion = "Mía"), null, null, null, false)
        servidor.productos.getValue("p1").descripcion = "De la web"
        cola.sincronizar()
        val c = cambios().single()
        assertEquals(EstadoCambio.CONFLICTO, c.estado)
        catalogo.descartar(c.clave)
        assertEquals(EstadoCambio.DESCARTADO, cambios().single().estado)
        assertEquals("De la web", servidor.productos.getValue("p1").descripcion)
        assertEquals(0, cola.sincronizar().subidos)
    }

    @Test fun loQueEsperoMasDe12HorasSeConfirmaAntesDeSubir() = runTest {
        catalogo.guardar("p1", CamposProducto(nombre = "Costilla", presentacion = "Pieza", descripcion = ""), "50.00", null, null, false)
        ahora += 13 * hora
        val r = cola.sincronizar()
        assertEquals(1, r.atencion)
        assertEquals(EstadoCambio.CONFIRMAR, cambios().single().estado)
        assertEquals("No se envió nada al servidor", 0, servidor.pedidos)

        catalogo.sigueValiendo(cambios().single().clave)
        assertEquals(1, cola.sincronizar().subidos)
        assertEquals(BigDecimal("50.00"), servidor.productos.getValue("p1").precio)
    }

    @Test fun siLaSenalSeCortaDespuesDeAplicarElReenvioNoLoAplicaDosVeces() = runTest {
        catalogo.guardar("p1", CamposProducto(nombre = "Costilla", presentacion = "Pieza", descripcion = ""), "50.00", null, null, false)
        servidor.cortarDespuesDeAplicar = true
        assertNotNull(cola.sincronizar().mensaje)
        assertEquals(EstadoCambio.PENDIENTE, cambios().single().estado)
        assertEquals(1, cola.sincronizar().subidos)
        assertEquals(1, servidor.aplicados.size)
        assertEquals("Ya estaba aplicado.", cambios().single().mensaje)
    }

    @Test fun productoNuevoConFotoSinSenalYCodigoRepetido() = runTest {
        servidor.conSenal = false
        val id = catalogo.crear(CamposProducto("COST", "Chuleta", "Bandeja", "kg", "", "c1"), "38.00", "25.00", null, false)
        catalogo.agregarFoto(id, File(context.filesDir, "f.jpg").path, portada = true)
        val nuevo = catalogo.producto(id)!!
        assertTrue(nuevo.soloLocal)
        assertEquals(1, nuevo.fotosLocales.size)
        assertEquals(2, nuevo.sinSubir)

        servidor.conSenal = true
        cola.sincronizar()
        val alta = cambios().single { it.tipo == TipoCambio.CREAR }
        assertEquals(EstadoCambio.RECHAZADO, alta.estado)
        assertEquals("La foto espera a que el producto exista", EstadoCambio.PENDIENTE, cambios().single { it.tipo == TipoCambio.FOTO }.estado)

        // Corrige el código: el alta vuelve a quedar pendiente y sube con su foto.
        catalogo.guardar(id, CamposProducto(codigo = "CHUL", nombre = "Chuleta", presentacion = "Bandeja", unidadVenta = "kg", descripcion = "", clasificacionProductoId = "c1"), "38.00", "25.00", null, false)
        assertEquals(EstadoCambio.PENDIENTE, cambios().single { it.tipo == TipoCambio.CREAR }.estado)
        val r = cola.sincronizar()
        assertEquals(2, r.subidos)
        assertEquals("CHUL", servidor.productos.getValue(id).codigo)
        assertEquals(listOf("f1"), servidor.productos.getValue(id).fotos)
        assertEquals("El servidor usó el identificador del teléfono", false, catalogo.producto(id)!!.soloLocal)
    }

    @Test fun descartarUnAltaDescartaTodoLoDeEseProductoYDevuelveSusFotos() = runTest {
        val id = catalogo.crear(CamposProducto("NUEVO", "Lomo", "Pieza", "kg", "", "c1"), null, null, null, false)
        val ruta = File(context.filesDir, "lomo.jpg").path
        catalogo.agregarFoto(id, ruta, portada = false)
        assertEquals(listOf(ruta), catalogo.descartar(cambios().single { it.tipo == TipoCambio.CREAR }.clave))
        assertTrue(cambios().all { it.estado == EstadoCambio.DESCARTADO })
        assertNull(catalogo.producto(id))
    }

    @Test fun quitarUnaFotoQueYaNoEstaCuentaComoHecho() = runTest {
        servidor.productos.getValue("p1").fotos += "f9"
        cola.descargar()
        catalogo.quitarFoto("p1", "f9", esLocal = false)
        assertEquals(emptyList<String>(), costilla().fotosServidor)
        servidor.productos.getValue("p1").fotos.clear() // alguien ya la quitó desde la web
        assertEquals(1, cola.sincronizar().subidos)
        assertEquals(EstadoCambio.SUBIDO, cambios().single().estado)
    }

    @Test fun siCambiaronLaPortadaMientrasTantoElDuenoDecide() = runTest {
        servidor.productos.getValue("p1").fotos += listOf("f1", "f2", "f3")
        cola.descargar()
        catalogo.portada("p1", "f3")
        assertEquals("f3", costilla().fotosServidor.first())
        servidor.productos.getValue("p1").fotos.apply { remove("f2"); add(0, "f2") } // desde la web pusieron otra
        cola.sincronizar()
        assertEquals(EstadoCambio.CONFLICTO, cambios().single().estado)
        assertEquals("f2", servidor.productos.getValue("p1").fotos.first())
    }

    @Test fun enElMismoMilisegundoLaFotoNuncaQuedaAntesQueSuProducto() = runTest {
        // El reloj no avanza: sin un orden propio, el desempate por clave al azar ponía a veces la foto primero.
        val ids = (1..15).map { n ->
            catalogo.crear(CamposProducto("N$n", "Nuevo $n", "Pieza", "kg", "", "c1"), null, null, null, false)
                .also { catalogo.agregarFoto(it, File(context.filesDir, "n$n.jpg").path, portada = true) }
        }
        val orden = base.catalogo().cambiosEn(EstadoCambio.PENDIENTE)
        ids.forEach { id ->
            val alta = orden.indexOfFirst { it.productoId == id && it.tipo == TipoCambio.CREAR }
            val foto = orden.indexOfFirst { it.productoId == id && it.tipo == TipoCambio.FOTO }
            assertTrue("La foto de $id va después de su alta", alta in 0 until foto)
        }
        assertTrue(ids.all { catalogo.producto(it)!!.fotosLocales.size == 1 })
        assertEquals(30, cola.sincronizar().subidos)
    }

    @Test fun importesYResumen() {
        assertEquals("48.00", ReglasCatalogo.importe("48"))
        assertEquals("48.50", ReglasCatalogo.importe("48,5"))
        assertNull(ReglasCatalogo.importe("48,555"))
        assertNull(ReglasCatalogo.importe("-3"))
        assertNull(ReglasCatalogo.importe("abc"))
        assertTrue(ResumenCatalogo(0, 0, 2, "sin red").texto().contains("2 cambio(s)"))
        assertTrue(ReglasCatalogo.mananaALas6(java.time.LocalDate.of(2026, 12, 22)) == "2026-12-23T10:00:00Z")
    }

    /** Un teléfono con la versión anterior (solo reparto) actualiza la app: sus capturas sin enviar siguen ahí. */
    @Test fun laMigracion1a2ConservaLoDelRepartidor() {
        val nombre = "migracion-catalogo.db"
        context.deleteDatabase(nombre)
        val esquema = JsonParser.parseString(File("schemas/bo.edu.univalle.sgcp.BaseLocal/1.json").readText()).asJsonObject.getAsJsonObject("database")
        val viejo = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(nombre).apply { parentFile?.mkdirs() }, null)
        esquema.getAsJsonArray("entities").forEach { e ->
            val o = e.asJsonObject
            val tabla = o.get("tableName").asString
            viejo.execSQL(o.get("createSql").asString.replace("\${TABLE_NAME}", tabla))
            o.getAsJsonArray("indices")?.forEach { i -> viejo.execSQL(i.asJsonObject.get("createSql").asString.replace("\${TABLE_NAME}", tabla)) }
        }
        esquema.getAsJsonArray("setupQueries").forEach { viejo.execSQL(it.asString) }
        viejo.execSQL("INSERT INTO entregas (id, version, pedido, rutaId, cliente, direccion, telefono, fechaPrevista, productos, descargadaEn) VALUES ('e1', 1, 'PED-001', NULL, 'Ana', 'Calle 1', '700', '2026-12-22', '[]', 0)")
        viejo.version = 1
        viejo.close()

        val nueva = Room.databaseBuilder(context, BaseLocal::class.java, nombre).addMigrations(MIGRACION_1_2).allowMainThreadQueries().build()
        val c = nueva.openHelper.writableDatabase.query("SELECT COUNT(*) FROM entregas")
        c.moveToFirst()
        assertEquals(1, c.getInt(0))
        c.close()
        val t = nueva.openHelper.writableDatabase.query("SELECT COUNT(*) FROM catalogo_cambios")
        t.moveToFirst()
        assertEquals(0, t.getInt(0))
        t.close()
        nueva.close()
    }
}
