package bo.edu.univalle.sgcp

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID

/*
 * Sprint 6 · Catálogo sin señal: el dueño crea productos y cambia nombre, descripción, precio y fotos sin conexión.
 * Reglas (las mismas que la API):
 *  - Un precio rige desde que llega al servidor, nunca desde que se escribió. Se puede programar para más adelante.
 *  - Lo ya acordado con un cliente (cotizaciones y pedidos) no cambia nunca.
 *  - Si otra persona cambió lo mismo mientras tanto, no se pisa: el dueño elige cuál queda. Campos distintos se juntan solos.
 *  - Lo que esperó más de 12 horas sin subir se confirma antes de enviarlo.
 *  - Cada cambio lleva su clave única: si la señal se corta a mitad, reenviarlo no lo aplica dos veces.
 */

object TipoCambio {
    const val CREAR = "CREAR"
    const val EDITAR = "EDITAR"
    const val PRECIO = "PRECIO"
    const val FOTO = "FOTO"
    const val QUITAR_FOTO = "QUITAR_FOTO"
    const val PORTADA = "PORTADA"
}

/** Estados de un cambio en el teléfono. */
object EstadoCambio {
    const val PENDIENTE = "PENDIENTE"
    const val ENVIANDO = "ENVIANDO"
    const val SUBIDO = "SUBIDO"
    const val CONFLICTO = "CONFLICTO"
    const val CONFIRMAR = "CONFIRMAR"
    const val RECHAZADO = "RECHAZADO"
    const val DESCARTADO = "DESCARTADO"
    /** Siguen contando para lo que se ve en la app. */
    val ABIERTOS = setOf(PENDIENTE, ENVIANDO, CONFLICTO, CONFIRMAR, RECHAZADO)
}

/** Datos del producto en un cambio: solo los campos tocados (los demás, null). Mismos nombres que la API. */
data class CamposProducto(
    val codigo: String? = null, val nombre: String? = null, val presentacion: String? = null, val unidadVenta: String? = null,
    val descripcion: String? = null, val clasificacionProductoId: String? = null
) {
    val vacio get() = listOf(codigo, nombre, presentacion, unidadVenta, descripcion, clasificacionProductoId).all { it == null }
}

/** Lo que guarda cada cambio. Los importes van como texto con punto («48.00»). */
data class DatosCambio(
    val antes: CamposProducto? = null,
    val despues: CamposProducto? = null,
    val precioAntes: String? = null,
    val precioVenta: String? = null,
    val costo: String? = null,
    /** ISO UTC; null: rige cuando se suba. */
    val rigeDesde: String? = null,
    val confirmarMargen: Boolean = false,
    /** FOTO: ruta privada del archivo. */
    val archivo: String? = null,
    /** FOTO: que quede de portada. */
    val portada: Boolean = false,
    /** FOTO y PORTADA: la portada que había en el servidor. */
    val portadaBase: String? = null,
    /** QUITAR_FOTO y PORTADA: la foto del servidor; FOTO: la que creó el servidor al subirla. */
    val fotoId: String? = null
)

/** Un campo que dos personas cambiaron distinto (respuesta CONFLICTO de la API). */
data class Choque(val campo: String = "", val etiqueta: String = "", val antes: String? = null, val tuyo: String? = null, val actual: String? = null)

