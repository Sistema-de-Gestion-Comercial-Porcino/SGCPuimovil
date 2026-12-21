package bo.edu.univalle.sgcp

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Sprint 6 · Mi cuenta en la app: datos, ofertas (comprador), sesiones abiertas, contraseña y cerrar sesión. */
@Composable
fun Cuenta(estado: EstadoApp) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    var cambiandoClave by remember { mutableStateOf(false) }
    var saliendo by remember { mutableStateOf(false) }
    Cargar(Unit, cargar = { Red.api.cuenta() }) { c, recargar ->
        fun hacer(f: suspend () -> Unit, exito: String?) {
            alcance.launch {
                try { f(); exito?.let { context.avisar(it) }; recargar() } catch (e: Throwable) { context.avisar(Red.traducir(e).message.orEmpty()) }
            }
        }
        Pagina {
            item {
                Tarjeta {
                    Text(c.nombre, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Dato("Usuario", c.login)
                    Dato("Correo", c.correo)
                    Dato("Último acceso", c.ultimoAcceso?.let(Formato::bolivia))
                    estado.perfil?.let { p -> Dato("Perfil", p.roles.joinToString(", ") { Estados.nombre(it) }) }
                }
            }
            if (c.comprador) item {
                Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Ofertas por WhatsApp", style = MaterialTheme.typography.titleMedium)
                            Text(if (c.recibeOfertas) "Te mandamos las ofertas y cupones del mes." else "No te mandamos ofertas.", color = Colores.gris)
                        }
                        Switch(c.recibeOfertas, { v -> hacer({ Red.exigir(Red.api.preferencias(PreferenciasPeticion(v))) }, if (v) "Listo, te avisaremos de las ofertas." else "Ya no te mandaremos ofertas.") })
                    }
                }
            }
            item { Etiqueta("Sesiones abiertas (${c.sesiones.size})") }
            items(c.sesiones, key = { it.id }) { s ->
                Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.dispositivo, style = MaterialTheme.typography.titleMedium)
                            Text("Desde el ${Formato.bolivia(s.inicio)} · vence ${Formato.bolivia(s.expira)}", color = Colores.gris, style = MaterialTheme.typography.bodySmall)
                        }
                        if (s.actual) Insignia("Este teléfono", Tono.EXITO)
                        else TextButton(onClick = { hacer({ Red.exigir(Red.api.cerrarSesion(s.id)) }, "Sesión cerrada.") }) { Text("Cerrar") }
                    }
                }
            }
            if (c.sesiones.count { !it.actual } > 0) item {
                BotonClaro("Cerrar las demás sesiones") { hacer({ Red.api.cerrarSesiones(false) }, "Cerramos las demás sesiones.") }
            }
            item { Etiqueta("Seguridad") }
            item { BotonClaro("Cambiar mi contraseña") { cambiandoClave = true } }
            item { Spacer(Modifier.height(8.dp)); BotonClaro("Cerrar sesión en este teléfono", color = Colores.peligro) { saliendo = true } }
            if (c.comprador) item {
                Text("Para eliminar tu cuenta entra a «Mi cuenta» en la web: ahí te explicamos qué se borra y qué se conserva.",
                    Modifier.padding(top = 8.dp), color = Colores.gris, style = MaterialTheme.typography.bodySmall)
            }
            item { Text("SGCP ${BuildConfig.VERSION_NAME}", Modifier.padding(top = 12.dp), color = Colores.gris, style = MaterialTheme.typography.bodySmall) }
        }
        if (cambiandoClave) CambiarClave({ cambiandoClave = false }) { actual, nueva ->
            alcance.launch {
                try { Red.exigir(Red.api.cambiarClave(CambiarClavePeticion(actual, nueva))); context.avisar("Contraseña cambiada. Cerramos tus otras sesiones."); cambiandoClave = false; recargar() }
                catch (e: Throwable) { context.avisar(Red.traducir(e).message.orEmpty()) }
            }
        }
    }
    if (saliendo) {
        val sinEnviar = remember { mutableStateOf<Int?>(null) }
        androidx.compose.runtime.LaunchedEffect(Unit) { sinEnviar.value = runCatching { BaseLocal.obtener(context).reparto().sinEnviar() }.getOrDefault(0) }
        AlertDialog(
            onDismissRequest = { saliendo = false },
            title = { Text("Cerrar sesión") },
            text = {
                Text(if ((sinEnviar.value ?: 0) > 0) "Tienes ${sinEnviar.value} captura(s) sin enviar. Se conservan en el teléfono y se envían cuando vuelvas a entrar con esta cuenta."
                else "Se cerrará el acceso en este teléfono.")
            },
            confirmButton = {
                TextButton(onClick = {
                    alcance.launch {
                        runCatching { Red.api.salir() }
                        saliendo = false
                        estado.salir()
                    }
                }) { Text("Cerrar sesión") }
            },
            dismissButton = { TextButton(onClick = { saliendo = false }) { Text("Volver") } }
        )
    }
}

@Composable
private fun CambiarClave(alCancelar: () -> Unit, alConfirmar: (String, String) -> Unit) {
    var actual by remember { mutableStateOf("") }
    var nueva by remember { mutableStateOf("") }
    var repetir by remember { mutableStateOf("") }
    val error = when {
        nueva.isNotEmpty() && nueva.length < 10 -> "La nueva contraseña debe tener al menos 10 caracteres."
        repetir.isNotEmpty() && repetir != nueva -> "Las contraseñas no coinciden."
        else -> null
    }
    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text("Cambiar contraseña") },
        text = {
            Column {
                OutlinedTextField(actual, { actual = it }, label = { Text("Contraseña actual") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(nueva, { nueva = it }, label = { Text("Nueva contraseña") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(repetir, { repetir = it }, label = { Text("Repite la nueva") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = Colores.peligro, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = { alConfirmar(actual, nueva) }, enabled = actual.isNotBlank() && nueva.length >= 10 && nueva == repetir) { Text("Cambiar") } },
        dismissButton = { TextButton(onClick = alCancelar) { Text("Volver") } }
    )
}
