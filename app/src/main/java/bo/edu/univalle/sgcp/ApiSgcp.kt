package bo.edu.univalle.sgcp

import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

/*
 * Sprint 6 · Contrato de SGCPapi que usa la app para todos los perfiles (README de SGCPapi).
 * Cada campo tiene valor por defecto: así Gson usa el constructor vacío y un campo que la API no manda queda
 * con un valor válido en lugar de null.
 */

/** La API pagina de a 10, 20, 50 o 100. */
data class Paginado<T>(val elementos: List<T> = emptyList(), val pagina: Int = 1, val totalPaginas: Int = 1, val totalRegistros: Int = 0)

// ---------- Acceso y cuenta ----------
data class RegistroPeticion(val nombre: String, val login: String, val correo: String, val clave: String, val telefono: String?, val recibirOfertas: Boolean)
data class SesionCuenta(val id: String = "", val inicio: String = "", val expira: String = "", val dispositivo: String = "", val actual: Boolean = false)
data class Cuenta(
    val id: String = "", val nombre: String = "", val login: String = "", val correo: String = "", val creadoEn: String = "",
    val ultimoAcceso: String? = null, val comprador: Boolean = false, val recibeOfertas: Boolean = false, val sesiones: List<SesionCuenta> = emptyList()
)
data class SesionesCerradas(val cerradas: Int = 0, val incluyeActual: Boolean = false)
data class CambiarClavePeticion(val actual: String, val nueva: String)
data class PreferenciasPeticion(val recibeOfertas: Boolean)

// ---------- Inicio y búsqueda ----------
data class Cobrado(val hoy: Double = 0.0)
data class Vendido(val hoy: Double = 0.0, val pedidos: Int = 0)
data class PorCobrar(val total: Double = 0.0, val vencido: Double = 0.0, val clientes: Int = 0, val clientesVencidos: Int = 0)
data class Operacion(val pedidosHoy: Int = 0, val sinPreparar: Int = 0, val entregasPendientes: Int = 0, val entregasObservadas: Int = 0)
data class Inventario(val kgDisponibles: Double = 0.0, val unidadesDisponibles: Double = 0.0, val lotesConStock: Int = 0, val lotesBloqueados: Int = 0)
data class Tablero(
    val hoy: String = "", val cobrado: Cobrado? = null, val vendido: Vendido? = null, val porCobrar: PorCobrar? = null,
    val operacion: Operacion? = null, val inventario: Inventario? = null
)
data class ResultadoBusqueda(val tipo: String = "", val id: String = "", val codigo: String = "", val titulo: String = "", val detalle: String = "")