// ---------- Contrato con la API ----------
data class ClasificacionDescarga(val id: String = "", val codigo: String = "", val nombre: String = "")
data class PrecioProgramado(val precioVenta: BigDecimal = BigDecimal.ZERO, val desde: String = "")
data class ProductoDescarga(
    val id: String = "", val codigo: String = "", val nombre: String = "", val presentacion: String = "", val unidadVenta: String = "",
    val descripcion: String = "", val activo: Boolean = true, val clasificacionProductoId: String = "", val clasificacion: String = "",
    val version: Int = 1, val precioVenta: BigDecimal? = null, val costoReferencia: BigDecimal? = null, val precioBase: BigDecimal? = null,
    val precioProgramado: PrecioProgramado? = null, val fotos: List<String> = emptyList()
)
data class CatalogoDescarga(
    val descargado: String = "", val plazoHoras: Int = 12, val puedePrecios: Boolean = false,
    val clasificaciones: List<ClasificacionDescarga> = emptyList(), val productos: List<ProductoDescarga> = emptyList()
)
data class CambioPeticion(
    val claveUnica: String, val productoId: String, val tipo: String, val escritoEn: String, val enviadoEn: String,
    val antes: CamposProducto? = null, val despues: CamposProducto? = null, val precioAntes: BigDecimal? = null,
    val precioVenta: BigDecimal? = null, val costoReferencia: BigDecimal? = null, val rigeDesde: String? = null,
    val confirmarMargenNoPositivo: Boolean = false, val sigueValiendo: Boolean = false
)
data class CambioRespuesta(
    val claveUnica: String = "", val estado: String = "", val productoId: String = "", val version: Int = 0, val mensaje: String = "",
    val conflictos: List<Choque> = emptyList(), val cambiadoPor: String? = null, val cambiadoEn: String? = null, val rigeDesde: String? = null
)

/** Lo que la cola necesita del servidor. La implementación real usa Retrofit; las pruebas, una falsa. */
interface ClienteCatalogo {
    suspend fun descargar(): CatalogoDescarga
    suspend fun cambio(p: CambioPeticion): CambioRespuesta
    /** Devuelve el identificador de la foto en el servidor. */
    suspend fun subirFoto(productoId: String, clave: String, bytes: ByteArray): String
    suspend fun portada(productoId: String, fotoId: String, portadaBase: String?)
    suspend fun quitarFoto(productoId: String, fotoId: String)
}

/** Lo que se ve de un producto: la base con los cambios sin subir encima. */
data class ProductoVista(
    val id: String,
    val codigo: String,
    val nombre: String,
    val presentacion: String,
    val unidad: String,
    val descripcion: String,
    val clasificacionId: String,
    val clasificacion: String,
    val activo: Boolean,
    val precio: BigDecimal?,
    val costo: BigDecimal?,
    val rigeDesde: String?,
    val programado: String?,
    val fotosServidor: List<String>,
    val fotosLocales: List<FotoLocal>,
    /** Solo existe en el teléfono (su alta todavía no subió). */
    val soloLocal: Boolean,
    val sinSubir: Int,
    /** Algún cambio espera una decisión del dueño (choque, confirmar o rechazado). */
    val atencion: Boolean
)

data class FotoLocal(val clave: String, val ruta: String, val portada: Boolean)

data class ResumenCatalogo(val subidos: Int, val atencion: Int, val pendientes: Int, val mensaje: String?, val sesionVencida: Boolean = false) {
    fun texto(): String = when {
        sesionVencida -> mensaje ?: "Tu sesión venció. Entra de nuevo con señal para subir."
        mensaje != null -> "Sin conexión: $pendientes cambio(s) siguen guardados en el teléfono y se subirán con señal."
        subidos == 0 && atencion == 0 -> "No había cambios por subir."
        atencion > 0 -> "Subidos: $subidos. Necesitan tu decisión: $atencion."
        else -> "Listo: $subidos cambio(s) subidos."
    }
}

/** Reglas puras del catálogo sin señal (sin Android): se prueban con JUnit. */
object ReglasCatalogo {
    val PLAZO_MS: Long = 12 * 60 * 60 * 1000L
    private val gson = Gson()

    fun datos(c: CambioLocal): DatosCambio = gson.fromJson(c.datos, DatosCambio::class.java) ?: DatosCambio()
    fun json(d: DatosCambio): String = gson.toJson(d)
    fun choques(c: CambioLocal): List<Choque> =
        c.conflictos?.let { gson.fromJson<List<Choque>>(it, object : TypeToken<List<Choque>>() {}.type) }.orEmpty()

    /** «48», «48,5» o «48.50» a «48.50». Null si no es un importe positivo con hasta dos decimales. */
    fun importe(texto: String): String? {
        val v = texto.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
        if (v <= BigDecimal.ZERO || v.stripTrailingZeros().scale() > 2 || v > BigDecimal("9999999999.99")) return null
        return v.setScale(2, RoundingMode.UNNECESSARY).toPlainString()
    }

