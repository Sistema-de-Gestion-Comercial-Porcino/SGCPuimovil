package bo.edu.univalle.sgcp

/**
 * Sprint 6 · Qué ve cada perfil en la app. Se decide por los permisos que manda la API (igual que el menú de la web),
 * nunca por el nombre del rol, salvo COMPRADOR, que es una cuenta de cliente y no del personal.
 */
enum class Seccion(val titulo: String, val grupo: String, val descripcion: String) {
    POR_AVISAR("Por avisar", "Clientes", "Mensajes de WhatsApp que faltan mandar"),
    ATENCION("Atención a clientes", "Clientes", "Consultas, pedidos grandes y reclamos"),
    LO_QUE_ESPERAN("Lo que esperan", "Clientes", "Clientes que pidieron «avísame»"),
    CLIENTES("Clientes", "Clientes", "Fichas, teléfono y pedidos"),
    COTIZACIONES("Cotizaciones", "Ventas", "Solicitudes y cotizaciones"),
    PEDIDOS("Pedidos", "Ventas", "Estado de cada pedido"),
    ENTREGAS("Entregas", "Ventas", "Por preparar, en camino y entregadas"),
    COBROS("Por cobrar", "Dinero", "Cuentas por cobrar y recordatorios"),
    NOTAS("Notas de venta", "Dinero", "Notas emitidas"),
    NEGOCIO("Cómo va tu negocio", "Dinero", "Vendido, cobrado y lo más vendido"),
    STOCK_BAJO("Stock bajo", "Almacén", "Productos bajo su mínimo"),
    EXISTENCIAS("Existencias", "Almacén", "Lotes, cámaras y vencimientos"),
    POR_PRODUCIR("Por producir", "Producción", "Lo que falta para cumplir pedidos"),
    REPARTO("Mi reparto", "Reparto", "Entregas asignadas, sin señal"),
    CATALOGO("Mi catálogo", "Catálogo", "Productos, precios y fotos, también sin señal"),
    TIENDA("Tienda", "Catálogo", "Lo que ve el cliente, con precios y fotos");

    companion object {
        val GRUPOS = listOf("Clientes", "Ventas", "Dinero", "Almacén", "Producción", "Reparto", "Catálogo")
    }
}

/** Pestañas de la barra inferior. */
enum class Pestana(val titulo: String) {
    INICIO("Inicio"), BUSCAR("Buscar"), SECCIONES("Secciones"), REPARTO("Reparto"),
    TIENDA("Tienda"), SELECCION("Mi selección"), MIS_PEDIDOS("Mis pedidos"), CUENTA("Cuenta")
}

object Perfiles {
    fun esComprador(p: Perfil) = "COMPRADOR" in p.roles

    /** Repartidor que solo reparte: la app abre directo en su reparto. */
    fun soloReparto(p: Perfil) = puedeRepartir(p) && !esComprador(p) && secciones(p).all { it == Seccion.REPARTO || it == Seccion.TIENDA || it == Seccion.ENTREGAS }

    fun secciones(p: Perfil): List<Seccion> {
        if (esComprador(p)) return emptyList()
        val permisos = p.permisos.toSet()
        fun tiene(vararg x: String) = x.any { it in permisos }
        return Seccion.entries.filter { s ->
            when (s) {
                Seccion.POR_AVISAR, Seccion.ATENCION, Seccion.LO_QUE_ESPERAN, Seccion.CLIENTES -> tiene("clientes.consultar")
                Seccion.COTIZACIONES -> tiene("cotizaciones.consultar")
                Seccion.PEDIDOS, Seccion.NOTAS -> tiene("pedidos.consultar")
                Seccion.ENTREGAS -> tiene("entregas.atender") && tiene("pedidos.consultar")
                Seccion.COBROS, Seccion.NEGOCIO -> tiene("saldos.consultar")
                Seccion.STOCK_BAJO, Seccion.EXISTENCIAS -> tiene("inventario.consultar")
                Seccion.POR_PRODUCIR -> tiene("produccion.consultar")
                Seccion.REPARTO -> tiene("entregas.repartir")
                Seccion.CATALOGO -> tiene("catalogo.administrar")
                Seccion.TIENDA -> true
            }
        }
    }

    fun pestanas(p: Perfil): List<Pestana> = when {
        esComprador(p) -> listOf(Pestana.TIENDA, Pestana.SELECCION, Pestana.MIS_PEDIDOS, Pestana.CUENTA)
        soloReparto(p) -> listOf(Pestana.REPARTO, Pestana.BUSCAR, Pestana.CUENTA)
        puedeRepartir(p) -> listOf(Pestana.INICIO, Pestana.REPARTO, Pestana.SECCIONES, Pestana.CUENTA)
        else -> listOf(Pestana.INICIO, Pestana.BUSCAR, Pestana.SECCIONES, Pestana.CUENTA)
    }

    /** Accesos del inicio: lo que más usa cada perfil, primero. Como mucho seis, para que entren sin desplazarse. */
    fun accesosInicio(p: Perfil): List<Seccion> {
        val disponibles = secciones(p)
        val orden = listOf(
            Seccion.POR_AVISAR, Seccion.PEDIDOS, Seccion.COTIZACIONES, Seccion.COBROS, Seccion.STOCK_BAJO, Seccion.POR_PRODUCIR,
            Seccion.ATENCION, Seccion.CATALOGO, Seccion.ENTREGAS, Seccion.EXISTENCIAS, Seccion.CLIENTES, Seccion.NEGOCIO, Seccion.REPARTO
        )
        return orden.filter { it in disponibles }.take(6)
    }
}