// ---------- Ventas ----------
data class CotizacionFila(
    val id: String = "", val codigo: String = "", val version: Int = 1, val estado: String = "", val fecha: String = "",
    val vigenteHasta: String? = null, val pendienteRevision: Boolean = false, val clienteId: String = "", val cliente: String = ""
)
data class LineaCotizacion(val productoId: String = "", val producto: String = "", val cantidad: Double = 0.0, val unidad: String = "", val precioUnitario: Double = 0.0, val subtotal: Double = 0.0)
data class Cotizacion(
    val id: String = "", val codigo: String = "", val version: Int = 1, val fecha: String = "", val vigenteHasta: String? = null,
    val pendienteRevision: Boolean = false, val canal: String = "", val cupon: String = "", val estado: String = "", val motivoRespuesta: String = "",
    val clienteId: String = "", val cliente: String = "", val pedidoId: String? = null, val total: Double = 0.0, val detalles: List<LineaCotizacion> = emptyList()
)
data class PedidoFila(
    val id: String = "", val codigo: String = "", val fecha: String = "", val fechaComprometida: String? = null, val estadoComercial: String = "",
    val estadoPreparacion: String = "", val estadoEntrega: String = "", val clienteId: String = "", val cliente: String = ""
)
data class LineaPedido(
    val productoId: String = "", val producto: String = "", val cantidadSolicitada: Double = 0.0, val cantidadConfirmada: Double = 0.0,
    val unidad: String = "", val precioAcordado: Double = 0.0, val estado: String = "", val subtotal: Double = 0.0, val falta: Double = 0.0
)
data class Pedido(
    val id: String = "", val codigo: String = "", val fecha: String = "", val fechaComprometida: String? = null, val estadoComercial: String = "",
    val estadoPreparacion: String = "", val estadoEntrega: String = "", val entregaId: String? = null, val condicionPago: String = "",
    val clienteId: String = "", val cliente: String = "", val cotizacionId: String? = null, val cotizacion: String? = null,
    val motivoCancelacion: String = "", val descuentoFidelidad: Double = 0.0, val descuentoCupon: Double = 0.0,
    val codigoSeguimiento: String? = null, val total: Double = 0.0, val detalles: List<LineaPedido> = emptyList(),
    /** Lo que restan fidelización, oferta, cupón o un acuerdo (API v6.1.19). Con una API anterior llega 0 y se muestra el total como antes. */
    val descuentos: Double = 0.0
) {
    /** Lo que el cliente paga por el pedido: el total de productos menos los descuentos. */
    val totalAPagar: Double get() = total - descuentos
}
data class Cliente(
    val id: String = "", val nombre: String = "", val tipo: String = "", val identificacionFiscal: String = "", val telefono: String = "",
    val direccion: String = "", val correo: String = "", val condicionHabitual: String = "", val activo: Boolean = true,
    val observaciones: String = "", val recibeOfertas: Boolean = false
)
data class MensajePendiente(
    val clave: String = "", val tipo: String = "", val referencia: String = "", val clienteId: String? = null, val cliente: String = "",
    val telefono: String = "", val detalle: String = "", val desde: String? = null, val mensaje: String = "", val enlaceWhatsApp: String? = null, val ir: String? = null
)
data class MensajeEnviadoPeticion(val clave: String, val referencia: String, val clienteId: String?, val omitido: Boolean = false)
data class Atencion(
    val id: String = "", val clienteId: String = "", val cliente: String = "", val telefono: String = "", val tema: String = "", val mensaje: String = "",
    val prefiereLlamada: Boolean = false, val estado: String = "", val creadaEn: String = "", val atendidaEn: String? = null, val respuesta: String = ""
)
data class AtenderPeticion(val respuesta: String)
data class AvisoDisponibilidad(
    val id: String = "", val productoId: String = "", val producto: String = "", val unidad: String = "", val clienteId: String = "",
    val cliente: String = "", val telefono: String = "", val creadoEn: String = "", val cancelado: Boolean = false, val disponibleAhora: Boolean = false
)

// ---------- Finanzas ----------
data class Recordatorio(
    val pedidoId: String = "", val pedido: String = "", val clienteId: String = "", val cliente: String = "", val telefono: String = "",
    val vencimiento: String? = null, val saldo: Double = 0.0, val estado: String = "", val diasVencido: Int = 0, val mensaje: String = "", val enlaceWhatsApp: String? = null
)
data class NotaVenta(val id: String = "", val codigo: String = "", val pedidoId: String = "", val clienteId: String = "", val nombreCliente: String = "", val fecha: String = "", val total: Double = 0.0, val anulada: Boolean = false)
data class MesNegocio(val mes: String = "", val nombre: String = "", val vendido: Double = 0.0, val cobrado: Double = 0.0, val pedidos: Int = 0)
data class ResumenMes(val nombre: String = "", val enCurso: Boolean = false, val vendido: Double = 0.0, val pedidos: Int = 0, val cobrado: Double = 0.0, val comparado: String = "", val vendidoAnterior: Double = 0.0, val texto: String = "")
data class MasVendido(val productoId: String = "", val producto: String = "", val unidad: String = "", val cantidad: Double = 0.0, val importe: Double = 0.0, val pedidos: Int = 0)
data class MejorCliente(val clienteId: String = "", val cliente: String = "", val telefono: String = "", val importe: Double = 0.0, val pedidos: Int = 0, val ultimaCompra: String? = null)
data class ProductoQuieto(val productoId: String = "", val nombre: String = "", val unidad: String = "", val cantidad: Double = 0.0)
data class Negocio(
    val meses: List<MesNegocio> = emptyList(), val resumen: ResumenMes = ResumenMes(), val porCobrar: Double = 0.0, val porCobrarVencido: Double = 0.0,
    val dias: Int = 30, val masVendidos: List<MasVendido> = emptyList(), val mejoresClientes: List<MejorCliente> = emptyList(), val sinMovimiento: List<ProductoQuieto> = emptyList()
)

