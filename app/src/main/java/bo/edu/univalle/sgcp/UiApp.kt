package bo.edu.univalle.sgcp

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.launch

/** Cada pantalla de la app. El título va en la barra superior. */
sealed class Pantalla(val titulo: String) {
    data object Inicio : Pantalla("Inicio")
    data object Buscar : Pantalla("Buscar")
    data object Secciones : Pantalla("Secciones")
    data object Cuenta : Pantalla("Mi cuenta")
    data object Reparto : Pantalla("Mi reparto")
    data object Tienda : Pantalla("Tienda")
    data object MiSeleccion : Pantalla("Mi selección")
    data object MisPedidos : Pantalla("Mis pedidos")
    data object MisAvisos : Pantalla("Mis avisos")
    data object MiAtencion : Pantalla("Atención")
    data class DeSeccion(val seccion: Seccion) : Pantalla(seccion.titulo)
    data class PedidoDetalle(val id: String, val codigo: String = "") : Pantalla(codigo.ifBlank { "Pedido" })
    data class CotizacionDetalle(val id: String, val codigo: String = "") : Pantalla(codigo.ifBlank { "Cotización" })
    data class ClienteDetalle(val id: String, val nombre: String = "") : Pantalla(nombre.ifBlank { "Cliente" })
    data class Producto(val id: String, val nombre: String = "") : Pantalla(nombre.ifBlank { "Producto" })
    data class SeguimientoPedido(val codigo: String, val pedido: String = "") : Pantalla(pedido.ifBlank { "Seguimiento" })
    data class Captura(val entregaId: String) : Pantalla("Registrar recepción")
    data class EditarProducto(val id: String?) : Pantalla(if (id == null) "Producto nuevo" else "Editar producto")
}

fun raiz(p: Pestana): Pantalla = when (p) {
    Pestana.INICIO -> Pantalla.Inicio
    Pestana.BUSCAR -> Pantalla.Buscar
    Pestana.SECCIONES -> Pantalla.Secciones
    Pestana.REPARTO -> Pantalla.Reparto
    Pestana.TIENDA -> Pantalla.Tienda
    Pestana.SELECCION -> Pantalla.MiSeleccion
    Pestana.MIS_PEDIDOS -> Pantalla.MisPedidos
    Pestana.CUENTA -> Pantalla.Cuenta
}

private fun icono(p: Pestana): ImageVector = when (p) {
    Pestana.INICIO -> Icons.Filled.Home
    Pestana.BUSCAR -> Icons.Filled.Search
    Pestana.SECCIONES -> Icons.Filled.Menu
    Pestana.REPARTO -> Icons.Filled.LocationOn
    Pestana.TIENDA -> Icons.Filled.Star
    Pestana.SELECCION -> Icons.Filled.ShoppingCart
    Pestana.MIS_PEDIDOS -> Icons.AutoMirrored.Filled.List
    Pestana.CUENTA -> Icons.Filled.AccountCircle
}

/** Estado de la app: sesión, pestaña actual, el historial de cada pestaña y la selección del comprador. */
class EstadoApp(context: Context, private val almacen: GuardaSesion = AlmacenSesion(context)) {
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    var sesion by mutableStateOf(almacen.leer())
        private set
    /** Sin sesión, mirando la tienda. */
    var invitado by mutableStateOf(false)
    var pestana by mutableStateOf(Pestana.INICIO)
    val pilas = mutableStateMapOf<Pestana, SnapshotStateList<Pantalla>>()
    val seleccion = mutableStateListOf<ItemSeleccion>().apply { addAll(leerSeleccion()) }

    val perfil: Perfil? get() = sesion?.perfil()
    val pestanas: List<Pestana> get() = perfil?.let { Perfiles.pestanas(it) } ?: listOf(Pestana.TIENDA, Pestana.SELECCION, Pestana.CUENTA)

