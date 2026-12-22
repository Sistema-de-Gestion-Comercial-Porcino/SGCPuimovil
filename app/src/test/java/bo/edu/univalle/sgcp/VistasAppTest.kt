package bo.edu.univalle.sgcp

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToLog
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Sprint 6 · Recorrido de pantallas contra una API real, con capturas para revisar el diseño sin emulador.
 * Solo corre si se indica la API: SGCP_API_PRUEBA=http://127.0.0.1:5181/api/v1/ (con el escenario de demostración).
 * Las capturas quedan en app/build/outputs/roborazzi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class VistasAppTest {
    @get:Rule val regla = createComposeRule()

    private val api = System.getenv("SGCP_API_PRUEBA")
    private val carpeta = System.getenv("SGCP_CAPTURAS") ?: "build/outputs/roborazzi"
    private val claveAdmin = System.getenv("SGCP_CLAVE_ADMIN") ?: "CambiaEstaClave2026"
    /** Clave de las cuentas que la prueba crea para sí (dueña y compradora). */
    private val clavePrueba = "Prueba-App-2026!"

    private class EnMemoria : GuardaSesion {
        var s: SesionGuardada? = null
        override fun guardar(sesion: SesionGuardada) { s = sesion }
        override fun leer() = s
        override fun borrar() { s = null }
    }

    private lateinit var estado: EstadoApp

    @Before
    fun preparar() {
        assumeTrue("Sin SGCP_API_PRUEBA: se omite el recorrido contra la API", api != null)
        // La biblioteca nativa de Robolectric (gráficos y SQLite) se carga aquí, en el hilo de la prueba: si la carga primero un
        // hilo de Room, no encuentra las clases de Java y el proceso se cae.
        android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888).apply { copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4)) }.recycle()
        Red.urlBase = api!!
        Red.token = null
        // La base del teléfono es única en el proceso: lo que dejó una prueba (una captura por enviar) no debe verse en la siguiente.
        val base = BaseLocal.obtener(ApplicationProvider.getApplicationContext())
        kotlin.concurrent.thread { base.clearAllTables() }.join()
        estado = EstadoApp(ApplicationProvider.getApplicationContext(), EnMemoria())
    }

    private fun entrar(login: String, clave: String) {
        val r = runBlocking { Red.api.acceder(AccesoPeticion(login, clave, Red.dispositivo("14"))) }
        regla.runOnIdle { estado.entrar(r) }
    }

    private fun esperar(texto: String, ms: Long = 15_000) {
        try {
            regla.waitUntil(ms) { Thread.sleep(50); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); regla.onAllNodes(hasText(texto, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: Throwable) {
            regla.onRoot().captureRoboImage("$carpeta/error-${texto.take(12)}.png")
            regla.onRoot(useUnmergedTree = true).printToLog("SGCP")
            throw e
        }
        regla.waitForIdle()
    }

    private fun esperarQue(ms: Long = 20_000, condicion: () -> Boolean) {
        regla.waitUntil(ms) { Thread.sleep(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); condicion() }
        regla.waitForIdle()
    }

    private fun captura(nombre: String, pausa: Long = 300) {
        Thread.sleep(pausa); regla.waitForIdle()
        regla.onRoot().captureRoboImage("$carpeta/$nombre.png")
    }

    private fun mostrar() = regla.setContent { TemaSgcp { AppSgcp(estado) {} } }

    @Test
    fun acceso() {
        mostrar()
        esperar("Bienvenido")
        captura("app-01-acceso")
    }

    @Test
    fun administracion() {
        entrar("admin", claveAdmin)
        mostrar()
        esperar("NECESITA TU ATENCIÓN")
        captura("app-02-inicio-admin")
        regla.runOnIdle { estado.elegirPestana(Pestana.SECCIONES) }
        esperar("Por avisar")
        captura("app-03-secciones")
        regla.runOnIdle { estado.ir(Pantalla.DeSeccion(Seccion.POR_AVISAR)) }
        esperar("Mandar por WhatsApp")
        captura("app-04-por-avisar")
        regla.runOnIdle { estado.atras(); estado.ir(Pantalla.DeSeccion(Seccion.NEGOCIO)) }
        esperar("Últimos 12 meses".uppercase())
        captura("app-05-negocio")
        regla.runOnIdle { estado.atras(); estado.ir(Pantalla.DeSeccion(Seccion.PEDIDOS)) }
        esperar("PED-0")
        captura("app-06-pedidos")
        val id = runBlocking { Red.api.pedidos(estadoEntrega = "DESPACHADA").elementos.firstOrNull() ?: Red.api.pedidos().elementos.first() }
        regla.runOnIdle { estado.ir(Pantalla.PedidoDetalle(id.id, id.codigo)) }
        esperar("SEGUIMIENTO")
        captura("app-07-pedido")
        regla.runOnIdle { estado.elegirPestana(Pestana.BUSCAR) }
        regla.waitForIdle()
        captura("app-08-buscar")
    }

    @Test
    fun ventas() {
        entrar("ventas.demo", "Demo-Sgcp-2026!")
        mostrar()
        esperar("NECESITA TU ATENCIÓN")
        captura("app-09-inicio-ventas")
        regla.runOnIdle { estado.ir(Pantalla.DeSeccion(Seccion.ATENCION)) }
        esperar("Atención a clientes")
        captura("app-10-atencion")
    }

    @Test
    fun almacen() {
        entrar("almacen.demo", "Demo-Sgcp-2026!")
        mostrar()
        esperar("Ir a".uppercase())
        captura("app-11-inicio-almacen")
        regla.runOnIdle { estado.ir(Pantalla.DeSeccion(Seccion.EXISTENCIAS)) }
        esperar("Lote")
        captura("app-12-existencias")
    }

    @Test
    fun comprador() {
        entrar(cuentaCompradora(), clavePrueba)
        mostrar()
        esperar("Costilla")
        captura("app-13-tienda", 2500)
        val costilla = runBlocking { Red.api.tienda().first { it.nombre.startsWith("Costilla") } }
        regla.runOnIdle { estado.ir(Pantalla.Producto(costilla.id, costilla.nombre)) }
        esperar("Agregar a mi selección")
        captura("app-14-producto", 2500)
        regla.runOnIdle {
            estado.seleccion.clear()
            estado.seleccion.add(ItemSeleccion(costilla, 2.5))
            estado.elegirPestana(Pestana.SELECCION)
        }
        esperar("Pedir cotización")
        captura("app-15-seleccion", 1500)
        regla.runOnIdle { estado.elegirPestana(Pestana.MIS_PEDIDOS) }
        esperar("PED-0")
        captura("app-16-mis-pedidos")
        val pedido = runBlocking { Red.api.pedidos().elementos.first() }
        regla.runOnIdle { estado.ir(Pantalla.PedidoDetalle(pedido.id, pedido.codigo)) }
        esperar("Productos".uppercase())
        captura("app-17-mi-pedido")
        regla.runOnIdle { estado.elegirPestana(Pestana.CUENTA) }
        esperar("SESIONES ABIERTAS")
        captura("app-18-cuenta")
    }

    @Test
    fun reparto() {
        entrar("reparto.demo", "Demo-Sgcp-2026!")
        asegurarEntregaDespachada()
        senal(true) // en Robolectric la red por omisión no dice que tenga internet
        mostrar()
        esperar("Descargar mis entregas")
        captura("app-19-reparto")
        // La descarga real se probó en el teléfono (Sprint 3); aquí se carga lo que devuelve mis-entregas directo en Room.
        val r = runBlocking { ConexionReparto.crear(api!!).misEntregas("Bearer ${Red.token}").body()!! }
        assumeTrue("Sin entregas despachadas para reparto.demo", r.entregas.isNotEmpty())
        val dao = BaseLocal.obtener(ApplicationProvider.getApplicationContext()).reparto()
        runBlocking {
            dao.reemplazarDescarga(r.entregas.map { e ->
                EntregaLocal(e.id, e.version, e.pedido, e.rutaId, e.cliente, e.direccion.orEmpty(), e.telefono.orEmpty(), e.fechaPrevista,
                    r.detalles.filter { it.pedidoId == e.pedidoId }.joinToString("\n") { "• ${it.producto}: ${it.cantidadConfirmada.stripTrailingZeros().toPlainString()} ${it.unidad}" },
                    System.currentTimeMillis())
            })
        }
        regla.runOnIdle { estado.elegirPestana(Pestana.CUENTA) }
        regla.waitForIdle()
        regla.runOnIdle { estado.elegirPestana(Pestana.REPARTO) }
        esperar("Registrar recepción")
        captura("app-20-reparto-entregas")
        regla.onAllNodes(hasText("Registrar recepción"))[0].performClick()
        esperar("Quién recibe")
        captura("app-21-registrar-recepcion")
    }

    /** El comprador arma su selección y pide la cotización tocando el botón: la solicitud llega a la API. */
    @Test
    fun compradorPideCotizacion() {
        entrar(cuentaCompradora(), clavePrueba)
        val antes = runBlocking { Red.api.cotizaciones().elementos.map { it.codigo }.toSet() }
        val costilla = runBlocking { Red.api.tienda().first { it.nombre.startsWith("Costilla") } }
        mostrar()
        esperar("Costilla")
        regla.runOnIdle { estado.seleccion.clear(); estado.seleccion.add(ItemSeleccion(costilla, 1.5)); estado.elegirPestana(Pestana.SELECCION) }
        esperar("Pedir cotización")
        regla.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Pedir cotización"))
        regla.onNode(hasText("Pedir cotización")).performClick()
        esperarQue { runBlocking { Red.api.cotizaciones().elementos.any { it.codigo !in antes } } }
        esperar("COT-")
        captura("app-22-cotizacion-pedida", 1500)
        regla.runOnIdle { check(estado.seleccion.isEmpty()) { "La selección debía vaciarse después de pedir la cotización." } }
    }

    /** El repartidor registra la recepción en la pantalla de captura y la cola la envía a la API real. */
    @Test
    fun repartoRegistraYEnvia() {
        entrar("reparto.demo", "Demo-Sgcp-2026!")
        asegurarEntregaDespachada()
        senal(true) // en Robolectric la red por omisión no dice que tenga internet
        val contexto = ApplicationProvider.getApplicationContext<android.content.Context>()
        val r = runBlocking { ConexionReparto.crear(api!!).misEntregas("Bearer ${Red.token}").body()!! }
        assumeTrue("Sin entregas despachadas para reparto.demo", r.entregas.isNotEmpty())
        val dao = BaseLocal.obtener(contexto).reparto()
        runBlocking {
            dao.reemplazarDescarga(r.entregas.map { e ->
                EntregaLocal(e.id, e.version, e.pedido, e.rutaId, e.cliente, e.direccion.orEmpty(), e.telefono.orEmpty(), e.fechaPrevista,
                    r.detalles.filter { it.pedidoId == e.pedidoId }.joinToString("\n") { "• ${it.producto}: ${it.cantidadConfirmada.stripTrailingZeros().toPlainString()} ${it.unidad}" },
                    System.currentTimeMillis())
            })
        }
        val entrega = r.entregas.first()
        // Sin cámara en la prueba: la foto «tomada» se deja en el borrador, igual que la guarda la cámara.
        val foto = java.io.File(contexto.filesDir, "evidencia-prueba.jpg")
        android.graphics.Bitmap.createBitmap(320, 240, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(180, 90, 80)) }
            .compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, foto.outputStream())
        Borradores.guardar(contexto, BorradorRecepcion(entrega.id, fotos = listOf(foto.path)))
        mostrar()
        regla.runOnIdle { estado.elegirPestana(Pestana.REPARTO) }
        esperar("Registrar recepción")
        regla.onAllNodes(hasText("Registrar recepción"))[0].performClick()
        esperar("Quién recibe")
        regla.onNode(hasSetTextAction() and hasText("Quién recibe")).performTextInput("María Quispe")
        // El peso que se pidió: la prueba no depende de qué entrega le tocó (uno distinto quedaría fuera de la tolerancia).
        val peso = r.detalles.filter { it.pedidoId == entrega.pedidoId }.sumOf { it.cantidadConfirmada }.stripTrailingZeros().toPlainString()
        regla.onNode(hasSetTextAction() and hasText("Peso recibido")).performTextInput(peso)
        regla.onNode(hasText("Conforme")).performClick()
        captura("app-23-captura-llena", 800)
        regla.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Guardar recepción"))
        regla.onNode(hasText("Guardar recepción")).performClick()
        val pendientes = AlmacenPendientesRoom(dao)
        esperarQue(30_000) { runBlocking { pendientes.todas().any { it.entregaId == entrega.id && it.estado == Confirmada.nombre } } }
        val enviada = runBlocking { pendientes.todas().first { it.entregaId == entrega.id } }
        check(enviada.recepcionId != null) { "La API debía devolver el id de la recepción." }
        esperar(entrega.pedido)
        captura("app-24-recepcion-enviada", 800)
    }

    private var redOriginal: android.net.NetworkInfo? = null

    /** Quita o devuelve la señal como la ve CentroReparto.hayRed (la red activa de Android). */
    @Suppress("DEPRECATION")
    private fun senal(hay: Boolean) {
        val gestor = ApplicationProvider.getApplicationContext<android.content.Context>().getSystemService(android.net.ConnectivityManager::class.java)
        val sombra = org.robolectric.Shadows.shadowOf(gestor)
        if (redOriginal == null) redOriginal = gestor.activeNetworkInfo
        sombra.setActiveNetworkInfo(if (hay) redOriginal else null)
        if (hay) gestor.activeNetwork?.let { red ->
            val capacidades = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
            org.robolectric.Shadows.shadowOf(capacidades).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            sombra.setNetworkCapabilities(red, capacidades)
        }
        check(CentroReparto.hayRed(ApplicationProvider.getApplicationContext()) == hay) { "No se pudo simular la señal: $hay" }
    }

    /** Llamada directa a la API (como la web), con o sin sesión. Devuelve el código y el cuerpo. */
    private fun llamar(metodo: String, ruta: String, json: String? = null, token: String? = null): Pair<Int, String> {
        val c = java.net.URL(api + ruta).openConnection() as java.net.HttpURLConnection
        c.requestMethod = metodo
        c.setRequestProperty("Content-Type", "application/json")
        token?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        if (json != null) { c.doOutput = true; c.outputStream.use { it.write(json.toByteArray()) } }
        val codigo = c.responseCode
        val cuerpo = (if (codigo < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        c.disconnect()
        return codigo to cuerpo
    }

    private fun json(vararg pares: Pair<String, Any?>) = org.json.JSONObject().apply { pares.forEach { (k, v) -> put(k, v) } }.toString()

    private fun tokenAdmin() = runBlocking { Red.api.acceder(AccesoPeticion("admin", claveAdmin, Red.dispositivo("14"))) }.token

    private fun existe(login: String) = llamar("POST", "auth/login", json("login" to login, "clave" to clavePrueba)).first == 200

    /**
     * La cuenta de la dueña para la prueba. No se da por hecha ninguna cuenta salvo la del administrador (la que crea la
     * instalación): si no existe, el administrador la crea con el rol PROPIETARIO, como lo haría desde la web.
     */
    private fun cuentaDuena(): String {
        val login = "prueba.app.duena"
        if (existe(login)) return login
        val admin = tokenAdmin()
        val roles = org.json.JSONArray(llamar("GET", "roles", token = admin).second)
        val rol = (0 until roles.length()).map { roles.getJSONObject(it) }.first { it.getString("nombre") == "PROPIETARIO" }.getString("id")
        val (codigo, cuerpo) = llamar("POST", "usuarios", json("nombre" to "Dueña (prueba de la app)", "login" to login,
            "correo" to "$login@sgcp.local", "telefono" to "70000000", "clave" to clavePrueba, "roles" to org.json.JSONArray(listOf(rol))), admin)
        check(codigo == 201) { "No se pudo crear la cuenta de prueba $login: $codigo $cuerpo" }
        return login
    }

    /**
     * La compradora para la prueba: se registra sola (como cualquier cliente desde la tienda) y, si todavía no tiene pedidos,
     * el administrador le arma uno de costilla (cotización aceptada y pedido al contado) para que «Mis pedidos» tenga algo.
     */
    private fun cuentaCompradora(): String {
        val login = "prueba.app.compradora"
        val nombre = "Compradora prueba app"
        if (!existe(login)) {
            val (codigo, cuerpo) = llamar("POST", "auth/registro-comprador", json("nombre" to nombre, "login" to login,
                "correo" to "$login@sgcp.local", "clave" to clavePrueba, "telefono" to "70000001"))
            check(codigo == 201) { "No se pudo registrar la compradora de prueba: $codigo $cuerpo" }
        }
        val propio = runBlocking { Red.api.acceder(AccesoPeticion(login, clavePrueba, Red.dispositivo("14"))) }.token
        if (org.json.JSONObject(llamar("GET", "pedidos", token = propio).second).getJSONArray("elementos").length() > 0) return login
        val admin = tokenAdmin()
        val cliente = org.json.JSONObject(llamar("GET", "clientes?busqueda=" + java.net.URLEncoder.encode(nombre, "UTF-8"), token = admin).second)
            .getJSONArray("elementos").getJSONObject(0).getString("id")
        val costilla = runBlocking { Red.api.tienda().first { it.nombre.startsWith("Costilla") } }
        val linea = org.json.JSONObject(json("productoId" to costilla.id, "cantidad" to 2, "unidad" to costilla.unidadVenta, "precioUnitario" to costilla.precio))
        val manana = java.time.Instant.now().plus(java.time.Duration.ofDays(1)).toString()
        val (c1, cot) = llamar("POST", "cotizaciones", json("clienteId" to cliente, "canal" to "WHATSAPP", "vigenteHasta" to manana,
            "detalles" to org.json.JSONArray(listOf(linea))), admin)
        check(c1 == 201) { "No se pudo crear la cotización de prueba: $c1 $cot" }
        val id = org.json.JSONObject(cot).getString("id")
        check(llamar("POST", "cotizaciones/$id/presentar", "{}", admin).first < 300 && llamar("POST", "cotizaciones/$id/aceptar", "{}", admin).first < 300) { "No se pudo aceptar la cotización de prueba" }
        val (c2, ped) = llamar("POST", "pedidos", json("cotizacionId" to id, "condicionPago" to "CONTADO", "fechaComprometida" to manana), admin)
        check(c2 == 201) { "No se pudo crear el pedido de prueba: $c2 $ped" }
        return login
    }

    private fun lista(cuerpo: String): org.json.JSONArray =
        if (cuerpo.trimStart().startsWith("[")) org.json.JSONArray(cuerpo) else org.json.JSONObject(cuerpo).getJSONArray("elementos")

    /**
     * Cada corrida de repartoRegistraYEnvia entrega (y gasta) una entrega despachada. Si a reparto.demo no le queda ninguna, el
     * administrador prepara una como en la web: un pedido de un producto con stock, pagado al contado, en una ruta de reparto.demo
     * y despachado. Así la prueba se puede repetir sin depender de lo que dejó la anterior.
     */
    private fun asegurarEntregaDespachada() {
        if (org.json.JSONObject(llamar("GET", "mis-entregas", token = Red.token).second).getJSONArray("entregas").length() > 0) return
        val admin = tokenAdmin()
        val repartidor = lista(llamar("GET", "usuarios?busqueda=reparto.demo", token = admin).second).getJSONObject(0).getString("id")
        val (cc, cli) = llamar("POST", "clientes", json("nombre" to "Cliente reparto prueba app", "tipo" to "Restaurante", "telefono" to "70000002",
            "direccion" to "Calle de prueba 123", "identificacionFiscal" to "", "tipoDocumento" to "SIN_ESPECIFICAR", "condicionHabitual" to "CONTADO",
            "observaciones" to "Creado por la prueba de la app"), admin)
        check(cc == 201) { "No se pudo crear el cliente de reparto: $cc $cli" }
        val cliente = org.json.JSONObject(cli).getString("id")
        val producto = runBlocking { Red.api.tienda() }.firstOrNull { it.disponible && it.precio > 0 } ?: error("Ningún producto con stock para preparar una entrega")
        val manana = java.time.Instant.now().plus(java.time.Duration.ofDays(1)).toString()
        val linea = org.json.JSONObject(json("productoId" to producto.id, "cantidad" to 1, "unidad" to producto.unidadVenta, "precioUnitario" to producto.precio))
        val (c1, cot) = llamar("POST", "cotizaciones", json("clienteId" to cliente, "canal" to "LOCAL", "vigenteHasta" to manana, "detalles" to org.json.JSONArray(listOf(linea))), admin)
        check(c1 == 201) { "No se pudo crear la cotización de reparto: $c1 $cot" }
        val cotizacion = org.json.JSONObject(cot).getString("id")
        llamar("POST", "cotizaciones/$cotizacion/presentar", "{}", admin); llamar("POST", "cotizaciones/$cotizacion/aceptar", "{}", admin)
        val (c2, ped) = llamar("POST", "pedidos", json("cotizacionId" to cotizacion, "condicionPago" to "CONTADO", "fechaComprometida" to manana), admin)
        check(c2 == 201) { "No se pudo crear el pedido de reparto: $c2 $ped" }
        val pedido = org.json.JSONObject(ped).getString("id")
        // Con una API anterior a la v6.1.19 la condición de contado no la registra la confirmación.
        if (lista(llamar("GET", "pedidos/$pedido/condiciones-pago", token = admin).second).length() == 0)
            llamar("POST", "pedidos/$pedido/condiciones-pago", json("modalidad" to "CONTADO", "importeAutorizado" to 0), admin)
        val deuda = org.json.JSONObject(llamar("GET", "saldos?pedidoId=$pedido", token = admin).second).getDouble("total")
        val (c3, pago) = llamar("POST", "pagos", json("clienteId" to cliente, "importe" to deuda, "medio" to "Efectivo", "pedidoId" to pedido,
            "fecha" to java.time.Instant.now().minusSeconds(60).toString()), admin)
        check(c3 == 201) { "No se pudo registrar el pago de reparto: $c3 $pago" }
        val transportes = lista(llamar("GET", "transportes", token = admin).second)
        val transporte = (0 until transportes.length()).map { transportes.getJSONObject(it) }.firstOrNull { it.optString("codigo") == "TR-APP" }?.getString("id")
            ?: llamar("POST", "transportes", json("codigo" to "TR-APP", "modalidad" to "PROPIO", "transportista" to "Reparto de prueba", "contacto" to "70000003",
                "placa" to "APP-001", "descripcionVehiculo" to "Vehículo de la prueba de la app", "conservacion" to "Conservadora con hielo"), admin)
                .let { (c, t) -> check(c == 201) { "No se pudo crear el transporte: $c $t" }; org.json.JSONObject(t).getString("id") }
        val (c4, ruta) = llamar("POST", "rutas", json("transporteId" to transporte, "responsableId" to repartidor,
            "fecha" to java.time.Instant.now().plusSeconds(3600).toString(), "zona" to "Centro"), admin)
        check(c4 == 201) { "No se pudo crear la ruta: $c4 $ruta" }
        val (c5, ent) = llamar("POST", "entregas", json("pedidoId" to pedido, "responsableId" to repartidor, "rutaId" to org.json.JSONObject(ruta).getString("id"),
            "modalidad" to "DOMICILIO", "fechaPrevista" to manana), admin)
        check(c5 == 201) { "No se pudo preparar la entrega: $c5 $ent" }
        val (c6, desp) = llamar("POST", "entregas/${org.json.JSONObject(ent).getString("id")}/despachar", "{}", admin)
        check(c6 < 300) { "No se pudo despachar la entrega: $c6 $desp" }
    }

    /** POST directo a la API con otra sesión (la web de Finanzas o Administración). */
    private fun postComo(token: String, ruta: String, json: String): Int {
        val c = java.net.URL(api + ruta).openConnection() as java.net.HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("Authorization", "Bearer $token")
        c.outputStream.use { it.write(json.toByteArray()) }
        return c.responseCode.also { c.disconnect() }
    }

    /**
     * Sprint 6 · El viernes de la costilla, en pantallas: la dueña descarga su catálogo, se queda sin señal, sube el precio
     * de la costilla y cambia el de otro producto que Administración también cambió desde la web. Al volver la señal, la
     * costilla sube (rige desde ese momento) y el otro queda para que ella decida.
     */
    @Test
    fun duenaCatalogoSinSenal() {
        val contexto = ApplicationProvider.getApplicationContext<android.content.Context>()
        val admin = tokenAdmin()
        entrar(cuentaDuena(), clavePrueba)
        senal(true)
        runBlocking { CentroCatalogo.descargar(contexto) }
        val catalogo = CentroCatalogo.cola(contexto).catalogo
        val productos = runBlocking { catalogo.vista() }.filter { it.precio != null && it.costo != null && it.activo }
        val costilla = productos.first { it.nombre.startsWith("Costilla") }
        val otro = productos.first { it.id != costilla.id }
        val precioCostilla = costilla.precio!!.add(java.math.BigDecimal("5.00"))
        val precioOtroWeb = otro.precio!!.add(java.math.BigDecimal("1.00"))
        val precioOtroApp = otro.precio!!.add(java.math.BigDecimal("2.00"))

        senal(false)
        mostrar()
        regla.runOnIdle { estado.ir(Pantalla.DeSeccion(Seccion.CATALOGO)) }
        esperar("Sin señal")
        esperar(costilla.nombre)
        captura("app-25-catalogo-sin-senal")

        regla.runOnIdle { estado.ir(Pantalla.EditarProducto(costilla.id)) }
        esperar("Precio de venta")
        regla.onNode(hasSetTextAction() and hasText("Precio de venta (Bs)")).performTextReplacement(precioCostilla.toPlainString().replace('.', ','))
        captura("app-26-editar-sin-senal", 600)
        regla.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Guardar cambios"))
        regla.onNode(hasText("Guardar cambios")).performClick()
        esperar("1 sin subir")
        // El otro producto, también sin señal (desde la lógica: la pantalla ya se probó con la costilla).
        runBlocking { catalogo.guardar(otro.id, CamposProducto(nombre = otro.nombre, presentacion = otro.presentacion, descripcion = otro.descripcion), precioOtroApp.toPlainString(), null, null, false) }
        regla.runOnIdle { estado.atras() }
        regla.waitForIdle()
        regla.runOnIdle { estado.ir(Pantalla.DeSeccion(Seccion.CATALOGO)) }
        esperar("2 sin subir")
        captura("app-27-catalogo-dos-sin-subir", 600)
        check(runBlocking { Red.api.catalogoSinSenal() }.productos.first { it.id == costilla.id }.precioVenta!!.compareTo(costilla.precio) == 0) { "Sin señal, el servidor no debía cambiar." }

        // Mientras tanto, Administración cambia el precio del otro desde la web.
        val codigo = postComo(admin, "productos/${otro.id}/precios",
            """{"costoReferencia":${otro.costo!!.toPlainString()},"precioVenta":${precioOtroWeb.toPlainString()},"vigenteDesde":"${java.time.Instant.now()}","confirmarMargenNoPositivo":false}""")
        check(codigo in 200..299) { "La web debía poder abrir el precio: $codigo" }

        // Vuelve la señal.
        senal(true)
        val resumen = runBlocking { CentroCatalogo.sincronizar(contexto) }!!
        check(resumen.subidos == 1 && resumen.atencion == 1) { "Se esperaba 1 subido y 1 por decidir: $resumen" }
        val servidor = runBlocking { Red.api.catalogoSinSenal() }.productos
        check(servidor.first { it.id == costilla.id }.precioVenta!!.compareTo(precioCostilla) == 0) { "La costilla debía quedar en $precioCostilla" }
        check(servidor.first { it.id == otro.id }.precioVenta!!.compareTo(precioOtroWeb) == 0) { "El precio de la web no se debía pisar." }
        regla.runOnIdle { estado.atras() }
        regla.waitForIdle()
        regla.runOnIdle { estado.ir(Pantalla.DeSeccion(Seccion.CATALOGO)) }
        esperar("1 por decidir")
        esperar("NECESITAN TU DECISIÓN")
        esperar("¿Cuál queda?")
        captura("app-28-catalogo-elegir", 800)

        // Ella elige «el mío»: se descarga lo de ahora y se reenvía.
        regla.onNode(hasText("Dejar el mío")).performClick()
        esperarQue(30_000) { runBlocking { Red.api.catalogoSinSenal() }.productos.first { it.id == otro.id }.precioVenta!!.compareTo(precioOtroApp) == 0 }
        esperar("Todo subido")
        captura("app-29-catalogo-todo-subido", 800)
    }
}