// ---------- Almacén, producción y entregas ----------
data class StockBajo(val productoId: String = "", val codigo: String = "", val nombre: String = "", val unidad: String = "", val minimo: Double = 0.0, val disponible: Double = 0.0, val falta: Double = 0.0, val enProduccion: Double = 0.0, val agotado: Boolean = false)
data class Existencia(
    val id: String = "", val productoId: String = "", val producto: String = "", val lote: String = "", val unidad: String = "", val ubicacion: String = "",
    val cantidadFisica: Double = 0.0, val reservada: Double = 0.0, val estado: String = "", val vencimiento: String? = null
)
data class PedidoPorProducir(val pedidoId: String = "", val pedido: String = "", val cliente: String = "", val fechaComprometida: String? = null, val falta: Double = 0.0)
data class PorProducir(val productoId: String = "", val producto: String = "", val unidad: String = "", val falta: Double = 0.0, val disponible: Double = 0.0, val enProduccion: Double = 0.0, val paraProducir: Double = 0.0, val pedidos: List<PedidoPorProducir> = emptyList())
data class EntregaFila(
    val id: String = "", val pedidoId: String = "", val modalidad: String = "", val estado: String = "", val fechaPrevista: String? = null, val pedidoCodigo: String = "",
    val cliente: String = "", val clienteId: String = "", val codigoSeguimiento: String? = null, val rutaCodigo: String? = null, val rutaZona: String? = null
)

// ---------- Tienda y comprador ----------
data class Oferta(val porcentaje: Double = 0.0, val hasta: String? = null, val nombre: String = "")
data class ProductoTienda(
    val id: String = "", val codigo: String = "", val nombre: String = "", val clasificacion: String = "", val familia: String = "", val presentacion: String = "",
    val unidadVenta: String = "", val descripcion: String = "", val precio: Double = 0.0, val disponible: Boolean = false,
    val fotos: List<String> = emptyList(), val oferta: Oferta? = null
)
data class LineaSolicitud(val productoId: String, val cantidad: Double)
data class SolicitudPeticion(val detalles: List<LineaSolicitud>, val cupon: String?)
data class Creada(val id: String = "")
data class Cupon(val codigo: String = "", val nombre: String = "", val porcentaje: Double = 0.0, val hasta: String? = null)
data class AvisoPeticion(val productoId: String)
data class SolicitudAtencionPeticion(val tema: String, val mensaje: String, val prefiereLlamada: Boolean)
data class MotivoPeticion(val motivo: String?)
data class PasoSeguimiento(val clave: String = "", val titulo: String = "", val detalle: String = "", val fecha: String? = null, val estado: String = "")
data class LineaSeguimiento(val producto: String = "", val cantidad: Double = 0.0, val unidad: String = "")
data class Seguimiento(
    val pedido: String = "", val codigoSeguimiento: String = "", val cliente: String = "", val estado: String = "", val fechaComprometida: String? = null,
    val modalidad: String = "", val pasos: List<PasoSeguimiento> = emptyList(), val lineas: List<LineaSeguimiento> = emptyList()
)

interface ServicioSgcp {
    @POST("auth/login") suspend fun acceder(@Body p: AccesoPeticion): AccesoRespuesta
    @POST("auth/registro-comprador") suspend fun registrar(@Body p: RegistroPeticion): Response<Unit>
    @GET("auth/yo") suspend fun yo(): Perfil
    @POST("auth/cerrar-sesion") suspend fun salir(): Response<Unit>

    @GET("mi-cuenta") suspend fun cuenta(): Cuenta
    @POST("mi-cuenta/cerrar-sesiones") suspend fun cerrarSesiones(@Query("incluirActual") incluirActual: Boolean): SesionesCerradas
    @DELETE("mi-cuenta/sesiones/{id}") suspend fun cerrarSesion(@Path("id") id: String): Response<Unit>
    @PUT("mi-cuenta/clave") suspend fun cambiarClave(@Body p: CambiarClavePeticion): Response<Unit>
    @PUT("mi-cuenta/preferencias") suspend fun preferencias(@Body p: PreferenciasPeticion): Response<Unit>

    @GET("tablero") suspend fun tablero(): Tablero
    @GET("buscar") suspend fun buscar(@Query("q") q: String): List<ResultadoBusqueda>

