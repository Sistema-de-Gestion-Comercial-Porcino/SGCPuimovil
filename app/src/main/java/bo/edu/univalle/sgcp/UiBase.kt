package bo.edu.univalle.sgcp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* Sprint 6 · Tema y piezas comunes de la app en Compose. Colores de la web (Paleta) para que se vea como un solo sistema. */

object Colores {
    val verde = Color(Paleta.VERDE)
    val verdeOscuro = Color(Paleta.VERDE_OSCURO)
    val crema = Color(Paleta.CREMA)
    val cremaHonda = Color(Paleta.CREMA_HONDA)
    val papel = Color(Paleta.PAPEL)
    val linea = Color(Paleta.LINEA)
    val tinta = Color(Paleta.TINTA)
    val tintaSuave = Color(Paleta.TINTA_SUAVE)
    val gris = Color(Paleta.GRIS)
    val salviaSuave = Color(Paleta.SALVIA_SUAVE)
    val arcilla = Color(Paleta.ARCILLA)
    val peligro = Color(Paleta.PELIGRO)
    val aviso = Color(Paleta.AVISO)
}

private val esquema = lightColorScheme(
    primary = Colores.verde, onPrimary = Color.White, primaryContainer = Colores.salviaSuave, onPrimaryContainer = Colores.verdeOscuro,
    secondary = Colores.arcilla, onSecondary = Color.White, secondaryContainer = Color(0xFFF5E3DA), onSecondaryContainer = Color(Paleta.ARCILLA_OSCURA),
    background = Colores.crema, onBackground = Colores.tinta, surface = Colores.papel, onSurface = Colores.tinta,
    surfaceVariant = Colores.cremaHonda, onSurfaceVariant = Colores.tintaSuave, surfaceContainer = Colores.crema,
    surfaceContainerLow = Colores.papel, surfaceContainerHigh = Colores.cremaHonda, outline = Colores.linea, outlineVariant = Colores.linea,
    error = Colores.peligro, onError = Color.White
)

private val titulos = FontFamily.Serif
private val tipografia = Typography().let { t ->
    t.copy(
        headlineMedium = t.headlineMedium.copy(fontFamily = titulos, fontWeight = FontWeight.Bold, fontSize = 26.sp),
        headlineSmall = t.headlineSmall.copy(fontFamily = titulos, fontWeight = FontWeight.Bold, fontSize = 22.sp),
        titleLarge = t.titleLarge.copy(fontFamily = titulos, fontWeight = FontWeight.Bold, fontSize = 20.sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        bodyLarge = t.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = t.bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp),
        labelSmall = t.labelSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
    )
}

@Composable
fun TemaSgcp(contenido: @Composable () -> Unit) = MaterialTheme(colorScheme = esquema, typography = tipografia, content = contenido)

// ---------- Acciones del sistema ----------

/** Muestra el aviso en el hilo principal aunque lo pida una corrutina que terminó en otro hilo. */
fun Context.avisar(texto: String) {
    val principal = android.os.Looper.getMainLooper()
    if (android.os.Looper.myLooper() == principal) Toast.makeText(this, texto, Toast.LENGTH_LONG).show()
    else android.os.Handler(principal).post { Toast.makeText(this, texto, Toast.LENGTH_LONG).show() }
}

fun Context.abrir(uri: String?, sinApp: String = "No hay una aplicación para abrir esto.") {
    if (uri.isNullOrBlank()) return
    val accion = if (uri.startsWith("tel:")) Intent.ACTION_DIAL else Intent.ACTION_VIEW
    try { startActivity(Intent(accion, Uri.parse(uri))) } catch (e: Exception) { avisar(sinApp) }
}

/** wa.me con el número de Bolivia (591) si el teléfono no trae código de país. */
fun enlaceWhatsApp(telefono: String?, texto: String = ""): String? {
    val digitos = telefono?.filter(Char::isDigit).orEmpty()
    if (digitos.length < 7) return null
    val numero = if (digitos.length == 8) "591$digitos" else digitos
    return "https://wa.me/$numero" + if (texto.isBlank()) "" else "?text=" + Uri.encode(texto)
}

/** Lo que la pantalla necesita de la app: avisar que la sesión venció y navegar. */
class Entorno(val alVencerSesion: () -> Unit, val ir: (Pantalla) -> Unit)
val LocalEntorno = staticCompositionLocalOf<Entorno> { error("Sin entorno") }

// ---------- Carga con estados claros ----------

sealed interface Carga<out T> {
    data object Cargando : Carga<Nothing>
    data class Lista<T>(val datos: T) : Carga<T>
    data class Error(val fallo: FalloApi) : Carga<Nothing>
}