    fun pila(p: Pestana = pestana): SnapshotStateList<Pantalla> = pilas.getOrPut(p) { mutableStateListOf(raiz(p)) }
    val actual: Pantalla get() = pila().last()

    fun ir(p: Pantalla) {
        // Las raíces de otra pestaña se abren en su pestaña, para no duplicar historiales.
        val destino = Pestana.entries.firstOrNull { raiz(it) == p && it in pestanas }
        if (destino != null) { pestana = destino; return }
        pila().add(p)
    }

    fun elegirPestana(p: Pestana) {
        if (p == pestana) { val pl = pila(); while (pl.size > 1) pl.removeAt(pl.lastIndex) } else pestana = p
    }

    /** Atrás: primero dentro de la pestaña, luego a la primera pestaña. False si ya no hay adónde volver. */
    fun atras(): Boolean {
        val pl = pila()
        if (pl.size > 1) { pl.removeAt(pl.lastIndex); return true }
        if (pestana != pestanas.first()) { pestana = pestanas.first(); return true }
        return false
    }

    fun entrar(r: AccesoRespuesta) {
        val s = SesionGuardada(r.token, r.expira, r.usuario.nombre, Red.urlBase, r.usuario.id, r.usuario.roles, r.usuario.permisos)
        almacen.guardar(s)
        Red.token = s.token
        pilas.clear()
        invitado = false
        sesion = s
        pestana = pestanas.first()
    }

    fun actualizarPerfil(p: Perfil) {
        val s = sesion ?: return
        val nueva = s.copy(nombre = p.nombre, roles = p.roles, permisos = p.permisos, usuarioId = p.id)
        if (nueva != s) { almacen.guardar(nueva); sesion = nueva; if (pestana !in pestanas) pestana = pestanas.first() }
    }

    fun salir() {
        almacen.borrar()
        Red.token = null
        sesion = null
        pilas.clear()
        invitado = false
    }

    /** Sesión vencida: se conserva lo capturado sin enviar; hay que volver a entrar. */
    var vencida by mutableStateOf(false)

    fun guardarSeleccion() {
        prefs.edit().putString("seleccion", Gson().toJson(seleccion.toList())).apply()
    }