    fun necesitaConfirmar(c: CambioLocal, ahora: Long): Boolean = !c.sigueValiendo && ahora - c.escritoEn > PLAZO_MS

    fun deBase(b: ProductoBase): ProductoVista = ProductoVista(
        b.id, b.codigo, b.nombre, b.presentacion, b.unidad, b.descripcion, b.clasificacionId, b.clasificacion, b.activo,
        b.precioVenta?.toBigDecimalOrNull(), b.costo?.toBigDecimalOrNull(), null, b.programado,
        b.fotos.split(',').filter { it.isNotBlank() }, emptyList(), soloLocal = false, sinSubir = 0, atencion = false
    )

    /** Aplica los cambios abiertos, en orden, sobre la base. Los productos creados en el teléfono aparecen aunque no estén en la base. */
    fun vista(base: List<ProductoBase>, clasificaciones: List<ClasificacionBase>, cambios: List<CambioLocal>): List<ProductoVista> {
        val productos = LinkedHashMap<String, ProductoVista>()
        base.forEach { productos[it.id] = deBase(it) }
        val nombreClas = clasificaciones.associate { it.id to it.nombre }
        for (c in cambios.filter { it.estado in EstadoCambio.ABIERTOS }.sortedWith(compareBy({ it.creadoEn }, { it.clave }))) {
            val d = datos(c)
            val atencion = c.estado in setOf(EstadoCambio.CONFLICTO, EstadoCambio.CONFIRMAR, EstadoCambio.RECHAZADO)
            val previo = productos[c.productoId]
            val p = when (c.tipo) {
                TipoCambio.CREAR -> {
                    val x = d.despues ?: CamposProducto()
                    ProductoVista(
                        c.productoId, x.codigo.orEmpty(), x.nombre.orEmpty(), x.presentacion.orEmpty(), x.unidadVenta ?: "kg", x.descripcion.orEmpty(),
                        x.clasificacionProductoId.orEmpty(), nombreClas[x.clasificacionProductoId].orEmpty(), true,
                        d.precioVenta?.toBigDecimalOrNull(), d.costo?.toBigDecimalOrNull(), d.rigeDesde, null, emptyList(), emptyList(),
                        soloLocal = true, sinSubir = 0, atencion = false
                    )
                }
                TipoCambio.EDITAR -> previo?.let {
                    val x = d.despues ?: CamposProducto()
                    it.copy(
                        codigo = x.codigo ?: it.codigo, nombre = x.nombre ?: it.nombre, presentacion = x.presentacion ?: it.presentacion,
                        unidad = x.unidadVenta ?: it.unidad, descripcion = x.descripcion ?: it.descripcion,
                        clasificacionId = x.clasificacionProductoId ?: it.clasificacionId,
                        clasificacion = x.clasificacionProductoId?.let { k -> nombreClas[k] } ?: it.clasificacion
                    )
                }
                TipoCambio.PRECIO -> previo?.copy(precio = d.precioVenta?.toBigDecimalOrNull() ?: previo.precio, costo = d.costo?.toBigDecimalOrNull() ?: previo.costo, rigeDesde = d.rigeDesde)
                TipoCambio.FOTO -> previo?.let { v ->
                    val foto = FotoLocal(c.clave, d.archivo.orEmpty(), d.portada)
                    v.copy(fotosLocales = if (d.portada) listOf(foto) + v.fotosLocales.map { it.copy(portada = false) } else v.fotosLocales + foto)
                }
                TipoCambio.QUITAR_FOTO -> previo?.copy(fotosServidor = previo.fotosServidor - d.fotoId.orEmpty())
                TipoCambio.PORTADA -> previo?.let { v -> d.fotoId?.let { f -> v.copy(fotosServidor = listOf(f) + (v.fotosServidor - f)) } ?: v }
                else -> previo
            } ?: continue
            productos[c.productoId] = p.copy(sinSubir = p.sinSubir + 1, atencion = p.atencion || atencion)
        }
        return productos.values.sortedBy { it.nombre.lowercase() }
    }

