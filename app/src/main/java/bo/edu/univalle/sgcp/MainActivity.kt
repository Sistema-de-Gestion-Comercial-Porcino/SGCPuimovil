package bo.edu.univalle.sgcp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/**
 * Sprint 6 · Una sola app para todos los perfiles, en Jetpack Compose. Lo que ve cada cuenta lo deciden sus permisos
 * (Perfiles). El reparto sin señal del Sprint 3 sigue igual, ahora como una pestaña más.
 */
class MainActivity : ComponentActivity() {
    private lateinit var estado: EstadoApp

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        estado = EstadoApp(applicationContext)
        Red.token = estado.sesion?.token
        estado.sesion?.let { s -> if (Conexion.vencido(s.expira) || s.usuarioId == null || s.permisos == null) estado.vencida = true }
        setContent { TemaSgcp { AppSgcp(estado) { finish() } } }
    }
}