    private fun leerSeleccion(): List<ItemSeleccion> = runCatching {
        val tipo = object : TypeToken<List<ItemSeleccion>>() {}.type
        Gson().fromJson<List<ItemSeleccion>>(prefs.getString("seleccion", null) ?: return emptyList(), tipo)
    }.getOrNull().orEmpty()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSgcp(estado: EstadoApp, alSalirDeLaApp: () -> Unit) {
    val sesion = estado.sesion
    if ((sesion == null || estado.vencida) && !estado.invitado) {
        Acceso(estado)
        return
    }
    LaunchedEffect(sesion?.token) {
        // Al abrir con una sesión guardada se refrescan los permisos; un 401 lleva a iniciar sesión.
        if (sesion != null) runCatching { estado.actualizarPerfil(Red.api.yo()) }.onFailure { if (Red.traducir(it).sesionVencida) estado.vencida = true }
    }
    val entorno = remember(estado) { Entorno(alVencerSesion = { estado.vencida = true }, ir = { estado.ir(it) }) }
    BackHandler { if (!estado.atras()) alSalirDeLaApp() }
    val pantalla = estado.actual
    val esRaiz = estado.pila().size == 1
    CompositionLocalProvider(LocalEntorno provides entorno) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (esRaiz && pantalla == Pantalla.Inicio) "Hola, ${sesion?.nombre?.substringBefore(' ') ?: ""}" else pantalla.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { if (!esRaiz) IconButton(onClick = { estado.atras() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
                    actions = {
                        if (sesion != null && Pestana.BUSCAR !in estado.pestanas && !Perfiles.esComprador(estado.perfil!!))
                            IconButton(onClick = { estado.ir(Pantalla.Buscar) }) { Icon(Icons.Filled.Search, "Buscar") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Colores.verdeOscuro, titleContentColor = Color.White, navigationIconContentColor = Color.White, actionIconContentColor = Color.White)
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Colores.papel) {
                    estado.pestanas.forEach { p ->
                        NavigationBarItem(
                            selected = p == estado.pestana,
                            onClick = { estado.elegirPestana(p) },
                            icon = {
                                if (p == Pestana.SELECCION && estado.seleccion.isNotEmpty())
                                    BadgedBox(badge = { Badge { Text(estado.seleccion.size.toString()) } }) { Icon(icono(p), null) }
                                else Icon(icono(p), null)
                            },
                            label = { Text(p.titulo, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Colores.verde, selectedTextColor = Colores.verde, indicatorColor = Colores.salviaSuave)
                        )
                    }
                }
            },
            containerColor = Colores.crema
        ) { relleno ->
            Box(Modifier.padding(relleno).fillMaxSize().imePadding()) {
                Contenido(estado, pantalla)
            }
        }
    }
}

@Composable
private fun Contenido(estado: EstadoApp, p: Pantalla) {
    val perfil = estado.perfil
    when (p) {
        Pantalla.Inicio -> perfil?.let { Inicio(it) }
        Pantalla.Buscar -> Buscar()
        Pantalla.Secciones -> perfil?.let { Secciones(it) }
        Pantalla.Cuenta -> if (estado.invitado) Acceso(estado) else Cuenta(estado)
        Pantalla.Reparto -> Reparto(estado)
        Pantalla.Tienda -> Tienda(estado)
        Pantalla.MiSeleccion -> MiSeleccion(estado)
        Pantalla.MisPedidos -> MisPedidos()
        Pantalla.MisAvisos -> MisAvisos()
        Pantalla.MiAtencion -> MiAtencion()
        is Pantalla.DeSeccion -> perfil?.let { PantallaSeccion(p.seccion, estado) }
        is Pantalla.PedidoDetalle -> PedidoDetalle(p.id, perfil)
        is Pantalla.CotizacionDetalle -> CotizacionDetalle(p.id, perfil)
        is Pantalla.ClienteDetalle -> ClienteDetalle(p.id)
        is Pantalla.Producto -> ProductoDetalle(p.id, estado)
        is Pantalla.SeguimientoPedido -> SeguimientoPantalla(p.codigo)
        is Pantalla.Captura -> CapturaRecepcion(estado, p.entregaId)
        is Pantalla.EditarProducto -> EditarProducto(estado, p.id)
    }
}

// ---------- Acceso ----------

@Composable
fun Acceso(estado: EstadoApp) {
    var registrando by remember { mutableStateOf(false) }
    if (registrando) { Registro(estado) { registrando = false }; return }
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    var login by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val guardada = estado.sesion
    fun entrar() {
        if (login.isBlank() || clave.isBlank()) { error = "Escribe tu usuario y tu contraseña."; return }
        ocupado = true; error = null
        alcance.launch {
            try {
                estado.entrar(Red.api.acceder(AccesoPeticion(login.trim(), clave, Red.dispositivo())))
                estado.vencida = false
            } catch (e: Throwable) {
                val f = Red.traducir(e)
                error = if (f.estado == 401) "Usuario o contraseña incorrectos." else f.message
            } finally { ocupado = false }
        }
    }
    Surface(Modifier.fillMaxSize(), color = Colores.crema, contentColor = Colores.tinta) { Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Image(painterResource(R.drawable.sgcp_logo), contentDescription = "SGCP", modifier = Modifier.size(84.dp))
        Text(if (estado.vencida) "Tu sesión venció" else "Bienvenido", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (estado.vencida) "Vuelve a entrar para seguir. Lo que registraste sin señal sigue guardado en el teléfono."
            else "Entra con la misma cuenta de la web. Clientes, personal y repartidores usan esta app.",
            color = Colores.gris
        )
        OutlinedTextField(login, { login = it }, label = { Text("Usuario") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
        OutlinedTextField(clave, { clave = it }, label = { Text("Contraseña") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { entrar() }))
        error?.let { Text(it, color = Colores.peligro, modifier = Modifier.semantics { contentDescription = "Error: $it" }) }
        BotonPrincipal("Entrar", ocupado = ocupado) { entrar() }
        if (estado.vencida && guardada != null && puedeRepartir(guardada.perfil())) {
            Tarjeta(acento = Colores.aviso) {
                Text("¿Estás sin señal?", style = MaterialTheme.typography.titleMedium)
                Text("Puedes registrar recepciones de lo que ya descargaste. Se enviarán cuando vuelvas a entrar con señal.", color = Colores.gris)
                TextButton(onClick = { estado.vencida = false; estado.pestana = Pestana.REPARTO }) { Text("Registrar sin señal") }
            }
        }
        if (!estado.vencida) {
            Spacer(Modifier.height(8.dp))
            BotonClaro("Ver productos sin entrar") { estado.invitado = true; estado.pestana = Pestana.TIENDA }
            TextButton(onClick = { registrando = true }, modifier = Modifier.fillMaxWidth()) { Text("¿Eres cliente y no tienes cuenta? Créala aquí") }
        } else {
            TextButton(onClick = { estado.salir(); estado.vencida = false }, modifier = Modifier.fillMaxWidth()) { Text("Entrar con otra cuenta") }
        }
    } }
}

@Composable
private fun Registro(estado: EstadoApp, volver: () -> Unit) {
    val alcance = rememberCoroutineScope()
    var nombre by remember { mutableStateOf("") }
    var telefono by remember { mutableStateOf("") }
    var correo by remember { mutableStateOf("") }
    var login by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var ofertas by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    BackHandler { volver() }
    Surface(Modifier.fillMaxSize(), color = Colores.crema, contentColor = Colores.tinta) { Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).imePadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Crear tu cuenta", style = MaterialTheme.typography.headlineMedium)
        Text("Para pedir cotizaciones y seguir tus pedidos desde el teléfono.", color = Colores.gris)
        OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre o negocio") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(telefono, { telefono = it }, label = { Text("Teléfono (WhatsApp)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        OutlinedTextField(correo, { correo = it }, label = { Text("Correo") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        OutlinedTextField(login, { login = it }, label = { Text("Usuario") }, supportingText = { Text("Letras, números, punto o guion; de 3 a 80.") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(clave, { clave = it }, label = { Text("Contraseña") }, supportingText = { Text("Al menos 10 caracteres.") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(ofertas, { ofertas = it })
            Text("Quiero recibir ofertas por WhatsApp (puedo dejar de recibirlas cuando quiera).")
        }
        error?.let { Text(it, color = Colores.peligro) }
        BotonPrincipal("Crear cuenta", ocupado = ocupado) {
            error = when {
                nombre.isBlank() || correo.isBlank() || login.isBlank() -> "Completa nombre, correo y usuario."
                !Regex("[a-zA-Z0-9._-]{3,80}").matches(login.trim()) -> "El usuario solo admite letras, números, punto, guion y guion bajo (3 a 80)."
                clave.length < 10 -> "La contraseña debe tener al menos 10 caracteres."
                else -> null
            }
            if (error != null) return@BotonPrincipal
            ocupado = true
            alcance.launch {
                try {
                    Red.exigir(Red.api.registrar(RegistroPeticion(nombre.trim(), login.trim(), correo.trim(), clave, telefono.trim().ifBlank { null }, ofertas)))
                    estado.entrar(Red.api.acceder(AccesoPeticion(login.trim(), clave, Red.dispositivo())))
                } catch (e: Throwable) { error = Red.traducir(e).message } finally { ocupado = false }
            }
        }
        TextButton(onClick = volver, modifier = Modifier.fillMaxWidth()) { Text("Ya tengo cuenta") }
    } }
}