    /** Inicio del día siguiente a las 6:00, hora de Bolivia, en ISO UTC: para programar un precio. */
    fun mananaALas6(hoy: LocalDate = LocalDate.now(Formato.BOLIVIA)): String =
        ZonedDateTime.of(hoy.plusDays(1), LocalTime.of(6, 0), Formato.BOLIVIA).toInstant().toString()
}

/**
 * Lo que hace el dueño en el teléfono. Cada acción queda como un cambio en Room, con su clave única. Si ya hay un cambio
 * del mismo tipo para el mismo producto que todavía no se envió, se junta con él: un producto queda con un solo cambio de
 * datos y uno de precio, con lo que había en el servidor como «antes».
 */
class Catalogo(private val dao: CatalogoDao, private val reloj: () -> Long = System::currentTimeMillis) {

    suspend fun vista(): List<ProductoVista> = ReglasCatalogo.vista(dao.productos(), dao.clasificaciones(), dao.cambios())
    suspend fun producto(id: String): ProductoVista? = vista().firstOrNull { it.id == id }
    suspend fun cambios(): List<CambioLocal> = dao.cambios()
    suspend fun clasificaciones(): List<ClasificacionBase> = dao.clasificaciones()

    /** Producto nuevo. Devuelve su identificador, que es el que tendrá en el servidor. */
    suspend fun crear(campos: CamposProducto, precio: String?, costo: String?, rigeDesde: String?, confirmarMargen: Boolean): String {
        val id = UUID.randomUUID().toString()
        nuevo(id, TipoCambio.CREAR, DatosCambio(despues = campos, precioVenta = precio, costo = costo, rigeDesde = rigeDesde, confirmarMargen = confirmarMargen))
        return id
    }

