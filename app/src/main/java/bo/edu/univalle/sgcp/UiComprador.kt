package bo.edu.univalle.sgcp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

private fun puedePedir(estado: EstadoApp) = estado.invitado || estado.perfil?.let(Perfiles::esComprador) == true

private fun agregar(estado: EstadoApp, p: ProductoTienda, cantidad: Double) {
    val nueva = Seleccion.agregar(estado.seleccion.toList(), p, cantidad)
    estado.seleccion.clear(); estado.seleccion.addAll(nueva); estado.guardarSeleccion()
}

@Composable
fun FotoProducto(p: ProductoTienda, modifier: Modifier = Modifier, indice: Int = 0) {
    val id = p.fotos.getOrNull(indice)
    Box(modifier.background(Colores.cremaHonda), contentAlignment = Alignment.Center) {
        if (id != null) AsyncImage(Red.foto(id), contentDescription = "Foto de ${p.nombre}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text(p.nombre.take(1), style = MaterialTheme.typography.headlineMedium, color = Colores.gris)
    }
}

@Composable
fun Precio(p: ProductoTienda) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(Montos.bs(Seleccion.precioConOferta(p)), style = MaterialTheme.typography.titleMedium, color = if (p.oferta != null) Colores.arcilla else Colores.tinta)
        Text(" /${p.unidadVenta}", style = MaterialTheme.typography.bodySmall, color = Colores.gris)
    }
    if (p.oferta != null) Text(Montos.bs(p.precio), style = MaterialTheme.typography.bodySmall, color = Colores.gris, textDecoration = TextDecoration.LineThrough)
}

