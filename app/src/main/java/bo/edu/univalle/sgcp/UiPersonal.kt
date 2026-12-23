package bo.edu.univalle.sgcp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun iconoSeccion(s: Seccion): ImageVector = when (s) {
    Seccion.POR_AVISAR -> Icons.AutoMirrored.Filled.Send
    Seccion.ATENCION -> Icons.Filled.Email
    Seccion.LO_QUE_ESPERAN -> Icons.Filled.Notifications
    Seccion.CLIENTES -> Icons.Filled.Person
    Seccion.COTIZACIONES -> Icons.Filled.Edit
    Seccion.PEDIDOS -> Icons.Filled.ShoppingCart
    Seccion.ENTREGAS -> Icons.Filled.LocationOn
    Seccion.COBROS -> Icons.Filled.DateRange
    Seccion.NOTAS -> Icons.AutoMirrored.Filled.List
    Seccion.NEGOCIO -> Icons.Filled.Info
    Seccion.STOCK_BAJO -> Icons.Filled.Warning
    Seccion.EXISTENCIAS -> Icons.Filled.Home
    Seccion.POR_PRODUCIR -> Icons.Filled.Build
    Seccion.REPARTO -> Icons.Filled.Place
    Seccion.CATALOGO -> Icons.Filled.Create
    Seccion.TIENDA -> Icons.Filled.Star
}

// ---------- Inicio ----------

/** Lo que el inicio junta en una sola carga; cada parte puede faltar si el perfil no la ve. */
data class ResumenInicio(
    val tablero: Tablero?, val porAvisar: Int?, val atencion: Int?, val porRevisar: Int?, val stockBajo: Int?, val porProducir: Int?, val vencidos: Int?
)