/** Nombres de estado para la pantalla, iguales a los de la web. */
object Estados {
    fun nombre(estado: String): String = when (estado.uppercase()) {
        "BORRADOR" -> "Borrador"
        "PRESENTADA" -> "Presentada"
        "ACEPTADA" -> "Aceptada"
        "RECHAZADA" -> "Rechazada"
        "VENCIDA" -> "Vencida"
        "CANCELADA" -> "Cancelada por el cliente"
        "CONFIRMADO" -> "Confirmado"
        "CANCELADO" -> "Cancelado"
        "PENDIENTE" -> "Pendiente"
        "EN_PREPARACION" -> "En preparación"
        "PREPARADO" -> "Preparado"
        "PROGRAMADA" -> "Programada"
        "DESPACHADA" -> "En camino"
        "ENTREGADA" -> "Entregada"
        "OBSERVADA" -> "Observada"
        "NO_ENTREGADA" -> "No entregada"
        "SIN_ENTREGA" -> "Sin entrega"
        "ATENDIDA" -> "Atendida"
        "VENCIDO" -> "Vencido"
        "VIGENTE" -> "Vigente"
        "APTO" -> "Apto"
        "BLOQUEADO" -> "Bloqueado"
        "CONTADO" -> "Contado"
        "CREDITO" -> "Crédito"
        "DOMICILIO" -> "A domicilio"
        "RETIRO_LOCAL" -> "Retira en el local"
        else -> estado.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    fun tono(estado: String): Tono = when (estado.uppercase()) {
        "ACEPTADA", "CONFIRMADO", "PREPARADO", "ENTREGADA", "ATENDIDA", "APTO", "VIGENTE" -> Tono.EXITO
        "PRESENTADA", "PENDIENTE", "EN_PREPARACION", "PROGRAMADA", "DESPACHADA", "BORRADOR" -> Tono.AVISO
        "OBSERVADA" -> Tono.OBSERVADA
        "RECHAZADA", "CANCELADO", "NO_ENTREGADA", "VENCIDO", "BLOQUEADO" -> Tono.PELIGRO
        else -> Tono.NEUTRO
    }

    fun tema(tema: String) = when (tema) {
        "CONSULTA" -> "Consulta"
        "PEDIDO_GRANDE" -> "Pedido grande"
        "RECLAMO" -> "Reclamo"
        else -> nombre(tema)
    }
}

/** Montos y cantidades como en la web: «Bs 1.443,25» y «2,5 kg». */
object Montos {
    private val simbolos = java.text.DecimalFormatSymbols(java.util.Locale.ROOT).apply { groupingSeparator = '.'; decimalSeparator = ',' }
    fun bs(valor: Double): String = "Bs " + java.text.DecimalFormat("#,##0.00", simbolos).format(valor)
    fun cantidad(valor: Double, unidad: String = ""): String =
        (java.text.DecimalFormat("#,##0.###", simbolos).format(valor) + " " + (if (unidad == "unidad" && valor != 1.0) "unidades" else unidad)).trim()
}

/** Selección del comprador: producto y cantidad. Reglas puras para probarlas sin Android. */
data class ItemSeleccion(val producto: ProductoTienda, val cantidad: Double)

object Seleccion {
    fun precioConOferta(p: ProductoTienda): Double = p.oferta?.let { p.precio * (1 - it.porcentaje / 100.0) } ?: p.precio

    /** Paso del botón + y −: medio kilo para lo que se vende por peso, una unidad para lo demás. */
    fun paso(p: ProductoTienda): Double = if (p.unidadVenta.equals("kg", true)) 0.5 else 1.0

    fun estimado(items: List<ItemSeleccion>): Double = items.sumOf { precioConOferta(it.producto) * it.cantidad }

    /** Solo un descuento por pedido, el mayor (regla de la API): el cupón se muestra si supera las ofertas de la lista. */
    fun conCupon(items: List<ItemSeleccion>, cupon: Cupon?): Double {
        val sinOfertas = items.sumOf { it.producto.precio * it.cantidad }
        val conOfertas = estimado(items)
        val conCupon = cupon?.let { sinOfertas * (1 - it.porcentaje / 100.0) } ?: conOfertas
        return minOf(conOfertas, conCupon)
    }

    fun agregar(items: List<ItemSeleccion>, p: ProductoTienda, cantidad: Double): List<ItemSeleccion> {
        val existente = items.firstOrNull { it.producto.id == p.id }
        return if (existente == null) items + ItemSeleccion(p, cantidad)
        else items.map { if (it.producto.id == p.id) it.copy(cantidad = it.cantidad + cantidad) else it }
    }

    fun cambiar(items: List<ItemSeleccion>, id: String, cantidad: Double): List<ItemSeleccion> =
        if (cantidad <= 0) items.filterNot { it.producto.id == id } else items.map { if (it.producto.id == id) it.copy(cantidad = cantidad) else it }
}