@Composable
fun Tienda(estado: EstadoApp) {
    val entorno = LocalEntorno.current
    val context = LocalContext.current
    var texto by remember { mutableStateOf("") }
    var filtro by remember { mutableStateOf<String?>(null) }
    val pedir = puedePedir(estado)
    Cargar(Unit, cargar = { Red.api.tienda() }) { lista, _ ->
        val familias = lista.map { it.familia }.filter { it.isNotBlank() }.distinct()
        val q = texto.trim()
        val visibles = lista.filter { p ->
            (q.isBlank() || p.nombre.contains(q, true) || p.descripcion.contains(q, true)) && when (filtro) {
                null -> true
                "OFERTA" -> p.oferta != null
                "HAY" -> p.disponible
                else -> p.familia == filtro
            }
        }
        LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    OutlinedTextField(texto, { texto = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("¿Qué buscas?") })
                    Filtros(listOf(null to "Todo", "OFERTA" to "En oferta", "HAY" to "Hay hoy") + familias.map { it to it }, filtro) { filtro = it }
                    if (estado.invitado) Text("Estás mirando sin cuenta. Arma tu selección y entra para pedir la cotización.", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (visibles.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Vacio("Sin productos", "Prueba con otra búsqueda o filtro.") }
            items(visibles, key = { it.id }) { p ->
                Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Colores.papel).clickable { entorno.ir(Pantalla.Producto(p.id, p.nombre)) }) {
                    Box {
                        FotoProducto(p, Modifier.fillMaxWidth().aspectRatio(1.2f))
                        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            p.oferta?.let { Insignia("−${Montos.cantidad(it.porcentaje)} %", Tono.OBSERVADA) }
                            if (!p.disponible) Insignia("Sin stock hoy", Tono.NEUTRO)
                        }
                    }
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.nombre, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Precio(p)
                        }
                        if (pedir && p.disponible) FilledIconButton(onClick = { agregar(estado, p, Seleccion.paso(p)); context.avisar("${p.nombre} agregado a tu selección.") }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Filled.Add, "Agregar ${p.nombre}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProductoDetalle(id: String, estado: EstadoApp) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val pedir = puedePedir(estado)
    Cargar(id, cargar = { Red.api.productoTienda(id) }) { p, _ ->
        var cantidad by remember(p.id) { mutableDoubleStateOf(Seleccion.paso(p)) }
        Pagina {
            item {
                val paginas = rememberPagerState { p.fotos.size.coerceAtLeast(1) }
                Box(Modifier.clip(RoundedCornerShape(16.dp))) {
                    HorizontalPager(paginas, Modifier.fillMaxWidth().aspectRatio(1.3f)) { i -> FotoProducto(p, Modifier.fillMaxSize(), i) }
                    if (p.fotos.size > 1) Row(Modifier.align(Alignment.BottomCenter).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(p.fotos.size) { i -> Box(Modifier.size(8.dp).background(if (i == paginas.currentPage) Color.White else Color.White.copy(alpha = 0.5f), CircleShape)) }
                    }
                }
            }
            item {
                Tarjeta {
                    Text(p.nombre, style = MaterialTheme.typography.headlineSmall)
                    Text(listOf(p.clasificacion, p.presentacion).filter { it.isNotBlank() }.joinToString(" · "), color = Colores.gris)
                    Spacer(Modifier.height(8.dp))
                    Precio(p)
                    p.oferta?.let { o -> Text("${o.nombre}: −${Montos.cantidad(o.porcentaje)} % hasta el ${Formato.bolivia(o.hasta).substringBefore(' ')}", color = Colores.arcilla, modifier = Modifier.padding(top = 4.dp)) }
                    Spacer(Modifier.height(8.dp))
                    Insignia(if (p.disponible) "Hay hoy" else "Sin stock hoy", if (p.disponible) Tono.EXITO else Tono.NEUTRO)
                    if (p.descripcion.isNotBlank()) Text(p.descripcion, Modifier.padding(top = 10.dp))
                }
            }
            if (pedir) item {
                Tarjeta {
                    Text("Cantidad", style = MaterialTheme.typography.titleMedium)
                    Stepper(cantidad, p.unidadVenta, Seleccion.paso(p)) { cantidad = it }
                    Text("Precio estimado: ${Montos.bs(Seleccion.precioConOferta(p) * cantidad)}. El precio final llega en la cotización.", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    BotonPrincipal("Agregar a mi selección", habilitado = cantidad > 0) { agregar(estado, p, cantidad); context.avisar("Agregado a tu selección.") }
                    if (!p.disponible && !estado.invitado) {
                        Spacer(Modifier.height(8.dp))
                        BotonClaro("Avísame cuando vuelva") {
                            alcance.launch {
                                try { Red.exigir(Red.api.avisame(AvisoPeticion(p.id))); context.avisar("Te avisaremos por WhatsApp cuando vuelva.") }
                                catch (e: Throwable) { context.avisar(Red.traducir(e).message.orEmpty()) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Stepper(valor: Double, unidad: String, paso: Double, alCambiar: (Double) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { alCambiar((valor - paso).coerceAtLeast(0.0)) }) { Text("−", style = MaterialTheme.typography.headlineSmall) }
        Text(Montos.cantidad(valor, unidad), Modifier.width(90.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        TextButton(onClick = { alCambiar(valor + paso) }) { Text("+", style = MaterialTheme.typography.headlineSmall) }
    }
}

@Composable
fun MiSeleccion(estado: EstadoApp) {
    val context = LocalContext.current
    val entorno = LocalEntorno.current
    val alcance = rememberCoroutineScope()
    var codigo by remember { mutableStateOf("") }
    var cupon by remember { mutableStateOf<Cupon?>(null) }
    var errorCupon by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val items = estado.seleccion.toList()
    fun cambiar(id: String, c: Double) {
        val nueva = Seleccion.cambiar(estado.seleccion.toList(), id, c)
        estado.seleccion.clear(); estado.seleccion.addAll(nueva); estado.guardarSeleccion()
    }
    Pagina {
        if (items.isEmpty()) {
            item { Vacio("Tu selección está vacía", "Agrega productos desde la tienda y pide tu cotización en un solo paso.") }
            item { BotonPrincipal("Ir a la tienda") { estado.elegirPestana(Pestana.TIENDA) } }
            return@Pagina
        }
        items(items, key = { it.producto.id }) { i ->
            Tarjeta {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FotoProducto(i.producto, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(i.producto.nombre, style = MaterialTheme.typography.titleMedium)
                        Text("${Montos.bs(Seleccion.precioConOferta(i.producto))} /${i.producto.unidadVenta}", color = Colores.gris)
                    }
                    IconButton(onClick = { cambiar(i.producto.id, 0.0) }) { Icon(Icons.Filled.Delete, "Quitar ${i.producto.nombre}", tint = Colores.gris) }
                }
                Stepper(i.cantidad, i.producto.unidadVenta, Seleccion.paso(i.producto)) { cambiar(i.producto.id, it) }
            }
        }
        item {
            Tarjeta {
                Text("¿Tienes un cupón?", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(codigo, { codigo = it.uppercase(); cupon = null; errorCupon = null }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Código") })
                    TextButton(onClick = {
                        alcance.launch {
                            try { cupon = Red.api.cupon(codigo.trim()); errorCupon = null } catch (e: Throwable) { cupon = null; errorCupon = Red.traducir(e).message }
                        }
                    }, enabled = codigo.isNotBlank()) { Text("Aplicar") }
                }
                cupon?.let { Text("${it.nombre}: −${Montos.cantidad(it.porcentaje)} % en todo el pedido.", color = Colores.verde) }
                errorCupon?.let { Text(it, color = Colores.peligro) }
                Text("Se aplica un solo descuento por pedido: el mayor.", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Tarjeta {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Estimado", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(Montos.bs(Seleccion.conCupon(items, cupon)), style = estiloMonto)
                }
                Text("Te confirmamos el precio final y la entrega en la cotización.", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                if (estado.invitado) BotonPrincipal("Entrar para pedir la cotización") { estado.invitado = false }
                else BotonPrincipal("Pedir cotización", ocupado = ocupado) {
                    ocupado = true
                    alcance.launch {
                        try {
                            val creada = Red.api.solicitar(SolicitudPeticion(items.map { LineaSolicitud(it.producto.id, it.cantidad) }, cupon?.codigo ?: codigo.trim().ifBlank { null }))
                            estado.seleccion.clear(); estado.guardarSeleccion()
                            context.avisar("Listo. Te avisamos cuando tu cotización tenga precio.")
                            estado.elegirPestana(Pestana.MIS_PEDIDOS)
                            entorno.ir(Pantalla.CotizacionDetalle(creada.id))
                        } catch (e: Throwable) { context.avisar(Red.traducir(e).message.orEmpty()) } finally { ocupado = false }
                    }
                }
            }
        }
    }
}

@Composable
fun MisPedidos() {
    val entorno = LocalEntorno.current
    var vista by remember { mutableStateOf<String?>("PEDIDOS") }
    Column {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonClaro("Mis avisos", Modifier.weight(1f)) { entorno.ir(Pantalla.MisAvisos) }
            BotonClaro("Atención", Modifier.weight(1f)) { entorno.ir(Pantalla.MiAtencion) }
        }
        Filtros(listOf("PEDIDOS" to "Pedidos", "SOLICITUDES" to "Solicitudes y cotizaciones"), vista) { vista = it ?: "PEDIDOS" }
        if (vista == "PEDIDOS") Cargar("p", cargar = { Red.api.pedidos() }) { pagina, _ ->
            if (pagina.elementos.isEmpty()) Box(Modifier.padding(16.dp)) { Vacio("Todavía no tienes pedidos", "Cuando aceptes una cotización, tu pedido aparece aquí con su seguimiento.") }
            else ListaFilas { items(pagina.elementos) { FilaPedido(it) { entorno.ir(Pantalla.PedidoDetalle(it.id, it.codigo)) } } }
        } else Cargar("c", cargar = { Red.api.cotizaciones() }) { pagina, _ ->
            if (pagina.elementos.isEmpty()) Box(Modifier.padding(16.dp)) { Vacio("Sin solicitudes", "Arma tu selección en la tienda y pide tu cotización.") }
            else ListaFilas {
                items(pagina.elementos) { c ->
                    FilaLista(c.codigo, Formato.bolivia(c.fecha) + (c.vigenteHasta?.let { " · vence ${Formato.bolivia(it)}" } ?: ""),
                        insignia = Estados.nombre(c.estado) to Estados.tono(c.estado)) { entorno.ir(Pantalla.CotizacionDetalle(c.id, c.codigo)) }
                }
            }
        }
    }
}

@Composable
fun SeguimientoPantalla(codigo: String) {
    Cargar(codigo, cargar = { Red.api.seguimiento(codigo) }) { s, _ ->
        Pagina {
            item {
                Tarjeta {
                    Text(s.pedido, style = MaterialTheme.typography.titleLarge)
                    Text(s.estado, color = Colores.arcilla, style = MaterialTheme.typography.titleMedium)
                    Dato("Para el", Formato.bolivia(s.fechaComprometida))
                    Dato("Entrega", Estados.nombre(s.modalidad))
                }
            }
            item { PasosSeguimiento(s.pasos) }
            items(s.lineas) { l -> FilaLista(l.producto, Montos.cantidad(l.cantidad, l.unidad)) }
        }
    }
}

@Composable
fun MisAvisos() {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    Cargar(Unit, cargar = { Red.api.misAvisos() }) { lista, recargar ->
        val activos = lista.filter { !it.cancelado }
        Pagina {
            if (activos.isEmpty()) item { Vacio("Sin avisos", "En un producto sin stock, toca «Avísame cuando vuelva».") }
            items(activos) { a ->
                Tarjeta(acento = if (a.disponibleAhora) Colores.verde else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, null, tint = Colores.verde)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.producto, style = MaterialTheme.typography.titleMedium)
                            Text(if (a.disponibleAhora) "¡Ya volvió! Pídelo en la tienda." else "Te avisaremos por WhatsApp.", color = Colores.gris)
                        }
                        TextButton(onClick = {
                            alcance.launch { try { Red.exigir(Red.api.quitarAviso(a.id)); recargar() } catch (e: Throwable) { context.avisar(Red.traducir(e).message.orEmpty()) } }
                        }) { Text("Quitar") }
                    }
                }
            }
        }
    }
}

@Composable
fun MiAtencion() {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    var tema by remember { mutableStateOf<String?>("CONSULTA") }
    var mensaje by remember { mutableStateOf("") }
    var llamada by remember { mutableStateOf(false) }
    var ocupado by remember { mutableStateOf(false) }
    Cargar(Unit, cargar = { Red.api.misAtenciones() }) { lista, recargar ->
        Pagina {
            item {
                Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Email, null, tint = Colores.verde)
                        Spacer(Modifier.width(8.dp))
                        Text("¿En qué te ayudamos?", style = MaterialTheme.typography.titleMedium)
                    }
                    Filtros(listOf("CONSULTA" to "Consulta", "PEDIDO_GRANDE" to "Pedido grande", "RECLAMO" to "Reclamo"), tema) { tema = it ?: "CONSULTA" }
                    OutlinedTextField(mensaje, { mensaje = it }, Modifier.fillMaxWidth(), minLines = 3, label = { Text("Tu mensaje") })
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(llamada, { llamada = it }); Text("Prefiero que me llamen") }
                    BotonPrincipal("Enviar", habilitado = mensaje.trim().length >= 5, ocupado = ocupado) {
                        ocupado = true
                        alcance.launch {
                            try {
                                Red.api.pedirAtencion(SolicitudAtencionPeticion(tema ?: "CONSULTA", mensaje.trim(), llamada))
                                mensaje = ""; llamada = false; context.avisar("Recibimos tu mensaje. Te respondemos pronto."); recargar()
                            } catch (e: Throwable) { context.avisar(Red.traducir(e).message.orEmpty()) } finally { ocupado = false }
                        }
                    }
                }
            }
            if (lista.isNotEmpty()) item { Etiqueta("Tus mensajes") }
            items(lista) { a ->
                Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Estados.tema(a.tema), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Insignia(Estados.nombre(a.estado), Estados.tono(a.estado))
                    }
                    Text(Formato.bolivia(a.creadaEn), color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                    Text(a.mensaje, Modifier.padding(top = 4.dp))
                    if (a.respuesta.isNotBlank()) Text("Respuesta: ${a.respuesta}", Modifier.padding(top = 6.dp), color = Colores.verde)
                }
            }
        }
    }
}