/**
 * Carga datos de la API con «cargando», error con reintento y deslizar hacia abajo para actualizar.
 * [clave] cambia la consulta (por ejemplo, el texto de búsqueda).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Cargar(
    vararg clave: Any?,
    cargar: suspend () -> T,
    contenido: @Composable (datos: T, recargar: () -> Unit) -> Unit
) {
    val entorno = LocalEntorno.current
    var estado by remember(*clave) { mutableStateOf<Carga<T>>(Carga.Cargando) }
    var vuelta by remember(*clave) { mutableIntStateOf(0) }
    var actualizando by remember { mutableStateOf(false) }
    LaunchedEffect(vuelta, *clave) {
        estado = try { Carga.Lista(cargar()) } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            val f = Red.traducir(e)
            if (f.sesionVencida) entorno.alVencerSesion()
            if (estado is Carga.Lista<*> && actualizando) estado else Carga.Error(f)
        }
        actualizando = false
    }
    val recargar: () -> Unit = { actualizando = true; vuelta += 1 }
    PullToRefreshBox(isRefreshing = actualizando, onRefresh = recargar, modifier = Modifier.fillMaxSize()) {
        when (val e = estado) {
            is Carga.Cargando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is Carga.Error -> ErrorConReintento(e.fallo) { estado = Carga.Cargando; vuelta += 1 }
            is Carga.Lista -> contenido(e.datos, recargar)
        }
    }
}

@Composable
fun ErrorConReintento(fallo: FalloApi, reintentar: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp)) {
        item {
            Tarjeta(acento = if (fallo.sinConexion) Colores.aviso else Colores.peligro) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null, tint = if (fallo.sinConexion) Colores.aviso else Colores.peligro)
                    Spacer(Modifier.width(8.dp))
                    Text(if (fallo.sinConexion) "Sin conexión" else "No se pudo cargar", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Text(fallo.message.orEmpty(), color = Colores.tintaSuave)
                Spacer(Modifier.height(12.dp))
                Button(onClick = reintentar) { Text("Intentar de nuevo") }
            }
        }
    }
}

// ---------- Piezas visuales ----------

@Composable
fun Tarjeta(modifier: Modifier = Modifier, acento: Color? = null, alTocar: (() -> Unit)? = null, contenido: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().let { if (alTocar != null) it.clickable(onClick = alTocar) else it },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Colores.papel),
        border = BorderStroke(1.dp, Colores.linea)
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            if (acento != null) Box(Modifier.width(4.dp).fillMaxHeight().background(acento))
            Column(Modifier.padding(16.dp), content = contenido)
        }
    }
}

@Composable
fun Insignia(texto: String, tono: Tono) {
    Surface(color = Color(tono.fondo), contentColor = Color(tono.texto), shape = RoundedCornerShape(50)) {
        Text(texto, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
fun Etiqueta(texto: String, modifier: Modifier = Modifier) =
    Text(texto.uppercase(), modifier.padding(top = 18.dp, bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.labelSmall, color = Colores.tintaSuave)

@Composable
fun Cifra(valor: String, nombre: String, tono: Tono = Tono.NEUTRO, modifier: Modifier = Modifier, alTocar: (() -> Unit)? = null) {
    Surface(
        modifier = modifier.let { if (alTocar != null) it.clickable(onClick = alTocar) else it },
        color = Color(tono.fondo), contentColor = Color(tono.texto), shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(valor, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(nombre, style = MaterialTheme.typography.bodySmall, maxLines = 2)
        }
    }
}

/** Fila tocable de una lista: título, detalle, insignia opcional y flecha. */
@Composable
fun FilaLista(
    titulo: String,
    detalle: String? = null,
    insignia: Pair<String, Tono>? = null,
    extra: String? = null,
    icono: ImageVector? = null,
    alTocar: (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().let { if (alTocar != null) it.clickable(onClick = alTocar) else it }.padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icono != null) {
            Box(Modifier.size(38.dp).background(Colores.salviaSuave, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icono, null, tint = Colores.verde, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detalle.isNullOrBlank()) Text(detalle, style = MaterialTheme.typography.bodyMedium, color = Colores.gris, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (insignia != null) Insignia(insignia.first, insignia.second)
            if (extra != null) Text(extra, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
        }
        if (alTocar != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Colores.gris)
    }
    HorizontalDivider(color = Colores.linea)
}

@Composable
fun Vacio(titulo: String, detalle: String) {
    Tarjeta(acento = Colores.arcilla) {
        Text(titulo, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(detalle, color = Colores.gris)
    }
}

/** Lista con margen y espacio entre tarjetas. */
@Composable
fun Pagina(contenido: LazyListScope.() -> Unit) =
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = contenido)

/** Lista de filas a todo el ancho, sobre papel. */
@Composable
fun ListaFilas(contenido: LazyListScope.() -> Unit) =
    LazyColumn(Modifier.fillMaxSize().background(Colores.papel), contentPadding = PaddingValues(bottom = 24.dp), content = contenido)

@Composable
fun Dato(nombre: String, valor: String?) {
    if (valor.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(nombre, Modifier.weight(0.42f), color = Colores.gris, style = MaterialTheme.typography.bodyMedium)
        Text(valor, Modifier.weight(0.58f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun BotonPrincipal(texto: String, modifier: Modifier = Modifier, habilitado: Boolean = true, ocupado: Boolean = false, alTocar: () -> Unit) {
    Button(onClick = alTocar, enabled = habilitado && !ocupado, modifier = modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp)) {
        if (ocupado) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        else Text(texto, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun BotonClaro(texto: String, modifier: Modifier = Modifier, color: Color = Colores.verde, habilitado: Boolean = true, alTocar: () -> Unit) {
    OutlinedButton(
        onClick = alTocar, enabled = habilitado, modifier = modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (habilitado) color.copy(alpha = 0.5f) else Colores.linea),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color), contentPadding = PaddingValues(horizontal = 12.dp)
    ) { Text(texto, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
fun FilaBotones(contenido: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), content = contenido)

val estiloMonto = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