@Composable
fun Inicio(perfil: Perfil) {
    val entorno = LocalEntorno.current
    val secciones = remember(perfil) { Perfiles.secciones(perfil) }
    Cargar(perfil.id, cargar = {
        coroutineScope {
            suspend fun <T> si(s: Seccion, f: suspend () -> T): T? = if (s in secciones) runCatching { f() }.getOrNull() else null
            val tablero = async { runCatching { Red.api.tablero() }.getOrNull() }
            val avisar = async { si(Seccion.POR_AVISAR) { Red.api.porAvisar().size } }
            val atencion = async { si(Seccion.ATENCION) { Red.api.atenciones().count { it.estado == "PENDIENTE" } } }
            val revisar = async { si(Seccion.COTIZACIONES) { Red.api.cotizaciones(pendienteRevision = true, tamano = 10).totalRegistros } }
            val stock = async { si(Seccion.STOCK_BAJO) { Red.api.stockBajo().size } }
            val producir = async { si(Seccion.POR_PRODUCIR) { Red.api.porProducir().size } }
            val vencidos = async { si(Seccion.COBROS) { Red.api.recordatorios().count { it.estado == "VENCIDO" } } }
            ResumenInicio(tablero.await(), avisar.await(), atencion.await(), revisar.await(), stock.await(), producir.await(), vencidos.await())
        }
    }) { r, _ ->
        Pagina {
            item {
                Tarjeta(alTocar = { entorno.ir(Pantalla.Buscar) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Search, null, tint = Colores.gris)
                        Spacer(Modifier.width(10.dp))
                        Text("Busca un pedido, cliente, producto o lote", color = Colores.gris)
                    }
                }
            }
            val t = r.tablero
            if (t != null) item {
                Etiqueta("Hoy")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    t.vendido?.let { Cifra(Montos.bs(it.hoy), "vendido en ${it.pedidos} pedido(s)", Tono.EXITO, Modifier.weight(1f)) }
                    if (Seccion.COBROS in secciones) t.cobrado?.let { Cifra(Montos.bs(it.hoy), "cobrado", Tono.NEUTRO, Modifier.weight(1f)) }
                }
                t.operacion?.let { o ->
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Cifra("${o.sinPreparar}", "pedidos sin preparar", if (o.sinPreparar > 0) Tono.AVISO else Tono.NEUTRO, Modifier.weight(1f),
                            alTocar = if (Seccion.PEDIDOS in secciones) ({ entorno.ir(Pantalla.DeSeccion(Seccion.PEDIDOS)) }) else null)
                        Cifra("${o.entregasPendientes}", "entregas pendientes", if (o.entregasPendientes > 0) Tono.AVISO else Tono.NEUTRO, Modifier.weight(1f),
                            alTocar = if (Seccion.ENTREGAS in secciones) ({ entorno.ir(Pantalla.DeSeccion(Seccion.ENTREGAS)) }) else null)
                    }
                }
                if (Seccion.COBROS in secciones) t.porCobrar?.takeIf { it.total > 0 }?.let { pc ->
                    Spacer(Modifier.height(10.dp))
                    Cifra(Montos.bs(pc.total), "por cobrar a ${pc.clientes} cliente(s)" + if (pc.vencido > 0) " · ${Montos.bs(pc.vencido)} vencido" else "",
                        if (pc.vencido > 0) Tono.PELIGRO else Tono.NEUTRO, Modifier.fillMaxWidth()) { entorno.ir(Pantalla.DeSeccion(Seccion.COBROS)) }
                }
            }
            val pendientes = listOfNotNull(
                r.porAvisar?.takeIf { it > 0 }?.let { Triple(Seccion.POR_AVISAR, it, "mensaje(s) por mandar") },
                r.atencion?.takeIf { it > 0 }?.let { Triple(Seccion.ATENCION, it, "cliente(s) esperan respuesta") },
                r.porRevisar?.takeIf { it > 0 }?.let { Triple(Seccion.COTIZACIONES, it, "solicitud(es) por revisar") },
                r.vencidos?.takeIf { it > 0 }?.let { Triple(Seccion.COBROS, it, "cobro(s) vencido(s)") },
                r.stockBajo?.takeIf { it > 0 }?.let { Triple(Seccion.STOCK_BAJO, it, "producto(s) bajo su mínimo") },
                r.porProducir?.takeIf { it > 0 }?.let { Triple(Seccion.POR_PRODUCIR, it, "producto(s) por producir") }
            )
            if (pendientes.isNotEmpty()) {
                item { Etiqueta("Necesita tu atención") }
                items(pendientes) { (s, n, texto) ->
                    Tarjeta(acento = Colores.arcilla, alTocar = { entorno.ir(Pantalla.DeSeccion(s)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("$n", style = estiloMonto, color = Colores.arcilla)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.titulo, style = MaterialTheme.typography.titleMedium)
                                Text(texto, color = Colores.gris)
                            }
                            Icon(iconoSeccion(s), null, tint = Colores.verde)
                        }
                    }
                }
            } else item { Etiqueta("Necesita tu atención"); Vacio("Todo al día", "No hay mensajes, solicitudes ni alertas pendientes.") }
            item { Etiqueta("Ir a") }
            item { RejillaSecciones(Perfiles.accesosInicio(perfil)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RejillaSecciones(lista: List<Seccion>) {
    val entorno = LocalEntorno.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 3) {
        lista.forEach { s ->
            Column(
                Modifier.weight(1f).background(Colores.papel, RoundedCornerShape(14.dp)).clickable { entorno.ir(Pantalla.DeSeccion(s)) }.padding(vertical = 14.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(42.dp).background(Colores.salviaSuave, CircleShape), contentAlignment = Alignment.Center) { Icon(iconoSeccion(s), null, tint = Colores.verde) }
                Spacer(Modifier.height(6.dp))
                Text(s.titulo, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------- Secciones y búsqueda ----------

@Composable
fun Secciones(perfil: Perfil) {
    val entorno = LocalEntorno.current
    val secciones = remember(perfil) { Perfiles.secciones(perfil) }
    ListaFilas {
        Seccion.GRUPOS.forEach { grupo ->
            val delGrupo = secciones.filter { it.grupo == grupo }
            if (delGrupo.isNotEmpty()) {
                item { Etiqueta(grupo, Modifier.padding(horizontal = 16.dp)) }
                items(delGrupo) { s -> FilaLista(s.titulo, s.descripcion, icono = iconoSeccion(s)) { entorno.ir(Pantalla.DeSeccion(s)) } }
            }
        }
    }
}

@Composable
fun Buscar() {
    val entorno = LocalEntorno.current
    val context = LocalContext.current
    var texto by remember { mutableStateOf("") }
    var consulta by remember { mutableStateOf("") }
    LaunchedEffect(texto) { delay(350); consulta = texto.trim() }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(texto, { texto = it }, Modifier.fillMaxWidth().padding(16.dp), singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text("Pedido, código de seguimiento, cliente, producto, lote…") })
        if (consulta.length < 2) {
            Box(Modifier.padding(16.dp)) { Vacio("Busca en todo el sistema", "Escribe al menos dos letras. Solo aparece lo que tu perfil puede ver.") }
        } else Cargar(consulta, cargar = { Red.api.buscar(consulta) }) { lista, _ ->
            if (lista.isEmpty()) Box(Modifier.padding(16.dp)) { Vacio("Sin resultados", "No encontramos «$consulta».") }
            else ListaFilas {
                items(lista) { r ->
                    val destino: Pantalla? = when (r.tipo) {
                        "PEDIDO" -> Pantalla.PedidoDetalle(r.id, r.codigo)
                        "COTIZACION" -> Pantalla.CotizacionDetalle(r.id, r.codigo)
                        "CLIENTE" -> Pantalla.ClienteDetalle(r.id, r.titulo)
                        "PRODUCTO" -> Pantalla.Producto(r.id, r.titulo)
                        "LOTE" -> Pantalla.DeSeccion(Seccion.EXISTENCIAS)
                        else -> null
                    }
                    FilaLista(listOf(r.codigo, r.titulo).filter { it.isNotBlank() }.distinct().joinToString(" · "), r.detalle,
                        insignia = Estados.nombre(r.tipo) to Tono.NEUTRO) {
                        if (destino != null) entorno.ir(destino) else context.avisar("Este registro se consulta en la web.")
                    }
                }
            }
        }
    }
}

@Composable
fun PantallaSeccion(s: Seccion, estado: EstadoApp) {
    when (s) {
        Seccion.POR_AVISAR -> PorAvisar()
        Seccion.ATENCION -> AtencionClientes()
        Seccion.LO_QUE_ESPERAN -> LoQueEsperan()
        Seccion.CLIENTES -> Clientes()
        Seccion.COTIZACIONES -> Cotizaciones()
        Seccion.PEDIDOS -> Pedidos()
        Seccion.ENTREGAS -> Entregas()
        Seccion.COBROS -> PorCobrarPantalla()
        Seccion.NOTAS -> Notas()
        Seccion.NEGOCIO -> NegocioPantalla()
        Seccion.STOCK_BAJO -> StockBajoPantalla()
        Seccion.EXISTENCIAS -> Existencias()
        Seccion.POR_PRODUCIR -> PorProducirPantalla()
        Seccion.REPARTO -> Reparto(estado)
        Seccion.CATALOGO -> MiCatalogo(estado)
        Seccion.TIENDA -> Tienda(estado)
    }
}

/** Filtros en una fila que se desplaza: un toque cambia la lista. */
@Composable
fun Filtros(opciones: List<Pair<String?, String>>, elegido: String?, alElegir: (String?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEach { (valor, nombre) ->
            FilterChip(selected = valor == elegido, onClick = { alElegir(valor) }, label = { Text(nombre) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Colores.salviaSuave, selectedLabelColor = Colores.verdeOscuro))
        }
    }
}

@Composable
fun CampoBusqueda(texto: String, pista: String, alCambiar: (String) -> Unit) =
    OutlinedTextField(texto, alCambiar, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text(pista) })

/** Texto de búsqueda que espera a que el usuario deje de escribir. */
@Composable
fun busquedaDiferida(texto: String): String {
    var valor by remember { mutableStateOf(texto) }
    LaunchedEffect(texto) { delay(350); valor = texto.trim() }
    return valor
}

// ---------- Ventas ----------

@Composable
fun Cotizaciones() {
    val entorno = LocalEntorno.current
    var filtro by remember { mutableStateOf<String?>("REVISAR") }
    var texto by remember { mutableStateOf("") }
    val q = busquedaDiferida(texto)
    Column {
        CampoBusqueda(texto, "Código o cliente") { texto = it }
        Filtros(listOf("REVISAR" to "Por revisar", "PRESENTADA" to "Presentadas", "ACEPTADA" to "Aceptadas", "CANCELADA" to "Canceladas", null to "Todas"), filtro) { filtro = it }
        Cargar(filtro, q, cargar = {
            Red.api.cotizaciones(busqueda = q.ifBlank { null }, estado = filtro?.takeIf { it != "REVISAR" }, pendienteRevision = if (filtro == "REVISAR") true else null)
        }) { pagina, _ ->
            if (pagina.elementos.isEmpty()) Box(Modifier.padding(16.dp)) { Vacio("Sin cotizaciones", "No hay cotizaciones con este filtro.") }
            else ListaFilas {
                items(pagina.elementos) { c ->
                    FilaLista("${c.codigo} · ${c.cliente}", Formato.bolivia(c.fecha) + if (c.pendienteRevision) " · por revisar" else "",
                        insignia = Estados.nombre(c.estado) to Estados.tono(c.estado)) { entorno.ir(Pantalla.CotizacionDetalle(c.id, c.codigo)) }
                }
            }
        }
    }
}

@Composable
fun Pedidos(clienteId: String? = null) {
    val entorno = LocalEntorno.current
    var filtro by remember { mutableStateOf<String?>(null) }
    var texto by remember { mutableStateOf("") }
    val q = busquedaDiferida(texto)
    Column {
        if (clienteId == null) CampoBusqueda(texto, "Código, cliente o seguimiento") { texto = it }
        Filtros(listOf(null to "Todos", "PREPARADA" to "Preparados", "DESPACHADA" to "En camino", "ENTREGADA" to "Entregados", "OBSERVADA" to "Observados"), filtro) { filtro = it }
        Cargar(filtro, q, clienteId, cargar = { Red.api.pedidos(busqueda = q.ifBlank { null }, clienteId = clienteId, estadoEntrega = filtro) }) { pagina, _ ->
            if (pagina.elementos.isEmpty()) Box(Modifier.padding(16.dp)) { Vacio("Sin pedidos", "No hay pedidos con este filtro.") }
            else ListaFilas { items(pagina.elementos) { FilaPedido(it) { entorno.ir(Pantalla.PedidoDetalle(it.id, it.codigo)) } } }
        }
    }
}

@Composable
fun FilaPedido(p: PedidoFila, alTocar: () -> Unit) {
    val estado = when {
        p.estadoComercial == "CANCELADO" -> "CANCELADO"
        p.estadoEntrega.isNotBlank() -> p.estadoEntrega
        else -> p.estadoPreparacion
    }
    FilaLista("${p.codigo} · ${p.cliente}", "Para el ${Formato.bolivia(p.fechaComprometida)}", insignia = Estados.nombre(estado) to Estados.tono(estado), alTocar = alTocar)
}

@Composable
fun Clientes() {
    val entorno = LocalEntorno.current
    var texto by remember { mutableStateOf("") }
    val q = busquedaDiferida(texto)
    Column {
        CampoBusqueda(texto, "Nombre, teléfono o NIT") { texto = it }
        Cargar(q, cargar = { Red.api.clientes(busqueda = q.ifBlank { null }) }) { pagina, _ ->
            ListaFilas {
                items(pagina.elementos) { c ->
                    FilaLista(c.nombre, listOf(c.tipo, c.telefono).filter { it.isNotBlank() }.joinToString(" · "),
                        insignia = if (!c.activo) "Inactivo" to Tono.NEUTRO else null, icono = Icons.Filled.Person) { entorno.ir(Pantalla.ClienteDetalle(c.id, c.nombre)) }
                }
            }
        }
    }
}

@Composable
fun ClienteDetalle(id: String) {
    val context = LocalContext.current
    Cargar(id, cargar = { Red.api.cliente(id) }) { c, _ ->
        Column {
            Box(Modifier.padding(16.dp)) {
                Tarjeta {
                    Text(c.nombre, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Dato("Tipo", c.tipo)
                    Dato("Teléfono", c.telefono)
                    Dato("Dirección", c.direccion)
                    Dato("Correo", c.correo)
                    Dato("Condición", Estados.nombre(c.condicionHabitual))
                    Dato("Ofertas por WhatsApp", if (c.recibeOfertas) "Acepta recibirlas" else "No")
                    Dato("Notas", c.observaciones)
                    FilaBotones {
                        Enlaces.telefono(c.telefono)?.let { tel -> BotonClaro("Llamar", Modifier.weight(1f)) { context.abrir(tel) } }
                        enlaceWhatsApp(c.telefono)?.let { wa -> BotonClaro("WhatsApp", Modifier.weight(1f)) { context.abrir(wa, "No está instalado WhatsApp.") } }
                    }
                    Enlaces.mapa(c.direccion)?.let { geo -> BotonClaro("Ver en el mapa", Modifier.padding(top = 8.dp)) { context.abrir(geo, "No hay una app de mapas.") } }
                }
            }
            Etiqueta("Sus pedidos", Modifier.padding(horizontal = 16.dp))
            Pedidos(clienteId = id)
        }
    }
}

@Composable
fun PorAvisar() {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val hechos = remember { mutableStateListOf<String>() }
    Cargar(Unit, cargar = { Red.api.porAvisar() }) { lista, _ ->
        val visibles = lista.filter { it.clave + it.referencia !in hechos }
        if (visibles.isEmpty()) Box(Modifier.padding(16.dp)) { Vacio("Nadie por avisar", "Cuando un pedido esté listo, en camino, un cobro venza o vuelva un producto, aparecerá aquí.") }
        else Pagina {
            visibles.groupBy { it.tipo }.forEach { (tipo, grupo) ->
                item { Etiqueta("$tipo (${grupo.size})") }
                items(grupo, key = { it.clave + it.referencia }) { m ->
                    Tarjeta {
                        Text(m.cliente, style = MaterialTheme.typography.titleMedium)
                        Text(listOf(m.detalle, m.telefono).filter { it.isNotBlank() }.joinToString(" · "), color = Colores.gris)
                        Spacer(Modifier.height(8.dp))
                        Text(m.mensaje, Modifier.background(Colores.crema, RoundedCornerShape(10.dp)).padding(10.dp), style = MaterialTheme.typography.bodyMedium, color = Colores.tintaSuave)
                        Spacer(Modifier.height(10.dp))
                        BotonPrincipal("Mandar por WhatsApp", habilitado = m.enlaceWhatsApp != null) {
                            hechos += m.clave + m.referencia
                            context.abrir(m.enlaceWhatsApp, "No está instalado WhatsApp.")
                            alcance.launch { runCatching { Red.exigir(Red.api.registrarEnviado(MensajeEnviadoPeticion(m.clave, m.referencia, m.clienteId))) } }
                        }
                        TextButton(onClick = {
                            hechos += m.clave + m.referencia
                            alcance.launch { runCatching { Red.exigir(Red.api.registrarEnviado(MensajeEnviadoPeticion(m.clave, m.referencia, m.clienteId, omitido = true))) } }
                        }, modifier = Modifier.align(Alignment.End)) { Text("Omitir: ya no hace falta", color = Colores.gris) }
                        if (m.enlaceWhatsApp == null) Text("El cliente no tiene un teléfono válido.", color = Colores.aviso, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun AtencionClientes() {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    var respondiendo by remember { mutableStateOf<Atencion?>(null) }
    Cargar(Unit, cargar = { Red.api.atenciones() }) { lista, recargar ->
        Pagina {
            if (lista.isEmpty()) item { Vacio("Sin solicitudes", "Las consultas, pedidos grandes y reclamos de los clientes aparecen aquí.") }
            items(lista.sortedBy { if (it.estado == "PENDIENTE") 0 else 1 }) { a ->
                Tarjeta(acento = if (a.estado == "PENDIENTE") Colores.arcilla else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(a.cliente, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Insignia(Estados.tema(a.tema), if (a.tema == "RECLAMO") Tono.PELIGRO else Tono.NEUTRO)
                    }
                    Text(Formato.bolivia(a.creadaEn) + if (a.prefiereLlamada) " · prefiere que lo llamen" else "", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    Text(a.mensaje)
                    if (a.respuesta.isNotBlank()) Text("Respuesta: ${a.respuesta}", Modifier.padding(top = 6.dp), color = Colores.verde)
                    if (a.estado == "PENDIENTE") FilaBotones {
                        Enlaces.telefono(a.telefono)?.let { tel -> BotonClaro("Llamar", Modifier.weight(1f)) { context.abrir(tel) } }
                        enlaceWhatsApp(a.telefono)?.let { wa -> BotonClaro("WhatsApp", Modifier.weight(1f)) { context.abrir(wa) } }
                        BotonPrincipal("Responder", Modifier.weight(1.2f)) { respondiendo = a }
                    }
                }
            }
        }
        respondiendo?.let { a ->
            DialogoTexto("Responder a ${a.cliente}", "Qué se hizo o qué se le dijo", minimo = 3, alCancelar = { respondiendo = null }) { texto ->
                alcance.launch {
                    try { Red.exigir(Red.api.atender(a.id, AtenderPeticion(texto))); context.avisar("Solicitud atendida."); respondiendo = null; recargar() }
                    catch (e: Throwable) { context.avisar(Red.traducir(e).message.orEmpty()) }
                }
            }
        }
    }
}

@Composable
fun LoQueEsperan() {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    Cargar(Unit, cargar = { Red.api.loQueEsperan() }) { lista, recargar ->
        Pagina {
            if (lista.isEmpty()) item { Vacio("Nadie espera", "Cuando un cliente pida «avísame cuando vuelva», aparece aquí.") }
            items(lista.sortedBy { if (it.disponibleAhora) 0 else 1 }) { a ->
                Tarjeta(acento = if (a.disponibleAhora) Colores.verde else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(a.producto, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Insignia(if (a.disponibleAhora) "Ya hay" else "Todavía no", if (a.disponibleAhora) Tono.EXITO else Tono.NEUTRO)
                    }
                    Text("${a.cliente} · desde el ${Formato.bolivia(a.creadoEn)}", color = Colores.gris)
                    if (a.disponibleAhora) FilaBotones {
                        enlaceWhatsApp(a.telefono, "Hola ${a.cliente}, ya tenemos ${a.producto}. ¿Te separamos?")?.let { wa ->
                            BotonPrincipal("WhatsApp", Modifier.weight(1.2f)) {
                                context.abrir(wa)
                                alcance.launch { runCatching { Red.exigir(Red.api.avisado(a.id)) }; recargar() }
                            }
                        }
                        BotonClaro("Ya le avisé", Modifier.weight(1f)) { alcance.launch { runCatching { Red.exigir(Red.api.avisado(a.id)) }; recargar() } }
                    }
                }
            }
        }
    }
}

@Composable
fun Entregas() {
    val entorno = LocalEntorno.current
    var filtro by remember { mutableStateOf<String?>("PREPARADA") }
    Column {
        Filtros(listOf("PREPARADA" to "Por despachar", "DESPACHADA" to "En camino", "OBSERVADA" to "Observadas", "ENTREGADA" to "Entregadas", null to "Todas"), filtro) { filtro = it }
        Cargar(filtro, cargar = { Red.api.entregas(estado = filtro) }) { pagina, _ ->
            if (pagina.elementos.isEmpty()) Box(Modifier.padding(16.dp)) { Vacio("Sin entregas", "No hay entregas con este filtro.") }
            else ListaFilas {
                items(pagina.elementos) { e ->
                    val ruta = listOfNotNull(e.rutaCodigo, e.rutaZona).joinToString(" · ")
                    FilaLista("${e.pedidoCodigo} · ${e.cliente}", listOf(Estados.nombre(e.modalidad), Formato.bolivia(e.fechaPrevista), ruta).filter { it.isNotBlank() }.joinToString(" · "),
                        insignia = Estados.nombre(e.estado) to Estados.tono(e.estado)) { entorno.ir(Pantalla.PedidoDetalle(e.pedidoId, e.pedidoCodigo)) }
                }
            }
        }
    }
}

// ---------- Detalles ----------

@Composable
fun PedidoDetalle(id: String, perfil: Perfil?) {
    val entorno = LocalEntorno.current
    val verClientes = perfil?.permisos?.contains("clientes.consultar") == true
    Cargar(id, cargar = {
        val p = Red.api.pedido(id)
        p to p.codigoSeguimiento?.let { c -> runCatching { Red.api.seguimiento(c) }.getOrNull() }
    }) { (p, seg), _ ->
        Pagina {
            item {
                Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.codigo, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        seg?.let { Insignia(it.estado, Tono.AVISO) }
                    }
                    Text(p.cliente, style = MaterialTheme.typography.titleMedium, color = Colores.tintaSuave,
                        modifier = if (verClientes) Modifier.clickable { entorno.ir(Pantalla.ClienteDetalle(p.clienteId, p.cliente)) } else Modifier)
                    Spacer(Modifier.height(8.dp))
                    Dato("Para el", Formato.bolivia(p.fechaComprometida))
                    Dato("Pago", Estados.nombre(p.condicionPago))
                    Dato("Preparación", Estados.nombre(p.estadoPreparacion))
                    Dato("Entrega", p.estadoEntrega.takeIf { it.isNotBlank() }?.let(Estados::nombre))
                    Dato("Cancelado", p.motivoCancelacion)
                    p.cotizacionId?.let { cid -> TextButton(onClick = { entorno.ir(Pantalla.CotizacionDetalle(cid, p.cotizacion.orEmpty())) }) { Text("Ver cotización ${p.cotizacion.orEmpty()}") } }
                }
            }
            seg?.let { s -> item { Etiqueta("Seguimiento"); PasosSeguimiento(s.pasos) } }
            item { Etiqueta("Productos") }
            items(p.detalles) { l ->
                Tarjeta {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(l.producto, style = MaterialTheme.typography.titleMedium)
                            Text("${Montos.cantidad(l.cantidadConfirmada, l.unidad)} × ${Montos.bs(l.precioAcordado)}", color = Colores.gris)
                            if (l.falta > 0) Text("Falta ${Montos.cantidad(l.falta, l.unidad)}", color = Colores.aviso, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(Montos.bs(l.subtotal), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            item {
                Tarjeta {
                    if (p.descuentoFidelidad > 0) Dato("Descuento por fidelidad", "${Montos.cantidad(p.descuentoFidelidad)} %")
                    if (p.descuentoCupon > 0) Dato("Descuento por cupón", "${Montos.cantidad(p.descuentoCupon)} %")
                    if (p.descuentos > 0) {
                        Dato("Total de productos", Montos.bs(p.total))
                        Dato("Descuentos", "− ${Montos.bs(p.descuentos)}")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (p.descuentos > 0) "Total a pagar" else "Total", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text(Montos.bs(p.totalAPagar), style = estiloMonto)
                    }
                }
            }
        }
    }
}

@Composable
fun PasosSeguimiento(pasos: List<PasoSeguimiento>) {
    Tarjeta {
        pasos.forEachIndexed { i, paso ->
            val color = when (paso.estado) { "HECHO" -> Colores.verde; "ACTUAL" -> Colores.arcilla; else -> Colores.linea }
            Row(Modifier.semantics { contentDescription = "${paso.titulo}: ${if (paso.estado == "HECHO") "hecho" else if (paso.estado == "ACTUAL") "en curso" else "pendiente"}" }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(14.dp).background(color, CircleShape))
                    if (i < pasos.lastIndex) Box(Modifier.width(2.dp).height(34.dp).background(if (paso.estado == "HECHO") Colores.verde else Colores.linea))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.padding(bottom = 6.dp)) {
                    Text(paso.titulo, style = MaterialTheme.typography.titleSmall, color = if (paso.estado == "PENDIENTE") Colores.gris else Colores.tinta)
                    Text(listOfNotNull(paso.fecha?.let(Formato::bolivia), paso.detalle.takeIf { paso.estado != "PENDIENTE" }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = Colores.gris)
                }
            }
        }
    }
}

@Composable
fun CotizacionDetalle(id: String, perfil: Perfil?) {
    val entorno = LocalEntorno.current
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val comprador = perfil != null && Perfiles.esComprador(perfil)
    var dialogo by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    var preciosReferencia by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    LaunchedEffect(id) { preciosReferencia = runCatching { Red.api.tienda().associate { it.id to it.precio } }.getOrDefault(emptyMap()) }
    Cargar(id, cargar = { Red.api.cotizacion(id) }) { c, recargar ->
        fun accion(f: suspend () -> Unit, exito: String) {
            ocupado = true
            alcance.launch {
                try { f(); context.avisar(exito); dialogo = null; recargar() } catch (e: Throwable) { context.avisar(Red.traducir(e).message.orEmpty()) } finally { ocupado = false }
            }
        }
        Pagina {
            item {
                Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.codigo + if (c.version > 1) " · versión ${c.version}" else "", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        Insignia(Estados.nombre(c.estado), Estados.tono(c.estado))
                    }
                    if (!comprador) Text(c.cliente, style = MaterialTheme.typography.titleMedium, color = Colores.tintaSuave, modifier = Modifier.clickable { entorno.ir(Pantalla.ClienteDetalle(c.clienteId, c.cliente)) })
                    Spacer(Modifier.height(8.dp))
                    Dato("Fecha", Formato.bolivia(c.fecha))
                    Dato("Vigente hasta", c.vigenteHasta?.let(Formato::bolivia))
                    Dato("Cupón", c.cupon)
                    Dato(if (c.estado == "CANCELADA") "Cancelación" else "Respuesta", c.motivoRespuesta)
                    if (comprador && c.estado == "BORRADOR") Text("La estamos revisando. Te avisamos cuando tenga precio final.", color = Colores.aviso)
                    c.pedidoId?.let { pid -> TextButton(onClick = { entorno.ir(Pantalla.PedidoDetalle(pid)) }) { Text("Ver el pedido") } }
                }
            }
            // Mientras Ventas la revisa, la cotización todavía no tiene precio: se muestra el de la tienda como referencia, igual que en la web.
            val enRevision = c.pendienteRevision || c.estado == "BORRADOR"
            val referencia = if (enRevision) preciosReferencia else emptyMap()
            item { Etiqueta(if (enRevision) "Productos solicitados" else "Productos") }
            items(c.detalles) { l ->
                val precio = if (enRevision) referencia[l.productoId] else l.precioUnitario
                Tarjeta {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(l.producto, style = MaterialTheme.typography.titleMedium)
                            Text(Montos.cantidad(l.cantidad, l.unidad) + (precio?.let { " × ${Montos.bs(it)}" + if (enRevision) " (referencia)" else "" } ?: " · por cotizar"), color = Colores.gris)
                        }
                        Text(precio?.let { Montos.bs(if (enRevision) Math.round(l.cantidad * it * 100) / 100.0 else l.subtotal) } ?: "—", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            item {
                val estimado = if (enRevision && c.detalles.isNotEmpty() && c.detalles.all { referencia.containsKey(it.productoId) })
                    c.detalles.sumOf { Math.round(it.cantidad * referencia.getValue(it.productoId) * 100) / 100.0 } else null
                Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (enRevision) "Total estimado" else "Total", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text(if (enRevision) estimado?.let(Montos::bs) ?: "Por cotizar" else Montos.bs(c.total), style = estiloMonto)
                    }
                    if (enRevision) Text("Es una referencia con los precios de la tienda: el precio final te lo confirma Ventas en la cotización.", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (comprador) item {
                if (c.estado == "PRESENTADA") {
                    BotonPrincipal("Aceptar cotización", ocupado = ocupado) { accion({ Red.exigir(Red.api.aceptar(c.id)) }, "Aceptaste la cotización. Preparamos tu pedido.") }
                    Spacer(Modifier.height(8.dp))
                    BotonClaro("Rechazar", color = Colores.peligro) { dialogo = "rechazar" }
                }
                if (c.estado in setOf("BORRADOR", "PRESENTADA", "ACEPTADA") && c.pedidoId == null) {
                    Spacer(Modifier.height(8.dp))
                    BotonClaro(if (c.estado == "BORRADOR") "Cancelar solicitud" else "Cancelar cotización", color = Colores.peligro) { dialogo = "cancelar" }
                }
            }
        }
        when (dialogo) {
            "rechazar" -> DialogoTexto("Rechazar la cotización", "Cuéntanos por qué (obligatorio)", minimo = 3, alCancelar = { dialogo = null }) { motivo ->
                accion({ Red.exigir(Red.api.rechazar(c.id, MotivoPeticion(motivo))) }, "Rechazaste la cotización.")
            }
            "cancelar" -> DialogoTexto("Cancelar ${c.codigo}", "Motivo (opcional)", minimo = 0, alCancelar = { dialogo = null }) { motivo ->
                accion({ Red.exigir(Red.api.cancelarSolicitud(c.id, MotivoPeticion(motivo.ifBlank { null }))) }, "Solicitud cancelada.")
            }
        }
    }
}

@Composable
fun DialogoTexto(titulo: String, pista: String, minimo: Int, alCancelar: () -> Unit, alConfirmar: (String) -> Unit) {
    var texto by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text(titulo) },
        text = { OutlinedTextField(texto, { texto = it }, label = { Text(pista) }, minLines = 3, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { alConfirmar(texto.trim()) }, enabled = texto.trim().length >= minimo) { Text("Confirmar") } },
        dismissButton = { TextButton(onClick = alCancelar) { Text("Volver") } }
    )
}

// ---------- Dinero ----------

@Composable
fun PorCobrarPantalla() {
    val context = LocalContext.current
    Cargar(Unit, cargar = { Red.api.recordatorios() }) { lista, _ ->
        Pagina {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val vencido = lista.filter { it.estado == "VENCIDO" }
                    Cifra(Montos.bs(lista.sumOf { it.saldo }), "por cobrar en ${lista.size} pedido(s)", Tono.NEUTRO, Modifier.weight(1f))
                    Cifra(Montos.bs(vencido.sumOf { it.saldo }), "vencido en ${vencido.size}", if (vencido.isEmpty()) Tono.EXITO else Tono.PELIGRO, Modifier.weight(1f))
                }
            }
            if (lista.isEmpty()) item { Vacio("Nada por cobrar", "No hay pedidos a crédito con saldo.") }
            items(lista.sortedByDescending { it.diasVencido }) { r ->
                Tarjeta(acento = if (r.estado == "VENCIDO") Colores.peligro else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.cliente, style = MaterialTheme.typography.titleMedium)
                            Text("${r.pedido} · vence el ${Formato.bolivia(r.vencimiento).substringBefore(' ')}" + if (r.diasVencido > 0) " · ${r.diasVencido} día(s) de atraso" else "", color = Colores.gris)
                        }
                        Text(Montos.bs(r.saldo), style = MaterialTheme.typography.titleMedium)
                    }
                    FilaBotones {
                        Enlaces.telefono(r.telefono)?.let { tel -> BotonClaro("Llamar", Modifier.weight(1f)) { context.abrir(tel) } }
                        if (r.enlaceWhatsApp != null) BotonPrincipal("WhatsApp", Modifier.weight(1.4f)) { context.abrir(r.enlaceWhatsApp, "No está instalado WhatsApp.") }
                    }
                }
            }
        }
    }
}

@Composable
fun Notas() {
    val entorno = LocalEntorno.current
    Cargar(Unit, cargar = { Red.api.notas() }) { pagina, _ ->
        ListaFilas {
            items(pagina.elementos) { n ->
                FilaLista("${n.codigo} · ${n.nombreCliente}", Formato.bolivia(n.fecha), insignia = if (n.anulada) "Anulada" to Tono.PELIGRO else null, extra = Montos.bs(n.total)) {
                    entorno.ir(Pantalla.PedidoDetalle(n.pedidoId))
                }
            }
        }
    }
}

private val colorVendido = Color(0xFFB86643)
private val colorCobrado = Color(0xFF2F6F9F)

@Composable
fun NegocioPantalla() {
    val context = LocalContext.current
    val entorno = LocalEntorno.current
    Cargar(Unit, cargar = { Red.api.negocio() }) { n, _ ->
        Pagina {
            item {
                Tarjeta {
                    Text(n.resumen.nombre.replaceFirstChar { it.uppercase() } + if (n.resumen.enCurso) " (hasta hoy)" else "", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Cifra(Montos.bs(n.resumen.vendido), "vendido en ${n.resumen.pedidos} pedido(s)", Tono.EXITO, Modifier.weight(1f))
                        Cifra(Montos.bs(n.resumen.cobrado), "cobrado", Tono.NEUTRO, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Cifra(Montos.bs(n.porCobrar), "por cobrar" + if (n.porCobrarVencido > 0) " · ${Montos.bs(n.porCobrarVencido)} vencido" else "",
                        if (n.porCobrarVencido > 0) Tono.PELIGRO else Tono.NEUTRO, Modifier.fillMaxWidth())
                    BotonClaro("Mandar el resumen por WhatsApp", Modifier.padding(top = 10.dp)) { context.abrir("https://wa.me/?text=" + android.net.Uri.encode(n.resumen.texto), "No está instalado WhatsApp.") }
                }
            }
            item { Etiqueta("Últimos 12 meses"); GraficoMeses(n.meses) }
            if (n.masVendidos.isNotEmpty()) {
                item { Etiqueta("Lo más vendido (últimos ${n.dias} días)") }
                items(n.masVendidos) { m ->
                    Tarjeta(alTocar = { entorno.ir(Pantalla.Producto(m.productoId, m.producto)) }) {
                        Row { Text(m.producto, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Text(Montos.bs(m.importe)) }
                        Text("${Montos.cantidad(m.cantidad, m.unidad)} en ${m.pedidos} pedido(s)", color = Colores.gris)
                    }
                }
            }
            if (n.mejoresClientes.isNotEmpty()) {
                item { Etiqueta("Mejores clientes") }
                items(n.mejoresClientes) { c ->
                    Tarjeta(alTocar = { entorno.ir(Pantalla.ClienteDetalle(c.clienteId, c.cliente)) }) {
                        Row { Text(c.cliente, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Text(Montos.bs(c.importe)) }
                        Text("${c.pedidos} pedido(s) · última compra ${Formato.bolivia(c.ultimaCompra).substringBefore(' ')}", color = Colores.gris)
                    }
                }
            }
            if (n.sinMovimiento.isNotEmpty()) {
                item { Etiqueta("Con stock y sin ventas") }
                items(n.sinMovimiento) { q -> Tarjeta { Text(q.nombre, style = MaterialTheme.typography.titleMedium); Text("${Montos.cantidad(q.cantidad, q.unidad)} en cámara", color = Colores.gris) } }
            }
        }
    }
}

/** Barras de vendido y cobrado por mes. Tocar un mes muestra sus cifras; la tabla debajo repite los valores. */
@Composable
fun GraficoMeses(meses: List<MesNegocio>) {
    var elegido by remember(meses) { mutableStateOf(meses.lastIndex) }
    val maximo = (meses.maxOfOrNull { maxOf(it.vendido, it.cobrado) } ?: 0.0).coerceAtLeast(1.0)
    Tarjeta {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Leyenda(colorVendido, "Vendido"); Leyenda(colorCobrado, "Cobrado")
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(150.dp), verticalAlignment = Alignment.Bottom) {
            meses.forEachIndexed { i, m ->
                Column(Modifier.weight(1f).clickable { elegido = i }.background(if (i == elegido) Colores.crema else Color.Transparent, RoundedCornerShape(6.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.fillMaxWidth().height(130.dp).padding(horizontal = 3.dp)) {
                        val ancho = (size.width - 2.dp.toPx()) / 2
                        fun barra(valor: Double, x: Float, color: Color) {
                            val alto = (valor / maximo * size.height).toFloat()
                            if (alto > 0) drawRoundRect(color, Offset(x, size.height - alto), Size(ancho, alto), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
                        }
                        barra(m.vendido, 0f, colorVendido)
                        barra(m.cobrado, ancho + 2.dp.toPx(), colorCobrado)
                    }
                    Text(m.nombre.take(3), style = MaterialTheme.typography.labelSmall, color = Colores.gris, maxLines = 1)
                }
            }
        }
        meses.getOrNull(elegido)?.let { m ->
            Spacer(Modifier.height(8.dp))
            Text(m.nombre, style = MaterialTheme.typography.titleSmall)
            Dato("Vendido", "${Montos.bs(m.vendido)} en ${m.pedidos} pedido(s)")
            Dato("Cobrado", Montos.bs(m.cobrado))
        }
    }
}

@Composable
private fun Leyenda(color: Color, nombre: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).background(color, RoundedCornerShape(2.dp)))
    Spacer(Modifier.width(6.dp))
    Text(nombre, style = MaterialTheme.typography.bodySmall, color = Colores.tintaSuave)
}

// ---------- Almacén y producción ----------

@Composable
fun StockBajoPantalla() {
    Cargar(Unit, cargar = { Red.api.stockBajo() }) { lista, _ ->
        Pagina {
            if (lista.isEmpty()) item { Vacio("Todo sobre el mínimo", "Ningún producto está por debajo de su stock mínimo.") }
            items(lista) { s ->
                Tarjeta(acento = if (s.agotado) Colores.peligro else Colores.aviso) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.nombre, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Insignia(if (s.agotado) "Agotado" else "Bajo", if (s.agotado) Tono.PELIGRO else Tono.AVISO)
                    }
                    Dato("Disponible", Montos.cantidad(s.disponible, s.unidad))
                    Dato("Mínimo", Montos.cantidad(s.minimo, s.unidad))
                    Dato("Falta", Montos.cantidad(s.falta, s.unidad))
                    if (s.enProduccion > 0) Dato("En producción", Montos.cantidad(s.enProduccion, s.unidad))
                }
            }
        }
    }
}

@Composable
fun Existencias() {
    var texto by remember { mutableStateOf("") }
    Column {
        CampoBusqueda(texto, "Producto, lote o cámara") { texto = it }
        Cargar(Unit, cargar = { Red.api.existencias().elementos }) { lista, _ ->
            val q = texto.trim()
            val filtrada = lista.filter { it.cantidadFisica > 0 && (q.isBlank() || listOf(it.producto, it.lote, it.ubicacion).any { c -> c.contains(q, true) }) }
            Pagina {
                if (filtrada.isEmpty()) item { Vacio("Sin existencias", "No hay lotes con stock para esta búsqueda.") }
                filtrada.groupBy { it.producto }.forEach { (producto, lotes) ->
                    item { Etiqueta("$producto · ${Montos.cantidad(lotes.sumOf { it.cantidadFisica - it.reservada }, lotes.first().unidad)} libre") }
                    items(lotes) { e ->
                        Tarjeta {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Lote ${e.lote}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Insignia(Estados.nombre(e.estado), Estados.tono(e.estado))
                            }
                            Dato("Cámara", e.ubicacion)
                            Dato("Físico", Montos.cantidad(e.cantidadFisica, e.unidad))
                            if (e.reservada > 0) Dato("Reservado", Montos.cantidad(e.reservada, e.unidad))
                            Dato("Vence", e.vencimiento?.let { Formato.bolivia(it).substringBefore(' ') })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PorProducirPantalla() {
    val entorno = LocalEntorno.current
    Cargar(Unit, cargar = { Red.api.porProducir() }) { lista, _ ->
        Pagina {
            if (lista.isEmpty()) item { Vacio("Nada por producir", "El stock alcanza para todos los pedidos confirmados.") }
            items(lista) { p ->
                Tarjeta(acento = Colores.arcilla) {
                    Text(p.producto, style = MaterialTheme.typography.titleMedium)
                    Text("Producir ${Montos.cantidad(p.paraProducir, p.unidad)}", style = estiloMonto, color = Colores.arcilla)
                    Dato("Disponible", Montos.cantidad(p.disponible, p.unidad))
                    if (p.enProduccion > 0) Dato("En producción", Montos.cantidad(p.enProduccion, p.unidad))
                    p.pedidos.forEach { pp ->
                        TextButton(onClick = { entorno.ir(Pantalla.PedidoDetalle(pp.pedidoId, pp.pedido)) }) {
                            Text("${pp.pedido} · ${pp.cliente} · faltan ${Montos.cantidad(pp.falta, p.unidad)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
