package bo.edu.univalle.sgcp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sprint 6 · Qué ve cada perfil en la app, la selección del comprador y los formatos de pantalla. */
class PerfilesTest {
    private fun perfil(vararg permisos: String, rol: String = "PERSONAL") = Perfil("u", "Prueba", listOf(rol), permisos.toList())

    // Permisos reales de las cuentas de demostración (API v6.1.17).
    private val ventas = perfil("cargos.administrar", "catalogo.consultar", "clientes.administrar", "clientes.consultar", "costos.consultar",
        "cotizaciones.administrar", "cotizaciones.consultar", "cotizaciones.responder", "entregas.atender", "entregas.revisar", "pagos.administrar",
        "pedidos.administrar", "pedidos.consultar", "precios.consultar", "reportes.consultar", "saldos.consultar")
    private val almacen = perfil("catalogo.consultar", "frio.administrar", "inventario.administrar", "inventario.consultar", "operacion.consultar", "produccion.consultar", "reportes.consultar")
    private val reparto = perfil("entregas.atender", "entregas.repartir", "frio.administrar", "reportes.consultar")
    private val comprador = perfil("catalogo.consultar", "cotizaciones.consultar", "cotizaciones.solicitar", "pedidos.consultar", rol = "COMPRADOR")

    @Test fun ventas_ve_clientes_cotizaciones_cobros_y_no_almacen() {
        val s = Perfiles.secciones(ventas)
        assertTrue(s.containsAll(listOf(Seccion.POR_AVISAR, Seccion.COTIZACIONES, Seccion.PEDIDOS, Seccion.COBROS, Seccion.NEGOCIO, Seccion.ENTREGAS)))
        assertFalse(Seccion.EXISTENCIAS in s)
        assertFalse(Seccion.REPARTO in s)
        assertEquals(listOf(Pestana.INICIO, Pestana.BUSCAR, Pestana.SECCIONES, Pestana.CUENTA), Perfiles.pestanas(ventas))
    }

    @Test fun almacen_ve_stock_existencias_y_por_producir_sin_dinero() {
        val s = Perfiles.secciones(almacen)
        assertTrue(s.containsAll(listOf(Seccion.STOCK_BAJO, Seccion.EXISTENCIAS, Seccion.POR_PRODUCIR)))
        assertFalse(Seccion.COBROS in s || Seccion.NEGOCIO in s || Seccion.POR_AVISAR in s)
    }

    @Test fun repartidor_abre_en_su_reparto() {
        assertTrue(Perfiles.soloReparto(reparto))
        assertEquals(Pestana.REPARTO, Perfiles.pestanas(reparto).first())
    }

    @Test fun comprador_usa_la_tienda_y_no_ve_secciones_del_personal() {
        assertTrue(Perfiles.secciones(comprador).isEmpty())
        assertEquals(listOf(Pestana.TIENDA, Pestana.SELECCION, Pestana.MIS_PEDIDOS, Pestana.CUENTA), Perfiles.pestanas(comprador))
    }

    @Test fun el_inicio_ofrece_como_mucho_seis_accesos_en_orden_de_uso() {
        val a = Perfiles.accesosInicio(ventas)
        assertEquals(6, a.size)
        assertEquals(Seccion.POR_AVISAR, a.first())
    }

    private val costilla = ProductoTienda(id = "c", nombre = "Costilla", unidadVenta = "kg", precio = 45.0, disponible = true, oferta = Oferta(15.0))
    private val chorizo = ProductoTienda(id = "h", nombre = "Chorizo", unidadVenta = "unidad", precio = 6.0, disponible = true)

    @Test fun la_seleccion_suma_cantidades_y_quita_en_cero() {
        var l = Seleccion.agregar(emptyList(), costilla, 0.5)
        l = Seleccion.agregar(l, costilla, 1.0)
        l = Seleccion.agregar(l, chorizo, 2.0)
        assertEquals(1.5, l.first { it.producto.id == "c" }.cantidad, 0.0001)
        assertEquals(1, Seleccion.cambiar(l, "h", 0.0).size)
        assertEquals(0.5, Seleccion.paso(costilla), 0.0)
        assertEquals(1.0, Seleccion.paso(chorizo), 0.0)
    }

    @Test fun un_solo_descuento_el_mayor() {
        val l = listOf(ItemSeleccion(costilla, 2.0), ItemSeleccion(chorizo, 10.0))
        // Ofertas: 2 × 38,25 + 60 = 136,50. Cupón 10 % sobre precio base: (90 + 60) × 0,9 = 135.
        assertEquals(136.5, Seleccion.estimado(l), 0.001)
        assertEquals(135.0, Seleccion.conCupon(l, Cupon("X", "", 10.0)), 0.001)
        assertEquals(136.5, Seleccion.conCupon(l, Cupon("Y", "", 5.0)), 0.001)
    }

    @Test fun montos_como_en_la_web() {
        assertEquals("Bs 1.443,25", Montos.bs(1443.25))
        assertEquals("2,5 kg", Montos.cantidad(2.5, "kg"))
        assertEquals("6 unidades", Montos.cantidad(6.0, "unidad"))
        assertEquals("1 unidad", Montos.cantidad(1.0, "unidad"))
        assertEquals("Cancelada por el cliente", Estados.nombre("CANCELADA"))
        assertEquals("En camino", Estados.nombre("DESPACHADA"))
    }

    @Test fun whatsapp_agrega_el_codigo_de_bolivia() {
        assertEquals("https://wa.me/59170011111", enlaceWhatsApp("700 11111"))
        assertNull(enlaceWhatsApp("123"))
    }

    @Test fun el_dispositivo_se_identifica_como_la_app() {
        assertEquals("App SGCP · Android 14", Red.dispositivo("14"))
    }

    @Test fun la_recepcion_pide_resultado_foto_y_no_acepta_fecha_futura() {
        val base = BorradorRecepcion("e", receptor = "Ana", fecha = "01/12/2026 10:00", peso = "2", conforme = true, fotos = listOf("f.jpg"))
        assertNull(validarRecepcion(base, ""))
        assertEquals("Escribe quién recibe.", validarRecepcion(base.copy(receptor = " "), ""))
        assertEquals("Toma al menos una foto de evidencia.", validarRecepcion(base.copy(fotos = emptyList()), ""))
        assertEquals("La fecha real no puede ser futura.", validarRecepcion(base.copy(fecha = "01/12/2099 10:00"), ""))
        assertTrue(validarRecepcion(base.copy(conforme = null), "")!!.startsWith("Elige el resultado"))
    }
}