    @GET("cotizaciones") suspend fun cotizaciones(
        @Query("busqueda") busqueda: String? = null, @Query("estado") estado: String? = null,
        @Query("pendienteRevision") pendienteRevision: Boolean? = null, @Query("clienteId") clienteId: String? = null,
        @Query("pagina") pagina: Int = 1, @Query("tamanoPagina") tamano: Int = 50
    ): Paginado<CotizacionFila>
    @GET("cotizaciones/{id}") suspend fun cotizacion(@Path("id") id: String): Cotizacion
    @POST("cotizaciones/solicitudes") suspend fun solicitar(@Body p: SolicitudPeticion): Creada
    @POST("cotizaciones/{id}/aceptar") suspend fun aceptar(@Path("id") id: String): Response<Unit>
    @POST("cotizaciones/{id}/rechazar") suspend fun rechazar(@Path("id") id: String, @Body p: MotivoPeticion): Response<Unit>
    @POST("cotizaciones/{id}/cancelar-solicitud") suspend fun cancelarSolicitud(@Path("id") id: String, @Body p: MotivoPeticion): Response<Unit>

    @GET("pedidos") suspend fun pedidos(
        @Query("busqueda") busqueda: String? = null, @Query("clienteId") clienteId: String? = null,
        @Query("estadoEntrega") estadoEntrega: String? = null, @Query("pagina") pagina: Int = 1, @Query("tamanoPagina") tamano: Int = 50
    ): Paginado<PedidoFila>
    @GET("pedidos/{id}") suspend fun pedido(@Path("id") id: String): Pedido
    @GET("seguimiento/{codigo}") suspend fun seguimiento(@Path("codigo") codigo: String): Seguimiento

    @GET("clientes") suspend fun clientes(@Query("busqueda") busqueda: String? = null, @Query("pagina") pagina: Int = 1, @Query("tamanoPagina") tamano: Int = 50): Paginado<Cliente>
    @GET("clientes/{id}") suspend fun cliente(@Path("id") id: String): Cliente

    @GET("mensajes/pendientes") suspend fun porAvisar(): List<MensajePendiente>
    @POST("mensajes/enviados") suspend fun registrarEnviado(@Body p: MensajeEnviadoPeticion): Response<Unit>
    @GET("atenciones") suspend fun atenciones(): List<Atencion>
    @POST("atenciones/{id}/atender") suspend fun atender(@Path("id") id: String, @Body p: AtenderPeticion): Response<Unit>
    @GET("avisos-disponibilidad") suspend fun loQueEsperan(): List<AvisoDisponibilidad>
    @POST("avisos-disponibilidad/{id}/avisado") suspend fun avisado(@Path("id") id: String): Response<Unit>

    @GET("recordatorios-cobro") suspend fun recordatorios(): List<Recordatorio>
    @GET("notas-venta") suspend fun notas(@Query("pagina") pagina: Int = 1, @Query("tamanoPagina") tamano: Int = 50): Paginado<NotaVenta>
    @GET("negocio") suspend fun negocio(): Negocio

    @GET("inventario/stock-bajo") suspend fun stockBajo(): List<StockBajo>
    @GET("existencias") suspend fun existencias(@Query("tamanoPagina") tamano: Int = 100): Paginado<Existencia>
    @GET("por-producir") suspend fun porProducir(): List<PorProducir>
    @GET("entregas") suspend fun entregas(@Query("estado") estado: String? = null, @Query("pagina") pagina: Int = 1, @Query("tamanoPagina") tamano: Int = 50): Paginado<EntregaFila>

    @GET("catalogo-publico") suspend fun tienda(): List<ProductoTienda>
    @GET("catalogo-publico/{id}") suspend fun productoTienda(@Path("id") id: String): ProductoTienda
    @GET("promociones/cupon/{codigo}") suspend fun cupon(@Path("codigo") codigo: String): Cupon
    @GET("avisos-disponibilidad/mios") suspend fun misAvisos(): List<AvisoDisponibilidad>
    @POST("avisos-disponibilidad") suspend fun avisame(@Body p: AvisoPeticion): Response<Unit>
    @DELETE("avisos-disponibilidad/{id}") suspend fun quitarAviso(@Path("id") id: String): Response<Unit>
    @GET("atenciones/mias") suspend fun misAtenciones(): List<Atencion>
    @POST("atenciones") suspend fun pedirAtencion(@Body p: SolicitudAtencionPeticion): Creada

    // Catálogo sin señal (ColaCatalogo.kt)
    @GET("catalogo/sin-senal") suspend fun catalogoSinSenal(): CatalogoDescarga
    @POST("catalogo/cambios") suspend fun subirCambio(@Body p: CambioPeticion): CambioRespuesta
    @Multipart @POST("productos/{id}/fotos") suspend fun subirFoto(@Path("id") id: String, @Part archivo: MultipartBody.Part, @Part("clave") clave: RequestBody): FotoSubida
    @PUT("productos/{id}/fotos/orden") suspend fun ordenarFotos(@Path("id") id: String, @Body p: OrdenFotosPeticion): Response<Unit>
    @DELETE("productos/{id}/fotos/{foto}") suspend fun quitarFoto(@Path("id") id: String, @Path("foto") foto: String): Response<Unit>
}

