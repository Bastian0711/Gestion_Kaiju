package com.example.appkaiju.stock.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.appkaiju.stock.model.Usuario
import com.example.appkaiju.stock.repository.ResultadoPerfil
import com.example.appkaiju.stock.repository.UsuarioRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PerfilUiState(
    val nombre: String = "",
    val claveActual: String = "",
    val claveNueva: String = "",
    val confirmacion: String = "",
    val nombreError: String? = null,
    val claveActualError: String? = null,
    val claveNuevaError: String? = null,
    val confirmacionError: String? = null,
    val errorGeneral: String? = null,
    val mensaje: String? = null,
    val guardando: Boolean = false,
    val usuarioActualizado: Usuario? = null
)

/**
 * "Mi perfil": editar el nombre y, en cuentas locales, cambiar la contraseña.
 * La contraseña es opcional: si los 3 campos quedan vacíos, solo se guarda el nombre.
 */
class PerfilViewModel(
    private val repositorio: UsuarioRepository,
    usuario: Usuario
) : ViewModel() {

    private var actual = usuario

    private val _estado = MutableStateFlow(PerfilUiState(nombre = usuario.nombre))
    val estado: StateFlow<PerfilUiState> = _estado.asStateFlow()


    fun onNombreChange(valor: String) {
        _estado.update { it.copy(nombre = valor.take(40), nombreError = null, errorGeneral = null, mensaje = null) }
    }

    fun onClaveActualChange(valor: String) {
        _estado.update { it.copy(claveActual = valor, claveActualError = null, errorGeneral = null, mensaje = null) }
    }

    fun onClaveNuevaChange(valor: String) {
        _estado.update { it.copy(claveNueva = valor, claveNuevaError = null, errorGeneral = null, mensaje = null) }
    }

    fun onConfirmacionChange(valor: String) {
        _estado.update { it.copy(confirmacion = valor, confirmacionError = null, errorGeneral = null, mensaje = null) }
    }

    private fun validar(): Boolean {
        val s = _estado.value
        val errorNombre = when {
            s.nombre.isBlank() -> "Ingresa tu nombre"
            s.nombre.trim().length < 3 -> "Debe tener al menos 3 caracteres"
            actual.origenRemoto && !s.nombre.trim().contains(" ") -> "Escribe tu nombre y apellido"
            else -> null
        }
        // Si escribió algo en cualquiera de los 3 campos, quiere cambiar la contraseña
        val cambiaClave = listOf(s.claveActual, s.claveNueva, s.confirmacion).any { it.isNotEmpty() }
        val errorActual = if (cambiaClave && s.claveActual.isBlank()) "Ingresa tu contraseña actual" else null
        val errorNueva = when {
            !cambiaClave -> null
            // Las cuentas del microservicio usan la regla del servidor (más estricta)
            actual.origenRemoto && !UsuariosRemotosViewModel.REGEX_CLAVE.matches(s.claveNueva) ->
                "Mínimo 8 caracteres, con mayúscula, minúscula, número y símbolo"
            s.claveNueva.length < 6 -> "Debe tener al menos 6 caracteres"
            !s.claveNueva.any { it.isLetter() } || !s.claveNueva.any { it.isDigit() } -> "Usa letras y números"
            s.claveNueva == s.claveActual -> "Debe ser distinta de la actual"
            else -> null
        }
        val errorConfirmacion =
            if (cambiaClave && s.confirmacion != s.claveNueva) "Las contraseñas no coinciden" else null

        _estado.update {
            it.copy(
                nombreError = errorNombre,
                claveActualError = errorActual,
                claveNuevaError = errorNueva,
                confirmacionError = errorConfirmacion
            )
        }
        return listOf(errorNombre, errorActual, errorNueva, errorConfirmacion).all { it == null }
    }

    fun guardar() {
        if (_estado.value.guardando) return
        if (!validar()) return
        val s = _estado.value
        viewModelScope.launch {
            _estado.update { it.copy(guardando = true, errorGeneral = null, mensaje = null) }
            when (val r = repositorio.actualizarPerfil(actual, s.nombre, s.claveActual, s.claveNueva)) {
                is ResultadoPerfil.Ok -> {
                    actual = r.usuario
                    _estado.update {
                        it.copy(
                            guardando = false,
                            nombre = r.usuario.nombre,
                            claveActual = "",
                            claveNueva = "",
                            confirmacion = "",
                            mensaje = "Perfil actualizado",
                            usuarioActualizado = r.usuario
                        )
                    }
                }
                is ResultadoPerfil.Error -> _estado.update {
                    if (r.mensaje == UsuarioRepository.MENSAJE_CLAVE_ACTUAL) {
                        it.copy(guardando = false, claveActualError = r.mensaje)
                    } else {
                        it.copy(guardando = false, errorGeneral = r.mensaje)
                    }
                }
            }
        }
    }
}