    /**
     * Guarda la edición de un producto: datos y precio. En un producto que solo existe en el teléfono se corrige su alta
     * (y vuelve a quedar pendiente si el servidor la había rechazado).
     */
    suspend fun guardar(id: String, campos: CamposProducto, precio: String?, costo: String?, rigeDesde: String?, confirmarMargen: Boolean) {
        val cambios = dao.cambios()
        val alta = cambios.firstOrNull { it.productoId == id && it.tipo == TipoCambio.CREAR && it.estado in EstadoCambio.ABIERTOS && it.estado != EstadoCambio.ENVIANDO }
        if (alta != null) {
            val d = ReglasCatalogo.datos(alta)
            val x = d.despues ?: CamposProducto()
            val unido = CamposProducto(
                campos.codigo ?: x.codigo, campos.nombre ?: x.nombre, campos.presentacion ?: x.presentacion,
                campos.unidadVenta ?: x.unidadVenta, campos.descripcion ?: x.descripcion, campos.clasificacionProductoId ?: x.clasificacionProductoId
            )
            dao.guardarCambio(alta.copy(
                datos = ReglasCatalogo.json(d.copy(despues = unido, precioVenta = precio ?: d.precioVenta, costo = costo ?: d.costo, rigeDesde = rigeDesde, confirmarMargen = confirmarMargen)),
                escritoEn = reloj(), estado = EstadoCambio.PENDIENTE, mensaje = null, conflictos = null
            ))
            return
        }
        val base = dao.producto(id) ?: return
        val actual = ReglasCatalogo.vista(listOf(base), dao.clasificaciones(), cambios.filter { it.productoId == id }).first()
        // Datos: solo lo que cambió respecto de lo que se ve ahora.
        val tocados = CamposProducto(
            nombre = campos.nombre?.trim()?.takeIf { it != actual.nombre },
            presentacion = campos.presentacion?.trim()?.takeIf { it != actual.presentacion },
            descripcion = campos.descripcion?.takeIf { it != actual.descripcion }
        )
        if (!tocados.vacio) {
            val abierto = cambios.lastOrNull { it.productoId == id && it.tipo == TipoCambio.EDITAR && it.estado == EstadoCambio.PENDIENTE }
            if (abierto != null) {
                val d = ReglasCatalogo.datos(abierto)
                val a = d.antes ?: CamposProducto()
                val x = d.despues ?: CamposProducto()
                // Lo que había en el servidor queda como «antes»; si un campo vuelve a su valor original, ya no es un cambio.
                val antes = CamposProducto(nombre = a.nombre ?: tocados.nombre?.let { base.nombre }, presentacion = a.presentacion ?: tocados.presentacion?.let { base.presentacion }, descripcion = a.descripcion ?: tocados.descripcion?.let { base.descripcion })
                val despues = CamposProducto(
                    nombre = (tocados.nombre ?: x.nombre)?.takeIf { it != antes.nombre },
                    presentacion = (tocados.presentacion ?: x.presentacion)?.takeIf { it != antes.presentacion },
                    descripcion = (tocados.descripcion ?: x.descripcion)?.takeIf { it != antes.descripcion }
                )
                if (despues.vacio) dao.quitarCambio(abierto.clave)
                else dao.guardarCambio(abierto.copy(datos = ReglasCatalogo.json(d.copy(antes = antes, despues = despues)), escritoEn = reloj()))
            } else {
                val antes = CamposProducto(
                    nombre = tocados.nombre?.let { actual.nombre }, presentacion = tocados.presentacion?.let { actual.presentacion },
                    descripcion = tocados.descripcion?.let { actual.descripcion }
                )
                nuevo(id, TipoCambio.EDITAR, DatosCambio(antes = antes, despues = tocados))
            }
        }
        // Precio: se compara con lo que se ve ahora.
        val nuevoPrecio = precio?.toBigDecimalOrNull()
        val nuevoCosto = costo?.toBigDecimalOrNull()
        val cambiaPrecio = nuevoPrecio != null && (actual.precio == null || nuevoPrecio.compareTo(actual.precio) != 0)
        val cambiaCosto = nuevoCosto != null && (actual.costo == null || nuevoCosto.compareTo(actual.costo) != 0)
        val cambiaInicio = rigeDesde != actual.rigeDesde && (cambiaPrecio || cambiaCosto || actual.rigeDesde != null)
        if (nuevoPrecio != null && (cambiaPrecio || cambiaCosto || cambiaInicio)) {
            val abierto = cambios.lastOrNull { it.productoId == id && it.tipo == TipoCambio.PRECIO && it.estado == EstadoCambio.PENDIENTE }
            if (abierto != null) {
                val d = ReglasCatalogo.datos(abierto)
                if (base.precioBase != null && nuevoPrecio.compareTo(base.precioBase.toBigDecimal()) == 0 && (nuevoCosto == null || base.costo?.toBigDecimalOrNull()?.compareTo(nuevoCosto) == 0) && rigeDesde == null)
                    dao.quitarCambio(abierto.clave)
                else dao.guardarCambio(abierto.copy(datos = ReglasCatalogo.json(d.copy(precioVenta = precio, costo = costo, rigeDesde = rigeDesde, confirmarMargen = confirmarMargen)), escritoEn = reloj()))
            } else nuevo(id, TipoCambio.PRECIO, DatosCambio(precioAntes = base.precioBase, precioVenta = precio, costo = costo, rigeDesde = rigeDesde, confirmarMargen = confirmarMargen))
        }
    }

    suspend fun agregarFoto(productoId: String, ruta: String, portada: Boolean) {
        val base = dao.producto(productoId)
        nuevo(productoId, TipoCambio.FOTO, DatosCambio(archivo = ruta, portada = portada, portadaBase = base?.fotos?.split(',')?.firstOrNull { it.isNotBlank() }))
    }

    /** Quita una foto: si todavía no subió, se borra del teléfono; si ya está en el servidor, queda el cambio para quitarla. */
    suspend fun quitarFoto(productoId: String, foto: String, esLocal: Boolean): String? {
        if (esLocal) {
            val c = dao.cambio(foto) ?: return null
            if (c.estado == EstadoCambio.ENVIANDO) return null
            dao.quitarCambio(foto)
            return ReglasCatalogo.datos(c).archivo
        }
        nuevo(productoId, TipoCambio.QUITAR_FOTO, DatosCambio(fotoId = foto))
        return null
    }

    suspend fun portada(productoId: String, fotoId: String) {
        val base = dao.producto(productoId)
        nuevo(productoId, TipoCambio.PORTADA, DatosCambio(fotoId = fotoId, portadaBase = base?.fotos?.split(',')?.firstOrNull { it.isNotBlank() }))
    }