data class FotoSubida(val id: String = "", val orden: Int = 0)
data class OrdenFotosPeticion(val ids: List<String>, val portadaBase: String?)

/** El catálogo sin señal contra la API real, con la sesión de [Red]. */
object ClienteCatalogoApi : ClienteCatalogo {
    override suspend fun descargar() = Red.api.catalogoSinSenal()
    override suspend fun cambio(p: CambioPeticion) = Red.api.subirCambio(p)
    override suspend fun subirFoto(productoId: String, clave: String, bytes: ByteArray): String {
        val parte = MultipartBody.Part.createFormData("archivo", "foto.jpg", bytes.toRequestBody("image/jpeg".toMediaType()))
        return Red.api.subirFoto(productoId, parte, clave.toRequestBody("text/plain".toMediaType())).id
    }
    override suspend fun portada(productoId: String, fotoId: String, portadaBase: String?) = Red.exigir(Red.api.ordenarFotos(productoId, OrdenFotosPeticion(listOf(fotoId), portadaBase)))
    override suspend fun quitarFoto(productoId: String, fotoId: String) = Red.exigir(Red.api.quitarFoto(productoId, fotoId))
}

/** Error de la API traducido para la pantalla. [estado] 0 es sin conexión. */
class FalloApi(val estado: Int, val codigo: String?, mensaje: String, val campo: String? = null) : Exception(mensaje) {
    val sinConexion get() = estado == 0
    val sesionVencida get() = estado == 401
}

data class ErrorDetallado(val codigo: String? = null, val mensaje: String? = null, val campo: String? = null)

object Red {
    @Volatile var token: String? = null

    /** Dirección de la API: la del APK; las pruebas de pantallas la cambian por la API local. */
    var urlBase: String = BuildConfig.API_BASE_URL
        set(valor) { field = valor; servicio = null }

    /** Lo que la app manda como dispositivo al iniciar sesión: la API lo muestra en «Mi cuenta». */
    fun dispositivo(version: String = android.os.Build.VERSION.RELEASE ?: "") = "App SGCP · Android $version".trim()

    val cliente: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { cadena ->
                val t = token
                val pedido = cadena.request().newBuilder().apply { if (t != null) header("Authorization", "Bearer $t") }.build()
                cadena.proceed(pedido)
            }.build()
    }

    private var servicio: ServicioSgcp? = null
    val api: ServicioSgcp
        get() = servicio ?: Retrofit.Builder().baseUrl(Conexion.validar(urlBase, BuildConfig.DEBUG)).client(cliente)
            .addConverterFactory(GsonConverterFactory.create()).build().create(ServicioSgcp::class.java).also { servicio = it }

    /** Dirección de una foto del producto (la API la sirve sin sesión). */
    fun foto(id: String) = Conexion.validar(urlBase, BuildConfig.DEBUG) + "fotos/$id"

    fun traducir(e: Throwable): FalloApi = when (e) {
        is FalloApi -> e
        is HttpException -> desdeCuerpo(e.code(), e.response()?.errorBody()?.string())
        is IOException -> FalloApi(0, null, "Sin conexión con el servidor. Revisa tu señal e intenta de nuevo.")
        else -> FalloApi(-1, null, e.message ?: "Algo salió mal.")
    }

    fun desdeCuerpo(estado: Int, cuerpo: String?): FalloApi {
        val error = runCatching { Gson().fromJson(cuerpo, ErrorDetallado::class.java) }.getOrNull()
        val mensaje = error?.mensaje ?: when (estado) {
            401 -> "Tu sesión venció. Inicia sesión de nuevo."
            403 -> "Tu perfil no tiene acceso a esta parte."
            404 -> "No se encontró lo que buscabas."
            else -> "El servidor no pudo atender la solicitud ($estado)."
        }
        return FalloApi(estado, error?.codigo, mensaje, error?.campo)
    }

    /** Para respuestas sin cuerpo (204): lanza el error de la API si no fue exitosa. */
    fun <T> exigir(r: Response<T>) {
        if (!r.isSuccessful) throw desdeCuerpo(r.code(), r.errorBody()?.string())
    }
}
