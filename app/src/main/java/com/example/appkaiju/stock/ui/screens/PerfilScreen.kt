package com.example.appkaiju.stock.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.appkaiju.stock.model.Usuario
import com.example.appkaiju.stock.ui.components.CampoFormulario
import com.example.appkaiju.stock.viewmodel.PerfilViewModel

@Composable
fun PerfilScreen(
    viewModel: PerfilViewModel,
    usuario: Usuario,
    onBack: () -> Unit,
    onPerfilActualizado: (Usuario) -> Unit
) {
    val s by viewModel.estado.collectAsState()

    // Cuando se guarda, se actualiza la sesión para que el inicio muestre el nombre nuevo
    LaunchedEffect(s.usuarioActualizado) {
        s.usuarioActualizado?.let { onPerfilActualizado(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
            Text("Mi perfil", style = MaterialTheme.typography.headlineSmall)
        }

        // Datos que no se pueden cambiar aquí
        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(usuario.correo, style = MaterialTheme.typography.titleMedium)
                Text("Rol: ${usuario.rol.etiqueta}", style = MaterialTheme.typography.bodyMedium)
                if (usuario.origenRemoto) {
                    Text("Cuenta del microservicio", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        CampoFormulario(
            valor = s.nombre,
            etiqueta = "Nombre",
            error = s.nombreError,
            icono = Icons.Default.Person,
            onCambio = viewModel::onNombreChange
        )

        Spacer(Modifier.height(12.dp))
        Text("Cambiar contraseña (opcional)", style = MaterialTheme.typography.titleMedium)
        if (viewModel.puedeCambiarClave) {
            CampoClavePerfil(s.claveActual, "Contraseña actual", s.claveActualError, viewModel::onClaveActualChange)
            CampoClavePerfil(s.claveNueva, "Contraseña nueva", s.claveNuevaError, viewModel::onClaveNuevaChange)
            CampoClavePerfil(s.confirmacion, "Repite la contraseña nueva", s.confirmacionError, viewModel::onConfirmacionChange)
        } else {
            Text(
                "Tu cuenta es del microservicio. Para cambiar la contraseña usa " +
                        "\"¿Olvidaste tu contraseña?\" en la pantalla de inicio de sesión.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // Mensajes con animación: éxito en el color principal y error en rojo
        AnimatedVisibility(visible = s.mensaje != null) {
            Text(
                s.mensaje.orEmpty(),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
        AnimatedVisibility(visible = s.errorGeneral != null) {
            Text(
                s.errorGeneral.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = viewModel::guardar,
            enabled = !s.guardando,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (s.guardando) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text("Guardar cambios")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CampoClavePerfil(valor: String, etiqueta: String, error: String?, onCambio: (String) -> Unit) {
    OutlinedTextField(
        value = valor,
        onValueChange = onCambio,
        label = { Text(etiqueta) },
        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
        isError = error != null,
        supportingText = { error?.let { Text(it) } },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth()
    )
}