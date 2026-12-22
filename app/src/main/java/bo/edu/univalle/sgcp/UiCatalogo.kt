package bo.edu.univalle.sgcp

import android.content.Context
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID

/*
 * Sprint 6 · «Mi catálogo»: el dueño edita productos, precios y fotos también sin señal. Todo se guarda primero en el
 * teléfono y se sube en orden cuando hay señal (ColaCatalogo). Lo que necesita su decisión aparece arriba.
 */

object CentroCatalogo {
    private val candado = Mutex()
    private fun prefs(context: Context) = context.getSharedPreferences("catalogo", Context.MODE_PRIVATE)

    fun cola(context: Context) = ColaCatalogo(BaseLocal.obtener(context).catalogo(), ClienteCatalogoApi, { File(it).readBytes() })

    fun descargadoEn(context: Context): Long = prefs(context).getLong("descargado", 0L)
    fun puedePrecios(context: Context): Boolean = prefs(context).getBoolean("puedePrecios", false)

    /** Descarga el catálogo y lo guarda como base. Lanza el error de red para mostrarlo. */
    suspend fun descargar(context: Context) = candado.withLock {
        val d = Red.api.catalogoSinSenal()
        cola(context).catalogo.guardarDescarga(d)
        prefs(context).edit().putLong("descargado", System.currentTimeMillis()).putBoolean("puedePrecios", d.puedePrecios).apply()
    }

    /** Sube lo pendiente. Null si ya había un envío en curso. */
    suspend fun sincronizar(context: Context): ResumenCatalogo? {
        if (candado.isLocked) return null
        return candado.withLock {
            val r = cola(context).sincronizar()
            if (r.subidos > 0 && r.mensaje == null) prefs(context).edit().putLong("descargado", System.currentTimeMillis()).apply()
            r
        }
    }

    /** «hace 3 horas», «hace 5 minutos». */
    fun hace(milis: Long, ahora: Long = System.currentTimeMillis()): String {
        if (milis <= 0) return "nunca"
        val d = Duration.ofMillis(ahora - milis)
        return when {
            d.toMinutes() < 1 -> "recién"
            d.toMinutes() < 60 -> "hace ${d.toMinutes()} min"
            d.toHours() < 24 -> "hace ${d.toHours()} h"
            else -> "hace ${d.toDays()} día(s)"
        }
    }

    fun queEs(c: CambioLocal): String = when (c.tipo) {
        TipoCambio.CREAR -> "Producto nuevo"
        TipoCambio.EDITAR -> "Datos del producto"
        TipoCambio.PRECIO -> "Precio"
        TipoCambio.FOTO -> "Foto nueva"
        TipoCambio.QUITAR_FOTO -> "Quitar foto"
        TipoCambio.PORTADA -> "Foto de portada"
        else -> c.tipo
    }
}

private data class DatosCatalogo(val productos: List<ProductoVista>, val cambios: List<CambioLocal>)