    /** CONFIRMAR: sigue valiendo, se sube en el próximo envío. */
    suspend fun sigueValiendo(clave: String) {
        val c = dao.cambio(clave) ?: return
        dao.guardarCambio(c.copy(estado = EstadoCambio.PENDIENTE, sigueValiendo = true, mensaje = null))
    }

    /**
     * Descarta un cambio que espera decisión (o queda «el de ahora» en un choque). Si era el alta de un producto, se descarta
     * también todo lo que se hizo sobre ese producto. Devuelve las fotos del teléfono que ya no se usan, para borrarlas.
     */
    suspend fun descartar(clave: String): List<String> {
        val c = dao.cambio(clave) ?: return emptyList()
        val afectados = if (c.tipo == TipoCambio.CREAR) dao.cambios().filter { it.productoId == c.productoId && it.estado in EstadoCambio.ABIERTOS } else listOf(c)
        val fotos = mutableListOf<String>()
        for (x in afectados) {
            val d = ReglasCatalogo.datos(x)
            // Una foto ya subida cuya portada chocó queda subida: solo no se cambia la portada.
            val estado = if (x.tipo == TipoCambio.FOTO && d.fotoId != null) EstadoCambio.SUBIDO else EstadoCambio.DESCARTADO
            if (x.tipo == TipoCambio.FOTO && d.fotoId == null) d.archivo?.let(fotos::add)
            dao.guardarCambio(x.copy(estado = estado, mensaje = if (estado == EstadoCambio.SUBIDO) "Subida sin cambiar la portada." else "Descartado en el teléfono."))
        }
        return fotos
    }

    /**
     * En un choque, el dueño elige «el mío»: con el catálogo recién descargado, se vuelve a escribir el cambio tomando lo
     * que hay ahora como «antes». Mantiene la hora en que se escribió y no vuelve a pedir confirmación.
     */
    suspend fun quedarseConElMio(clave: String) {
        val c = dao.cambio(clave) ?: return
        val d = ReglasCatalogo.datos(c)
        val base = dao.producto(c.productoId)
        val nuevoDatos = when (c.tipo) {
            TipoCambio.EDITAR -> {
                val x = d.despues ?: CamposProducto()
                d.copy(antes = CamposProducto(
                    codigo = x.codigo?.let { base?.codigo }, nombre = x.nombre?.let { base?.nombre }, presentacion = x.presentacion?.let { base?.presentacion },
                    unidadVenta = x.unidadVenta?.let { base?.unidad }, descripcion = x.descripcion?.let { base?.descripcion },
                    clasificacionProductoId = x.clasificacionProductoId?.let { base?.clasificacionId }
                ))
            }
            TipoCambio.PRECIO -> d.copy(precioAntes = base?.precioBase)
            TipoCambio.FOTO, TipoCambio.PORTADA -> d.copy(portadaBase = null)
            else -> d
        }
        dao.guardarCambio(c.copy(estado = EstadoCambio.DESCARTADO, mensaje = "Reemplazado por tu decisión."))
        dao.guardarCambio(c.copy(clave = UUID.randomUUID().toString(), datos = ReglasCatalogo.json(nuevoDatos), estado = EstadoCambio.PENDIENTE,
            mensaje = null, conflictos = null, sigueValiendo = true, creadoEn = siguienteOrden()))
    }

    private suspend fun nuevo(productoId: String, tipo: String, datos: DatosCambio) {
        dao.guardarCambio(CambioLocal(UUID.randomUUID().toString(), productoId, tipo, ReglasCatalogo.json(datos), reloj(), siguienteOrden(), EstadoCambio.PENDIENTE, null, null, false))
    }

    /**
     * El orden de subida: la hora, pero siempre mayor que la del último cambio. Dos cambios en el mismo milisegundo (el alta
     * de un producto y su foto) o un reloj que retrocede no pueden invertir el orden: la foto nunca sube antes que su producto.
     */
    private suspend fun siguienteOrden(): Long = maxOf(reloj(), (dao.cambios().maxOfOrNull { it.creadoEn } ?: 0L) + 1)

