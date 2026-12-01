package bo.edu.univalle.sgcp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** H-03 · la recepción nunca viene conforme por defecto y no admite conforme con observación o con otro peso. */
class ReglasRecepcionTest {
    private val productos = "• Costilla: 2 kg\n• Lomo: 500 g"

    @Test
    fun sinElegirResultadoNoSeGuarda() {
        assertNotNull(ReglasRecepcion.error(null, "", "2.500", "kg", productos))
    }

    @Test
    fun conformeNoLlevaObservacion() {
        assertNotNull(ReglasRecepcion.error(true, "Faltan 0,4 kg", "2.500", "kg", productos))
    }

    @Test
    fun conObservacionesLaExige() {
        assertNotNull(ReglasRecepcion.error(false, " ", "2.100", "kg", productos))
        assertNull(ReglasRecepcion.error(false, "Faltan 0,4 kg", "2.100", "kg", productos))
    }

    @Test
    fun pesoDistintoImpideConformidad() {
        assertEquals(0, java.math.BigDecimal("2.5").compareTo(ReglasRecepcion.kilosDespachados(productos)))
        assertNotNull(ReglasRecepcion.error(true, "", "2.400", "kg", productos))
        assertNull(ReglasRecepcion.error(true, "", "2.500", "kg", productos))
        assertNull(ReglasRecepcion.error(true, "", "2500.000", "g", productos))
    }

    @Test
    fun sinPesoDespachadoNoSeCompara() {
        assertNull(ReglasRecepcion.kilosDespachados("• Chicharrón: 3 unidad"))
        assertNull(ReglasRecepcion.error(true, "", "1.000", "kg", "• Chicharrón: 3 unidad"))
    }
}