@Composable
fun MiCatalogo(estado: EstadoApp) {
    val context = LocalContext.current
    val entorno = LocalEntorno.current
    val alcance = rememberCoroutineScope()
    val catalogo = remember { CentroCatalogo.cola(context).catalogo }
    var vuelta by remember { mutableIntStateOf(0) }
    var datos by remember { mutableStateOf<DatosCatalogo?>(null) }
    var conSenal by remember { mutableStateOf(CentroReparto.hayRed(context)) }
    var enviando by remember { mutableStateOf(false) }
    var filtro by remember { mutableStateOf("") }
    LaunchedEffect(vuelta) {
        // La señal también se revisa aquí: el aviso de Android puede no llegar (por ejemplo, al volver de otra app).
        conSenal = CentroReparto.hayRed(context)
        datos = DatosCatalogo(catalogo.vista(), catalogo.cambios())
    }

    fun sincronizar(silencioso: Boolean) {
        if (estado.vencida) { if (!silencioso) context.avisar("Tu sesión venció. Entra con señal para subir tus cambios."); return }
        enviando = true
        alcance.launch {
            val r = try { CentroCatalogo.sincronizar(context) } finally { enviando = false }
            if (r != null && (!silencioso || r.subidos > 0 || r.atencion > 0)) context.avisar(r.texto())
            if (r?.sesionVencida == true) entorno.alVencerSesion()
            vuelta++
        }
    }

    fun descargar() {
        enviando = true
        alcance.launch {
            try { CentroCatalogo.descargar(context); context.avisar("Catálogo descargado: ya puedes editarlo sin señal.") }
            catch (e: Throwable) { val f = Red.traducir(e); if (f.sesionVencida) entorno.alVencerSesion(); context.avisar(f.message.orEmpty()) }
            finally { enviando = false; vuelta++ }
        }
    }

    // Al abrir: si nunca se descargó, se descarga; si hay señal, se sube lo pendiente. Al volver la red, también.
    LaunchedEffect(Unit) {
        if (CentroReparto.hayRed(context)) { if (CentroCatalogo.descargadoEn(context) == 0L) descargar() else sincronizar(true) }
    }
    DisposableEffect(Unit) {
        val gestor = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { alcance.launch { conSenal = true; sincronizar(true) } }
            override fun onLost(network: Network) { alcance.launch { conSenal = CentroReparto.hayRed(context) } }
        }
        runCatching { gestor?.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { gestor?.unregisterNetworkCallback(callback) } }
    }

    val d = datos ?: return
    val sinSubir = d.cambios.count { it.estado == EstadoCambio.PENDIENTE || it.estado == EstadoCambio.ENVIANDO }
    val decidir = d.cambios.filter { it.estado in setOf(EstadoCambio.CONFLICTO, EstadoCambio.CONFIRMAR, EstadoCambio.RECHAZADO) }
    val subidos = d.cambios.filter { it.estado == EstadoCambio.SUBIDO }.sortedByDescending { it.creadoEn }.take(5)
    val nombres = d.productos.associate { it.id to it.nombre }
    val visibles = d.productos.filter { filtro.isBlank() || it.nombre.contains(filtro, true) || it.codigo.contains(filtro, true) }

    Pagina {
        item {
            Tarjeta(acento = if (conSenal) Colores.verde else Colores.aviso) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (conSenal) "Con señal" else "Sin señal", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    when {
                        sinSubir > 0 -> Insignia("$sinSubir sin subir", Tono.AVISO)
                        decidir.isNotEmpty() -> Insignia("${decidir.size} por decidir", Tono.PELIGRO)
                        else -> Insignia("Todo subido", Tono.EXITO)
                    }
                }
                Text("Catálogo descargado ${CentroCatalogo.hace(CentroCatalogo.descargadoEn(context))}. Puedes editarlo sin señal: los cambios se guardan en el teléfono y se suben solos al volver la señal.",
                    color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                Text("Un precio rige desde que se sube, no desde que lo escribes. Lo ya acordado con un cliente no cambia.", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                FilaBotones {
                    BotonClaro("Descargar de nuevo", Modifier.weight(1f), habilitado = conSenal && !enviando) { descargar() }
                    BotonClaro("Subir ahora", Modifier.weight(1f), habilitado = sinSubir > 0 && !enviando) { sincronizar(false) }
                }
            }
        }
        if (decidir.isNotEmpty()) {
            item { Etiqueta("Necesitan tu decisión (${decidir.size})") }
            items(decidir, key = { it.clave }) { c ->
                Decision(c, nombres[c.productoId] ?: "Producto", conSenal) { accion ->
                    alcance.launch {
                        when (accion) {
                            "mio" -> {
                                // Para elegir «el mío» hace falta saber qué hay ahora: se descarga y se vuelve a escribir sobre eso.
                                try { CentroCatalogo.descargar(context); catalogo.quedarseConElMio(c.clave); sincronizar(true) }
                                catch (e: Throwable) { context.avisar(Red.traducir(e).message.orEmpty()) }
                            }
                            "valido" -> { catalogo.sigueValiendo(c.clave); sincronizar(true) }
                            "corregir" -> entorno.ir(Pantalla.EditarProducto(c.productoId))
                            else -> catalogo.descartar(c.clave).forEach { File(it).delete() }
                        }
                        vuelta++
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            BotonPrincipal("Producto nuevo") { entorno.ir(Pantalla.EditarProducto(null)) }
        }
        item { CampoBusqueda(filtro, "Buscar en mi catálogo") { filtro = it } }
        if (d.productos.isEmpty()) item { Vacio("Todavía no hay catálogo en el teléfono", if (conSenal) "Toca «Descargar de nuevo»." else "Descárgalo cuando tengas señal para editarlo sin ella.") }
        items(visibles, key = { it.id }) { p ->
            Tarjeta(acento = when { p.atencion -> Colores.peligro; p.sinSubir > 0 -> Colores.aviso; else -> null }, alTocar = { entorno.ir(Pantalla.EditarProducto(p.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val portada = p.fotosLocales.firstOrNull { it.portada }?.ruta?.let(::File) ?: p.fotosServidor.firstOrNull()?.let(Red::foto) ?: p.fotosLocales.firstOrNull()?.ruta?.let(::File)
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Colores.cremaHonda)) {
                        if (portada != null) AsyncImage(portada, "Foto de ${p.nombre}", contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.nombre.ifBlank { "Sin nombre" }, style = MaterialTheme.typography.titleMedium)
                        Text(listOf(p.codigo, p.presentacion, p.clasificacion).filter { it.isNotBlank() }.joinToString(" · "), color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                        p.programado?.let { Text("Programado: $it", color = Colores.gris, style = MaterialTheme.typography.bodySmall) }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(p.precio?.let { Montos.bs(it.toDouble()) } ?: "Sin precio", style = MaterialTheme.typography.titleSmall)
                        when {
                            p.atencion -> Insignia("Revisar", Tono.PELIGRO)
                            p.soloLocal -> Insignia("Nuevo · sin subir", Tono.AVISO)
                            p.sinSubir > 0 -> Insignia("Sin subir", Tono.AVISO)
                            !p.activo -> Insignia("Inactivo", Tono.NEUTRO)
                        }
                    }
                }
            }
        }
        if (subidos.isNotEmpty()) {
            item { Etiqueta("Lo último que subió") }
            items(subidos, key = { "s" + it.clave }) { c ->
                Text("✓ ${c.mensaje ?: CentroCatalogo.queEs(c)}", color = Colores.tintaSuave, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
            }
        }
    }
}

/** Un cambio que espera la decisión del dueño, con los valores en choque y lo que puede hacer. */
@Composable
private fun Decision(c: CambioLocal, producto: String, conSenal: Boolean, alElegir: (String) -> Unit) {
    val choques = remember(c.clave, c.conflictos) { ReglasCatalogo.choques(c) }
    Tarjeta(acento = if (c.estado == EstadoCambio.CONFIRMAR) Colores.aviso else Colores.peligro) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$producto · ${CentroCatalogo.queEs(c)}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Insignia(when (c.estado) { EstadoCambio.CONFLICTO -> "Choque"; EstadoCambio.CONFIRMAR -> "Confirmar"; else -> "No se pudo subir" },
                if (c.estado == EstadoCambio.CONFIRMAR) Tono.AVISO else Tono.PELIGRO)
        }
        Text("Escrito el ${Formato.bolivia(Instant.ofEpochMilli(c.escritoEn).toString())}", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
        c.mensaje?.let { Text(it, Modifier.padding(top = 6.dp)) }
        choques.forEach { x ->
            Column(Modifier.padding(top = 8.dp).fillMaxWidth().background(Colores.cremaHonda, RoundedCornerShape(10.dp)).padding(10.dp)) {
                Text(x.etiqueta, style = MaterialTheme.typography.labelLarge)
                Dato("Tú pusiste", x.tuyo)
                Dato("Ahora está", x.actual)
                Dato("Antes había", x.antes)
            }
        }
        when (c.estado) {
            EstadoCambio.CONFLICTO -> FilaBotones {
                BotonClaro("Dejar el mío", Modifier.weight(1f), habilitado = conSenal) { alElegir("mio") }
                BotonClaro("Dejar el de ahora", Modifier.weight(1f), color = Colores.tintaSuave) { alElegir("descartar") }
            }
            EstadoCambio.CONFIRMAR -> FilaBotones {
                BotonClaro("Sí, sigue valiendo", Modifier.weight(1f)) { alElegir("valido") }
                BotonClaro("Descartar", Modifier.weight(1f), color = Colores.peligro) { alElegir("descartar") }
            }
            else -> FilaBotones {
                if (c.tipo == TipoCambio.CREAR || c.tipo == TipoCambio.EDITAR || c.tipo == TipoCambio.PRECIO) BotonClaro("Corregir", Modifier.weight(1f)) { alElegir("corregir") }
                BotonClaro("Descartar", Modifier.weight(1f), color = Colores.peligro) { alElegir("descartar") }
            }
        }
        if (c.estado == EstadoCambio.CONFLICTO && !conSenal) Text("Para dejar el tuyo hace falta señal: así se ve lo que hay ahora.", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
    }
}

/** Crear o editar un producto, también sin señal. */
@Composable
fun EditarProducto(estado: EstadoApp, id: String?) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val catalogo = remember { CentroCatalogo.cola(context).catalogo }
    val puedePrecios = remember { CentroCatalogo.puedePrecios(context) }
    var vuelta by remember { mutableIntStateOf(0) }
    var producto by remember { mutableStateOf<ProductoVista?>(null) }
    var clasificaciones by remember { mutableStateOf<List<ClasificacionBase>>(emptyList()) }
    var cargado by remember { mutableStateOf(false) }
    // Campos del formulario (sobreviven a que Android cierre la app mientras está abierta la cámara).
    var codigo by rememberSaveable { mutableStateOf("") }
    var nombre by rememberSaveable { mutableStateOf("") }
    var presentacion by rememberSaveable { mutableStateOf("") }
    var descripcion by rememberSaveable { mutableStateOf("") }
    var unidad by rememberSaveable { mutableStateOf("kg") }
    var clasificacion by rememberSaveable { mutableStateOf("") }
    var precio by rememberSaveable { mutableStateOf("") }
    var costo by rememberSaveable { mutableStateOf("") }
    var programar by rememberSaveable { mutableStateOf(false) }
    var bajoCosto by rememberSaveable { mutableStateOf(false) }
    var nuevaPortada by rememberSaveable { mutableStateOf(false) }
    var fotoEnCurso by rememberSaveable { mutableStateOf<String?>(null) }
    var iniciado by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // El producto nuevo tiene identificador desde que se guarda por primera vez; las fotos se toman después.
    var idActual by rememberSaveable { mutableStateOf(id) }

    LaunchedEffect(vuelta, idActual) {
        clasificaciones = catalogo.clasificaciones()
        val p = idActual?.let { catalogo.producto(it) }
        producto = p
        if (!iniciado) {
            if (p != null) {
                codigo = p.codigo; nombre = p.nombre; presentacion = p.presentacion; descripcion = p.descripcion; unidad = p.unidad
                clasificacion = p.clasificacionId; precio = p.precio?.toPlainString()?.replace('.', ',') ?: ""; costo = p.costo?.toPlainString()?.replace('.', ',') ?: ""
                programar = p.rigeDesde != null
            } else clasificacion = clasificaciones.firstOrNull()?.id ?: ""
            iniciado = true
        }
        cargado = true
    }

    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val ruta = fotoEnCurso ?: return@rememberLauncherForActivityResult
        val pid = idActual ?: return@rememberLauncherForActivityResult
        val archivo = File(ruta)
        alcance.launch {
            val lista = ok && withContext(Dispatchers.IO) { archivo.exists() && Evidencias.reducir(archivo) }
            if (!lista) { archivo.delete(); if (ok) context.avisar("No se pudo procesar la foto. Intenta de nuevo.") }
            else {
                val sinFotos = producto?.let { it.fotosServidor.isEmpty() && it.fotosLocales.isEmpty() } ?: true
                catalogo.agregarFoto(pid, archivo.path, nuevaPortada || sinFotos)
                context.avisar("Foto guardada en el teléfono. Se sube con señal.")
                if (CentroReparto.hayRed(context)) CentroCatalogo.sincronizar(context)
            }
            fotoEnCurso = null
            vuelta++
        }
    }

    if (!cargado) return
    val p = producto
    val nuevo = p == null
    val editableAlta = nuevo || p?.soloLocal == true
    val precioNum = ReglasCatalogo.importe(precio)?.let(::BigDecimal)
    val costoNum = ReglasCatalogo.importe(costo)?.let(::BigDecimal)
    val margenMalo = precioNum != null && costoNum != null && precioNum <= costoNum

    fun validar(): String? = when {
        editableAlta && !Regex("[a-zA-Z0-9_-]{1,20}").matches(codigo.trim()) -> "El código lleva letras, números, guion o guion bajo (hasta 20)."
        nombre.isBlank() -> "Escribe el nombre."
        presentacion.isBlank() -> "Escribe la presentación (por ejemplo, Pieza o Bandeja)."
        editableAlta && clasificacion.isBlank() -> "Elige el tipo de carne. Descarga el catálogo con señal si no aparece ninguno."
        precio.isNotBlank() && precioNum == null -> "El precio lleva hasta dos decimales, por ejemplo 48 o 48,50."
        costo.isNotBlank() && costoNum == null -> "El costo lleva hasta dos decimales."
        puedePrecios && precioNum != null && costoNum == null && (nuevo || p?.costo == null) -> "Indica también el costo de referencia."
        margenMalo && !bajoCosto -> "El precio no supera el costo. Marca la casilla si igual quieres venderlo así."
        else -> null
    }

    Pagina {
        if (p != null && (p.soloLocal || p.sinSubir > 0)) item {
            Tarjeta(acento = Colores.aviso) {
                Text(if (p.soloLocal) "Este producto todavía no está en el servidor: se crea al subir." else "Tiene ${p.sinSubir} cambio(s) guardados en el teléfono, sin subir.")
            }
        }
        item {
            Tarjeta {
                Text("Datos", style = MaterialTheme.typography.titleLarge)
                if (editableAlta) {
                    OutlinedTextField(codigo, { codigo = it.uppercase() }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Código") }, singleLine = true)
                    Text("Unidad de venta", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelLarge)
                    Opciones(listOf("kg" to "Kilo", "g" to "Gramo", "unidad" to "Unidad"), unidad) { unidad = it }
                    Text("Tipo de carne", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge)
                    Opciones(clasificaciones.map { it.id to it.nombre }, clasificacion) { clasificacion = it }
                } else Dato("Código", "${p?.codigo} · ${p?.clasificacion} · por ${p?.unidad}")
                OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(presentacion, { presentacion = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Presentación") }, singleLine = true)
                OutlinedTextField(descripcion, { descripcion = it.take(400) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Descripción") }, minLines = 2)
            }
        }
        if (puedePrecios) item {
            Tarjeta {
                Text("Precio", style = MaterialTheme.typography.titleLarge)
                p?.programado?.let { Text("Ya hay un precio programado: $it", color = Colores.gris, style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(precio, { precio = it }, Modifier.weight(1f).padding(top = 8.dp), label = { Text("Precio de venta (Bs)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(costo, { costo = it }, Modifier.weight(1f).padding(top = 8.dp), label = { Text("Costo (Bs)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                Text("Desde cuándo rige", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelLarge)
                Opciones(listOf("subir" to "Cuando se suba", "manana" to "Mañana a las 6:00"), if (programar) "manana" else "subir") { programar = it == "manana" }
                Text(if (programar) "Rige desde mañana a las 6:00, aunque lo subas antes." else "Si ahora no tienes señal, rige desde que se suba, no desde que lo escribes.",
                    color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                if (margenMalo) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Checkbox(bajoCosto, { bajoCosto = it })
                    Text("El precio no supera el costo. Igual quiero venderlo así.", color = Colores.peligro, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (!nuevo) item {
            val v = p!!
            Tarjeta {
                Text("Fotos", style = MaterialTheme.typography.titleLarge)
                Text("La primera es la portada en la tienda. Las nuevas se guardan en el teléfono hasta subirlas.", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    v.fotosLocales.forEach { f ->
                        FotoConAcciones(f.ruta, local = true, portada = f.portada, alQuitar = {
                            alcance.launch { catalogo.quitarFoto(v.id, f.clave, esLocal = true)?.let { File(it).delete() }; vuelta++ }
                        }, alPortada = null)
                    }
                    v.fotosServidor.forEachIndexed { i, f ->
                        FotoConAcciones(f, local = false, portada = i == 0 && v.fotosLocales.none { it.portada },
                            alQuitar = { alcance.launch { catalogo.quitarFoto(v.id, f, esLocal = false); vuelta++ } },
                            alPortada = if (i == 0) null else ({ alcance.launch { catalogo.portada(v.id, f); vuelta++ } }))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(nuevaPortada, { nuevaPortada = it })
                    Text("La foto nueva será la portada")
                }
                BotonClaro("Tomar foto") {
                    val archivo = File(Evidencias.carpeta(context), "producto_${UUID.randomUUID()}.jpg")
                    fotoEnCurso = archivo.path
                    try { camara.launch(FileProvider.getUriForFile(context, "${context.packageName}.evidencias", archivo)) }
                    catch (ex: Exception) { context.avisar("No se encontró una aplicación de cámara.") }
                }
            }
        }
        item {
            error?.let { Text(it, color = Colores.peligro, modifier = Modifier.padding(bottom = 8.dp)) }
            BotonPrincipal(if (nuevo) "Guardar producto" else "Guardar cambios") {
                error = validar()
                if (error != null) return@BotonPrincipal
                alcance.launch {
                    val campos = CamposProducto(
                        codigo = if (editableAlta) codigo.trim() else null, nombre = nombre.trim(), presentacion = presentacion.trim(),
                        unidadVenta = if (editableAlta) unidad else null, descripcion = descripcion, clasificacionProductoId = if (editableAlta) clasificacion else null
                    )
                    val pr = if (puedePrecios) ReglasCatalogo.importe(precio) else null
                    val co = if (puedePrecios) ReglasCatalogo.importe(costo) else null
                    val rige = if (programar && pr != null) ReglasCatalogo.mananaALas6() else null
                    if (nuevo) idActual = catalogo.crear(campos, pr, co, rige, margenMalo && bajoCosto)
                    else catalogo.guardar(p!!.id, campos, pr, co, rige, margenMalo && bajoCosto)
                    val conRed = CentroReparto.hayRed(context)
                    context.avisar(when {
                        conRed -> "Guardado. Subiendo…"
                        nuevo -> "Guardado en el teléfono. Ahora puedes agregarle fotos; todo se sube con señal."
                        else -> "Guardado en el teléfono. Se sube solo cuando vuelva la señal."
                    })
                    if (conRed) CentroCatalogo.sincronizar(context)?.let { if (it.atencion > 0 || it.mensaje != null) context.avisar(it.texto()) }
                    if (!nuevo) estado.atras() else vuelta++
                }
            }
        }
    }
}

@Composable
private fun Opciones(opciones: List<Pair<String, String>>, elegido: String, alElegir: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEach { (valor, nombre) ->
            FilterChip(selected = valor == elegido, onClick = { alElegir(valor) }, label = { Text(nombre) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Colores.salviaSuave, selectedLabelColor = Colores.verdeOscuro))
        }
    }
}

@Composable
private fun FotoConAcciones(fuente: String, local: Boolean, portada: Boolean, alQuitar: () -> Unit, alPortada: (() -> Unit)?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            if (local) {
                val imagen = remember(fuente) { BitmapFactory.decodeFile(fuente, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap() }
                if (imagen != null) Image(imagen, "Foto sin subir", Modifier.size(96.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
            } else AsyncImage(Red.foto(fuente), "Foto del producto", contentScale = ContentScale.Crop, modifier = Modifier.size(96.dp).clip(RoundedCornerShape(10.dp)))
        }
        when {
            portada -> Insignia("Portada", Tono.EXITO)
            local -> Insignia("Sin subir", Tono.AVISO)
        }
        Row {
            if (alPortada != null) TextButton(onClick = alPortada) { Text("Portada") }
            TextButton(onClick = alQuitar) { Text("Quitar", color = Colores.peligro) }
        }
    }
}