    /** Guarda la descarga como base nueva. */
    suspend fun guardarDescarga(d: CatalogoDescarga) {
        dao.reemplazarBase(
            d.productos.map {
                ProductoBase(
                    it.id, it.codigo, it.nombre, it.presentacion, it.unidadVenta, it.descripcion, it.activo, it.clasificacionProductoId, it.clasificacion,
                    it.version, it.precioVenta?.toPlainString(), it.costoReferencia?.toPlainString(), it.precioBase?.toPlainString(),
                    it.precioProgramado?.let { p -> "${Montos.bs(p.precioVenta.toDouble())} desde ${Formato.bolivia(p.desde)}" },
                    it.fotos.joinToString(",")
                )
            },
            d.clasificaciones.map { ClasificacionBase(it.id, it.codigo, it.nombre) }
        )
        dao.limpiar(reloj() - 7L * 24 * 60 * 60 * 1000)
    }
}

/**
 * El invocador: toma los cambios en el orden en que se hicieron y los sube uno por uno. Sin señal o sin sesión se detiene
 * y conserva el orden. Si el alta de un producto no subió, lo que se hizo sobre ese producto espera.
 */
class ColaCatalogo(
    private val dao: CatalogoDao,
    private val cliente: ClienteCatalogo,
    private val leerFoto: (String) -> ByteArray,
    private val reloj: () -> Long = System::currentTimeMillis
) {
    private val candado = Mutex()
    val catalogo = Catalogo(dao, reloj)

    suspend fun descargar() = catalogo.guardarDescarga(cliente.descargar())

    suspend fun sincronizar(): ResumenCatalogo = candado.withLock {
        for (c in dao.cambiosEn(EstadoCambio.ENVIANDO)) dao.guardarCambio(c.copy(estado = EstadoCambio.PENDIENTE))
        var subidos = 0
        var atencion = 0
        var mensaje: String? = null
        var vencida = false
        // Productos cuya alta no subió: lo demás sobre ellos espera.
        val enEspera = dao.cambios().filter { it.tipo == TipoCambio.CREAR && it.estado in setOf(EstadoCambio.CONFLICTO, EstadoCambio.CONFIRMAR, EstadoCambio.RECHAZADO) }
            .map { it.productoId }.toMutableSet()
        for (c in dao.cambiosEn(EstadoCambio.PENDIENTE)) {
            if (c.productoId in enEspera) continue
            if (ReglasCatalogo.necesitaConfirmar(c, reloj())) {
                dao.guardarCambio(c.copy(estado = EstadoCambio.CONFIRMAR, mensaje = "Esto lo escribiste el ${Formato.bolivia(Instant.ofEpochMilli(c.escritoEn).toString())}. ¿Sigue valiendo?"))
                atencion++
                if (c.tipo == TipoCambio.CREAR) enEspera += c.productoId
                continue
            }
            dao.guardarCambio(c.copy(estado = EstadoCambio.ENVIANDO))
            val r = try { Resultado.Listo(enviar(c)) } catch (e: Throwable) { Resultado.Fallo(Red.traducir(e)) }
            when (r) {
                is Resultado.Listo -> {
                    dao.guardarCambio(r.cambio)
                    if (r.cambio.estado == EstadoCambio.SUBIDO) subidos++ else {
                        atencion++
                        if (c.tipo == TipoCambio.CREAR) enEspera += c.productoId
                    }
                }
                is Resultado.Fallo -> {
                    val f = r.fallo
                    // Sin red, sin sesión o el servidor caído: queda pendiente y no se intentan los siguientes, para no desordenarlos.
                    if (f.sinConexion || f.sesionVencida || f.estado >= 500) {
                        dao.guardarCambio(c.copy(estado = EstadoCambio.PENDIENTE))
                        if (f.sesionVencida) { vencida = true; mensaje = "Tu sesión venció. Vuelve a iniciar sesión para subir tus cambios." }
                        else mensaje = f.message
                        break
                    }
                    dao.guardarCambio(c.copy(estado = EstadoCambio.RECHAZADO, mensaje = f.message))
                    atencion++
                    if (c.tipo == TipoCambio.CREAR) enEspera += c.productoId
                }
            }
        }
        // Con algo subido, la base se actualiza para que lo que se ve sea lo del servidor.
        if (subidos > 0 && mensaje == null) runCatching { descargar() }
        ResumenCatalogo(subidos, atencion, dao.sinSubir(), mensaje, vencida)
    }

    private sealed interface Resultado {
        data class Listo(val cambio: CambioLocal) : Resultado
        data class Fallo(val fallo: FalloApi) : Resultado
    }

    /** Envía un cambio y devuelve cómo queda. Los errores de red o de la API salen como excepción. */
    private suspend fun enviar(c: CambioLocal): CambioLocal {
        val d = ReglasCatalogo.datos(c)
        return when (c.tipo) {
            TipoCambio.CREAR, TipoCambio.EDITAR, TipoCambio.PRECIO -> {
                val r = cliente.cambio(
                    CambioPeticion(
                        claveUnica = c.clave, productoId = c.productoId, tipo = c.tipo,
                        escritoEn = Instant.ofEpochMilli(c.escritoEn).toString(), enviadoEn = Instant.ofEpochMilli(reloj()).toString(),
                        antes = d.antes, despues = d.despues, precioAntes = d.precioAntes?.toBigDecimalOrNull(),
                        precioVenta = d.precioVenta?.toBigDecimalOrNull(), costoReferencia = d.costo?.toBigDecimalOrNull(), rigeDesde = d.rigeDesde,
                        confirmarMargenNoPositivo = d.confirmarMargen, sigueValiendo = c.sigueValiendo
                    )
                )
                when (r.estado) {
                    "APLICADO", "YA_APLICADO" -> c.copy(estado = EstadoCambio.SUBIDO, mensaje = r.mensaje, conflictos = null)
                    "CONFLICTO" -> c.copy(estado = EstadoCambio.CONFLICTO, mensaje = r.mensaje, conflictos = Gson().toJson(r.conflictos))
                    "CONFIRMAR" -> c.copy(estado = EstadoCambio.CONFIRMAR, mensaje = r.mensaje)
                    else -> c.copy(estado = EstadoCambio.RECHAZADO, mensaje = r.mensaje.ifBlank { "Respuesta desconocida: ${r.estado}" })
                }
            }
            TipoCambio.FOTO -> {
                // Si ya subió (y lo que chocó fue la portada), no se vuelve a subir.
                val id = d.fotoId ?: cliente.subirFoto(c.productoId, c.clave, leerFoto(d.archivo ?: error("La foto ya no está en el teléfono.")))
                val conId = c.copy(datos = ReglasCatalogo.json(d.copy(fotoId = id)))
                if (!d.portada) return conId.copy(estado = EstadoCambio.SUBIDO, mensaje = "Foto subida.")
                dao.guardarCambio(conId)
                portada(conId, id, d.portadaBase, "Foto subida de portada.")
            }
            TipoCambio.PORTADA -> portada(c, d.fotoId.orEmpty(), d.portadaBase, "Portada cambiada.")
            TipoCambio.QUITAR_FOTO -> {
                try { cliente.quitarFoto(c.productoId, d.fotoId.orEmpty()) } catch (e: Throwable) {
                    val f = Red.traducir(e)
                    if (f.estado != 404) throw f
                }
                c.copy(estado = EstadoCambio.SUBIDO, mensaje = "Foto quitada.")
            }
            else -> c.copy(estado = EstadoCambio.RECHAZADO, mensaje = "Cambio desconocido.")
        }
    }

    private suspend fun portada(c: CambioLocal, fotoId: String, base: String?, listo: String): CambioLocal = try {
        cliente.portada(c.productoId, fotoId, base)
        c.copy(estado = EstadoCambio.SUBIDO, mensaje = listo)
    } catch (e: Throwable) {
        val f = Red.traducir(e)
        if (f.codigo != "PORTADA_CAMBIADA") throw f
        c.copy(estado = EstadoCambio.CONFLICTO, mensaje = f.message,
            conflictos = Gson().toJson(listOf(Choque("Portada", "Foto de portada", tuyo = "La foto que elegiste", actual = "La que puso otra persona"))))
    }
}
