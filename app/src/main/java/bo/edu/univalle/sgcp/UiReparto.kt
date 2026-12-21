package bo.edu.univalle.sgcp

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/*
 * Sprint 6 · El reparto en Compose, con las mismas reglas del Sprint 3: se descarga con señal, se captura sin señal
 * (Room y fotos privadas), la cola envía en orden (Command) y el estado de cada captura sigue el State.
 */

object CentroReparto {
    private val candado = Mutex()

    fun hayRed(context: Context): Boolean {
        val gestor = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return gestor.getNetworkCapabilities(gestor.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    fun ultimoEnvio(context: Context): String? = context.getSharedPreferences("reparto", Context.MODE_PRIVATE).getString("ultimoEnvio", null)

    /** Envía lo pendiente. Null si ya había un envío en curso. */
    suspend fun sincronizar(context: Context, s: SesionGuardada): ResumenSincronizacion? {
        if (candado.isLocked) return null
        return candado.withLock {
            val pendientes = AlmacenPendientesRoom(BaseLocal.obtener(context).reparto())
            val cola = ColaRecepciones(pendientes, ClienteRecepcionRetrofit(ConexionReparto.crear(s.url), s.token)) { File(it).readBytes() }
            val resumen = cola.sincronizar().also { cola.revisarConflictos() }
            if (resumen.confirmadas > 0 || resumen.conflictos > 0)
                context.getSharedPreferences("reparto", Context.MODE_PRIVATE).edit().putString("ultimoEnvio", java.time.Instant.now().toString()).apply()
            resumen
        }
    }

    fun texto(r: ResumenSincronizacion): String = when {
        r.sesionVencida -> r.mensaje ?: "Tu sesión venció. Entra de nuevo con señal para enviar."
        r.mensaje != null -> "Sin conexión: ${r.pendientes} captura(s) siguen pendientes y se reintentarán."
        r.confirmadas == 0 && r.conflictos == 0 -> "No había capturas por enviar."
        else -> "Enviadas: ${r.confirmadas}. En conflicto: ${r.conflictos}. Pendientes: ${r.pendientes}."
    }
}

private data class DatosReparto(val entregas: List<EntregaLocal>, val capturas: List<RegistroEnvio>)

@Composable
fun Reparto(estado: EstadoApp) {
    val context = LocalContext.current
    val entorno = LocalEntorno.current
    val alcance = rememberCoroutineScope()
    val s = estado.sesion ?: return
    val dao = remember { BaseLocal.obtener(context).reparto() }
    val pendientes = remember { AlmacenPendientesRoom(dao) }
    var vuelta by remember { mutableIntStateOf(0) }
    var datos by remember { mutableStateOf<DatosReparto?>(null) }
    var conSenal by remember { mutableStateOf(CentroReparto.hayRed(context)) }
    var enviando by remember { mutableStateOf(false) }
    var descargando by remember { mutableStateOf(false) }
    var verCapturas by remember { mutableStateOf(false) }
    var finalizando by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(vuelta) { datos = DatosReparto(dao.entregas(), pendientes.todas()) }

    fun sincronizar(silencioso: Boolean) {
        if (Conexion.vencido(s.expira) || estado.vencida) { if (!silencioso) { context.avisar("Tu sesión venció. Entra con señal para enviar."); estado.vencida = true }; return }
        enviando = true
        alcance.launch {
            val r = try { CentroReparto.sincronizar(context, s) } finally { enviando = false }
            if (r != null && (!silencioso || r.confirmadas > 0 || r.conflictos > 0)) context.avisar(CentroReparto.texto(r))
            if (r?.sesionVencida == true) estado.vencida = true
            vuelta++
        }
    }

    // Con la app abierta: al volver la red se envía lo pendiente; el indicador de señal sigue a la red.
    DisposableEffect(Unit) {
        val gestor = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { alcance.launch { conSenal = true; sincronizar(true) } }
            override fun onLost(network: Network) { alcance.launch { conSenal = CentroReparto.hayRed(context) } }
        }
        runCatching { gestor?.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { gestor?.unregisterNetworkCallback(callback) } }
    }

    fun descargar() {
        descargando = true
        alcance.launch {
            try {
                val r = try { ConexionReparto.crear(s.url).misEntregas("Bearer ${s.token}") } catch (e: IOException) { context.avisar("Sin conexión. Para descargar entregas necesitas señal."); return@launch }
                if (r.code() == 401) { context.avisar("Tu sesión venció. Entra de nuevo."); estado.vencida = true; return@launch }
                val cuerpo = r.body()
                if (!r.isSuccessful || cuerpo == null) { context.avisar(ConexionReparto.error(r)?.mensaje ?: "No se pudo descargar (${r.code()})."); return@launch }
                val productos = cuerpo.detalles.groupBy { it.pedidoId }
                val locales = cuerpo.entregas.map { e ->
                    EntregaLocal(
                        id = e.id, version = e.version, pedido = e.pedido, rutaId = e.rutaId, cliente = e.cliente,
                        direccion = e.direccion.orEmpty(), telefono = e.telefono.orEmpty(), fechaPrevista = e.fechaPrevista,
                        productos = productos[e.pedidoId].orEmpty().joinToString("\n") { "• ${it.producto}: ${it.cantidadConfirmada.stripTrailingZeros().toPlainString()} ${it.unidad}" },
                        descargadaEn = System.currentTimeMillis()
                    )
                }
                dao.reemplazarDescarga(locales)
                context.avisar(if (locales.isEmpty()) "No tienes entregas despachadas asignadas." else "Descargadas ${locales.size} entrega(s). Ya puedes capturar sin señal.")
                vuelta++
            } finally { descargando = false }
        }
    }

    val d = datos
    if (d == null) { Box(Modifier.fillMaxWidth().padding(32.dp)) { CircularProgressIndicator() }; return }
    val sinEnviar = d.capturas.count { it.estado == Pendiente.nombre || it.estado == Enviando.nombre }
    val enConflicto = d.capturas.filter { it.estado == Conflicto.nombre }
    val porEntrega = d.capturas.groupBy { it.entregaId }
    Pagina {
        item {
            Tarjeta {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Resumen", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Insignia(if (conSenal) "Con señal" else "Sin señal", if (conSenal) Tono.EXITO else Tono.AVISO)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Cifra("$sinEnviar", "sin enviar", if (sinEnviar > 0) Tono.AVISO else Tono.EXITO, Modifier.weight(1f))
                    Cifra("${enConflicto.size}", "en conflicto", if (enConflicto.isEmpty()) Tono.NEUTRO else Tono.PELIGRO, Modifier.weight(1f))
                }
                Text("Último envío: ${CentroReparto.ultimoEnvio(context)?.let(Formato::bolivia) ?: "todavía no hubo"}", Modifier.padding(top = 10.dp), color = Colores.gris)
                if (enConflicto.isNotEmpty()) Text("Los conflictos no se resuelven en el teléfono: los revisa Ventas o Administración en la web.", color = Colores.peligro, style = MaterialTheme.typography.bodySmall)
                if (sinEnviar > 0) Text("Lo que no se envió solo está en este teléfono. Si se borra la app o se pierde el teléfono, esas capturas se pierden. Sincroniza en cuanto tengas señal.",
                    color = Colores.aviso, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
                BotonPrincipal("Sincronizar ahora", ocupado = enviando) { sincronizar(false) }
                Spacer(Modifier.height(8.dp))
                BotonClaro(if (descargando) "Descargando…" else "Descargar mis entregas", habilitado = !descargando) { descargar() }
            }
        }
        if (d.capturas.isNotEmpty()) item {
            TextButton(onClick = { verCapturas = !verCapturas }) { Text(if (verCapturas) "Ocultar capturas del teléfono" else "Ver capturas del teléfono (${d.capturas.size})") }
        }
        if (verCapturas) {
            val pedidos = d.entregas.associate { it.id to it.pedido }
            items(d.capturas.sortedByDescending { it.creadaEn }) { c ->
                val est = SincronizacionRecepcion.estadoPorNombre(c.estado)
                Tarjeta {
                    Row { Text(pedidos[c.entregaId] ?: "Entrega ya no descargada", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Insignia(estadoVisibleEntrega(est, c.conforme), tonoEntrega(est, c.conforme)) }
                    Text("${c.receptor} · ${c.pesoRecibido.toBigDecimal().stripTrailingZeros().toPlainString()} ${c.unidad} · ${c.evidencias.size} foto(s)", color = Colores.gris)
                    Text("Capturada el ${FechasPantalla.capturada(c.creadaEn)}", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (d.entregas.isEmpty()) item { Vacio("No hay reparto descargado", "Descarga tus entregas con señal antes de salir. Sin descargar no hay nada que capturar en la calle.") }
        else item { Etiqueta("Entregas descargadas (${d.entregas.size})") }
        items(d.entregas, key = { it.id }) { e ->
            val ultima = porEntrega[e.id]?.maxByOrNull { it.creadaEn }
            val est = ultima?.let { SincronizacionRecepcion.estadoPorNombre(it.estado) }
            val tono = tonoEntrega(est, ultima?.conforme)
            Tarjeta(acento = if (tono == Tono.NEUTRO) null else androidx.compose.ui.graphics.Color(tono.texto)) {
                Row { Text(e.pedido, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge); Insignia(estadoVisibleEntrega(est, ultima?.conforme), tono) }
                Text(e.cliente, style = MaterialTheme.typography.titleMedium, color = Colores.tintaSuave)
                if (e.direccion.isNotBlank()) Text(e.direccion, color = Colores.gris)
                Text("Prevista: ${Formato.bolivia(e.fechaPrevista)}", color = Colores.gris)
                if (e.productos.isNotBlank()) Text(e.productos, Modifier.padding(top = 8.dp).fillMaxWidth().background(Colores.crema, RoundedCornerShape(10.dp)).padding(10.dp), color = Colores.tintaSuave)
                FilaBotones {
                    Enlaces.telefono(e.telefono)?.let { tel -> BotonClaro("Llamar", Modifier.weight(1f)) { context.abrir(tel, "No hay una app para llamar.") } }
                    Enlaces.mapa(e.direccion)?.let { geo -> BotonClaro("Mapa", Modifier.weight(1f)) { context.abrir(geo, "No hay una app de mapas instalada.") } }
                }
                ultima?.motivo?.takeIf { est == Conflicto }?.let { Text(it, color = Colores.peligro, style = MaterialTheme.typography.bodySmall) }
                if (est == Confirmada && ultima.fechaSincronizacion != null) Text("Confirmada por el servidor: ${Formato.bolivia(ultima.fechaSincronizacion)}", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                if (est == null || est == Descartada) { Spacer(Modifier.height(8.dp)); BotonPrincipal("Registrar recepción") { entorno.ir(Pantalla.Captura(e.id)) } }
            }
        }
        // Finalizar ruta: el servidor no sabe qué quedó en el teléfono, así que aquí se bloquea mientras haya pendientes.
        d.entregas.filter { it.rutaId != null }.groupBy { it.rutaId!! }.forEach { (rutaId, deRuta) ->
            item {
                val ids = deRuta.map { it.id }.toSet()
                val sinEnviarRuta = d.capturas.count { it.entregaId in ids && (it.estado == Pendiente.nombre || it.estado == Enviando.nombre) }
                val sinCaptura = deRuta.count { porEntrega[it.id].isNullOrEmpty() }
                val motivo = when {
                    sinEnviarRuta > 0 -> "No se puede finalizar: hay $sinEnviarRuta captura(s) de esta ruta sin enviar."
                    sinCaptura > 0 -> "No se puede finalizar: faltan $sinCaptura entrega(s) por registrar."
                    else -> null
                }
                Tarjeta(acento = if (motivo == null) Colores.verde else Colores.aviso) {
                    Text("Ruta con ${deRuta.size} entrega(s)", style = MaterialTheme.typography.titleMedium)
                    if (motivo != null) Text(motivo, color = Colores.aviso) else { Spacer(Modifier.height(8.dp)); BotonPrincipal("Finalizar ruta") { finalizando = rutaId } }
                }
            }
        }
    }
    finalizando?.let { rutaId ->
        AlertDialog(
            onDismissRequest = { finalizando = null },
            title = { Text("Finalizar ruta") },
            text = { Text("El servidor comprobará que todas las entregas estén registradas y sin conflictos.") },
            confirmButton = {
                TextButton(onClick = {
                    finalizando = null
                    alcance.launch {
                        val r = try { ConexionReparto.crear(s.url).finalizarRuta("Bearer ${s.token}", rutaId) } catch (e: IOException) { context.avisar("Sin conexión. Finalizar la ruta requiere señal."); return@launch }
                        context.avisar(if (r.isSuccessful) "Ruta finalizada." else ConexionReparto.error(r)?.mensaje ?: "No se pudo finalizar (${r.code()}).")
                    }
                }) { Text("Finalizar") }
            },
            dismissButton = { TextButton(onClick = { finalizando = null }) { Text("Volver") } }
        )
    }
}

// ---------- Captura de la recepción, con o sin señal (RF-07, RNF-01) ----------

/** Borrador guardado en el teléfono: si Android cierra la app mientras la cámara está abierta, no se pierde lo escrito. */
data class BorradorRecepcion(
    val entregaId: String = "",
    val receptor: String = "",
    val fecha: String = Formato.ahoraBolivia(),
    val peso: String = "",
    val unidad: String = "kg",
    /** H-03: null hasta que quien registra elige el resultado; nunca viene marcada como conforme. */
    val conforme: Boolean? = null,
    val observacion: String = "",
    val fotos: List<String> = emptyList(),
    val fotoEnCurso: String? = null
)

object Borradores {
    private fun prefs(c: Context) = c.getSharedPreferences("borrador", Context.MODE_PRIVATE)
    fun leer(c: Context, entregaId: String): BorradorRecepcion? = runCatching {
        prefs(c).getString("actual", null)?.let { Gson().fromJson(it, BorradorRecepcion::class.java) }?.takeIf { it.entregaId == entregaId }
    }.getOrNull()
    fun guardar(c: Context, b: BorradorRecepcion) = prefs(c).edit().putString("actual", Gson().toJson(b)).apply()
    fun olvidar(c: Context) = prefs(c).edit().remove("actual").apply()
}

/** Mensaje de validación, o null si se puede guardar. Mismas reglas que la API. */
fun validarRecepcion(b: BorradorRecepcion, productos: String): String? {
    val fechaUtc = Formato.fechaUtc(b.fecha)
    return when {
        b.receptor.isBlank() -> "Escribe quién recibe."
        b.receptor.length > 180 -> "El nombre de quien recibe es demasiado largo."
        fechaUtc == null -> "Escribe la fecha como dd/mm/aaaa hh:mm o usa «Elegir fecha y hora»."
        java.time.Instant.parse(fechaUtc).isAfter(java.time.Instant.now().plusSeconds(60)) -> "La fecha real no puede ser futura."
        Formato.peso(b.peso) == null -> "Escribe un peso positivo con hasta tres decimales."
        else -> ReglasRecepcion.error(b.conforme, b.observacion, Formato.peso(b.peso), b.unidad, productos) ?: when {
            b.observacion.length > 1000 -> "La observación admite hasta 1000 caracteres."
            b.fotos.isEmpty() -> "Toma al menos una foto de evidencia."
            else -> null
        }
    }
}

@Composable
fun CapturaRecepcion(estado: EstadoApp, entregaId: String) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val dao = remember { BaseLocal.obtener(context).reparto() }
    var entrega by remember { mutableStateOf<EntregaLocal?>(null) }
    var b by remember { mutableStateOf(Borradores.leer(context, entregaId)?.let { g -> g.copy(fotos = g.fotos.filter { File(it).exists() }) } ?: BorradorRecepcion(entregaId)) }
    var error by remember { mutableStateOf<String?>(null) }
    var descartando by remember { mutableStateOf(false) }
    var quitando by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(entregaId) { entrega = dao.entregas().firstOrNull { it.id == entregaId } }
    fun cambiar(nuevo: BorradorRecepcion) { b = nuevo; Borradores.guardar(context, nuevo) }

    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        // Si Android cerró la app mientras la cámara estaba abierta, la foto en curso se recupera del borrador guardado.
        val actual = Borradores.leer(context, entregaId) ?: b
        val archivo = actual.fotoEnCurso?.let(::File) ?: return@rememberLauncherForActivityResult
        alcance.launch {
            val lista = ok && withContext(Dispatchers.IO) { archivo.exists() && Evidencias.reducir(archivo) }
            if (!lista) { archivo.delete(); if (ok) context.avisar("No se pudo procesar la foto. Intenta de nuevo.") }
            cambiar(actual.copy(fotos = if (lista) actual.fotos + archivo.path else actual.fotos, fotoEnCurso = null))
        }
    }
    BackHandler { descartando = true }

    val e = entrega
    if (e == null) { Box(Modifier.padding(32.dp)) { CircularProgressIndicator() }; return }
    Pagina {
        item {
            Tarjeta(acento = Colores.verde) {
                Text(e.pedido, style = MaterialTheme.typography.titleLarge)
                Text(e.cliente, color = Colores.gris)
                Text("Funciona sin señal: queda pendiente hasta sincronizar.", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Tarjeta {
                OutlinedTextField(b.receptor, { cambiar(b.copy(receptor = it)) }, Modifier.fillMaxWidth(), label = { Text("Quién recibe") }, singleLine = true)
                OutlinedTextField(b.fecha, { cambiar(b.copy(fecha = it)) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Fecha y hora real (hora de Bolivia)") },
                    placeholder = { Text("dd/mm/aaaa hh:mm") }, singleLine = true)
                Row {
                    TextButton(onClick = { cambiar(b.copy(fecha = Formato.ahoraBolivia())) }) { Text("Ahora") }
                    TextButton(onClick = { elegirFecha(context, b.fecha) { cambiar(b.copy(fecha = it)) } }) { Text("Elegir fecha y hora") }
                }
                OutlinedTextField(b.peso, { cambiar(b.copy(peso = it)) }, Modifier.fillMaxWidth(), label = { Text("Peso recibido") }, placeholder = { Text("Ej. 12.5") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Etiqueta("Unidad")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("kg", "g").forEachIndexed { i, u ->
                        SegmentedButton(b.unidad == u, { cambiar(b.copy(unidad = u)) }, SegmentedButtonDefaults.itemShape(i, 2), colors = coloresSegmento()) { Text(u) }
                    }
                }
                Etiqueta("Resultado de la recepción")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(b.conforme == true, { cambiar(b.copy(conforme = true)) }, SegmentedButtonDefaults.itemShape(0, 2), colors = coloresSegmento()) { Text("Conforme") }
                    SegmentedButton(b.conforme == false, { cambiar(b.copy(conforme = false)) }, SegmentedButtonDefaults.itemShape(1, 2), colors = coloresSegmento()) { Text("Con observaciones") }
                }
                OutlinedTextField(b.observacion, { cambiar(b.copy(observacion = it)) }, Modifier.fillMaxWidth().padding(top = 8.dp), minLines = 3,
                    label = { Text(when (b.conforme) { true -> "Observaciones (vacío: es conforme)"; false -> "Observaciones (obligatorias)"; null -> "Observaciones" }) })
            }
        }
        item {
            Tarjeta {
                Row {
                    Text("Evidencia", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Insignia("${b.fotos.size} de 3", if (b.fotos.isEmpty()) Tono.AVISO else Tono.EXITO)
                }
                Text("Las fotos se guardan solo dentro de la app, no en la galería. Toca una foto para quitarla.", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                if (b.fotos.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    b.fotos.forEachIndexed { i, ruta ->
                        val imagen = remember(ruta) { BitmapFactory.decodeFile(ruta, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap() }
                        if (imagen != null) Image(imagen, "Foto ${i + 1} de evidencia", Modifier.size(96.dp).clip(RoundedCornerShape(10.dp)).clickable { quitando = i }, contentScale = ContentScale.Crop)
                    }
                }
                if (b.fotos.size < 3) BotonClaro(if (b.fotos.isEmpty()) "Tomar foto" else "Tomar otra foto") {
                    val archivo = Evidencias.nuevaFoto(context)
                    cambiar(b.copy(fotoEnCurso = archivo.path))
                    try { camara.launch(FileProvider.getUriForFile(context, "${context.packageName}.evidencias", archivo)) }
                    catch (ex: Exception) { context.avisar("No se encontró una aplicación de cámara.") }
                }
            }
        }
        item {
            error?.let { Text(it, color = Colores.peligro, modifier = Modifier.padding(bottom = 8.dp)) }
            BotonPrincipal("Guardar recepción") {
                error = validarRecepcion(b, e.productos)
                if (error != null) return@BotonPrincipal
                val s = estado.sesion
                val autor = s?.usuarioId ?: run { context.avisar("Vuelve a iniciar sesión para registrar capturas."); return@BotonPrincipal }
                val registro = RegistroEnvio(
                    clave = UUID.randomUUID().toString(), // la clave única la genera el teléfono
                    entregaId = e.id, versionBase = e.version, autorId = autor, fechaReal = Formato.fechaUtc(b.fecha)!!,
                    pesoRecibido = Formato.peso(b.peso)!!, unidad = b.unidad, conforme = b.conforme == true,
                    receptor = b.receptor.trim(), observacion = b.observacion.trim(), evidencias = b.fotos
                )
                alcance.launch {
                    AlmacenPendientesRoom(dao).guardar(registro)
                    Borradores.olvidar(context)
                    context.avisar("Recepción guardada en el teléfono. Queda pendiente hasta sincronizar.")
                    estado.atras()
                    if (!Conexion.vencido(s.expira) && !estado.vencida) runCatching { CentroReparto.sincronizar(context, s) }
                }
            }
            Spacer(Modifier.height(8.dp))
            BotonClaro("Cancelar", color = Colores.gris) { descartando = true }
        }
    }
    if (descartando) AlertDialog(
        onDismissRequest = { descartando = false },
        text = { Text("Se descartará lo escrito y las fotos de esta captura.") },
        confirmButton = { TextButton(onClick = { b.fotos.forEach { File(it).delete() }; Borradores.olvidar(context); descartando = false; estado.atras() }) { Text("Descartar") } },
        dismissButton = { TextButton(onClick = { descartando = false }) { Text("Seguir registrando") } }
    )
    quitando?.let { i ->
        AlertDialog(
            onDismissRequest = { quitando = null },
            text = { Text("¿Quitar la foto ${i + 1}?") },
            confirmButton = { TextButton(onClick = { File(b.fotos[i]).delete(); cambiar(b.copy(fotos = b.fotos.filterIndexed { j, _ -> j != i })); quitando = null }) { Text("Quitar") } },
            dismissButton = { TextButton(onClick = { quitando = null }) { Text("Dejarla") } }
        )
    }
}

@Composable
private fun coloresSegmento() = SegmentedButtonDefaults.colors(activeContainerColor = Colores.salviaSuave, activeContentColor = Colores.verdeOscuro, activeBorderColor = Colores.verde)

/** Selector de fecha y luego de hora (24 h), partiendo de lo escrito. No permite días futuros. */
private fun elegirFecha(context: Context, texto: String, alElegir: (String) -> Unit) {
    val inicio = FechasPantalla.paraSelector(texto)
    DatePickerDialog(context, { _, anio, mes, dia ->
        TimePickerDialog(context, { _, hora, minuto -> alElegir(FechasPantalla.desdeSelector(anio, mes, dia, hora, minuto)) }, inicio.hour, inicio.minute, true).show()
    }, inicio.year, inicio.monthValue - 1, inicio.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
}
