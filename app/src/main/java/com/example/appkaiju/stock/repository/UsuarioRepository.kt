package com.example.appkaiju.stock.repository

import android.database.sqlite.SQLiteConstraintException
import com.example.appkaiju.stock.data.PasswordHasher
import com.example.appkaiju.stock.data.UsuarioDao
import com.example.appkaiju.stock.data.model.UsuarioRemoto
import com.example.appkaiju.stock.model.Rol
import com.example.appkaiju.stock.model.Usuario
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed class ResultadoPerfil {
    data class Ok(val usuario: Usuario) : ResultadoPerfil()
    data class Error(val mensaje: String) : ResultadoPerfil()
}
sealed class ResultadoRegistro {
    data class Ok(val usuario: Usuario) : ResultadoRegistro()
    data class Error(val mensaje: String) : ResultadoRegistro()
}

class UsuarioRepository(
    private val dao: UsuarioDao,
    // Microservicio de usuarios. Es null en las pruebas que solo revisan Room.
    private val remoto: UsuariosRemotosRepository? = null
) {

    /**
     * 1) Pregunta primero al microservicio. Si acepta, guarda o actualiza una copia en Room.
     * 2) Si no acepta o no hay internet, revisa las cuentas locales (Room).
     */
    suspend fun autenticar(correo: String, clave: String): Usuario? {
        val correoNormalizado = correo.trim().lowercase()

        val respuesta = remoto?.autenticarEnServidor(correoNormalizado, clave)
        if (respuesta is ResultadoRemoto.Ok) {
            return guardarCopiaLocal(respuesta.datos, correoNormalizado, clave)
        }
        val servidorRechazo = respuesta is ResultadoRemoto.Error &&
                respuesta.mensaje != UsuariosRemotosRepository.MENSAJE_SIN_CONEXION

        val usuario = dao.buscarPorCorreo(correoNormalizado) ?: return null
        if (!usuario.activo) return null
        // Una cuenta del microservicio que el servidor rechazó (clave cambiada o desactivada)
        // no puede entrar con la copia local. Sin internet, la copia sí sirve.
        if (usuario.origenRemoto && servidorRechazo) return null
        val valida = withContext(Dispatchers.Default) {
            PasswordHasher.verificar(clave, usuario.passwordHash)
        }
        return if (valida) usuario else null
    }
    /**
     * "Mi perfil": cambia el nombre y, solo en cuentas locales, la contraseña.
     * Si la cuenta viene del microservicio, el nombre también se guarda allá (PUT).
     */
    suspend fun actualizarPerfil(
        usuario: Usuario,
        nombre: String,
        claveActual: String,
        claveNueva: String
    ): ResultadoPerfil {
        val nombreLimpio = nombre.trim().replace(Regex("\\s+"), " ")
        var hash = usuario.passwordHash

        if (claveNueva.isNotEmpty()) {
            if (usuario.origenRemoto) {
                // Cuenta del microservicio: la clave se cambia en el servidor, que revisa la actual
                val r = remoto?.cambiarMiPassword(claveActual, claveNueva)
                    ?: ResultadoRemoto.Error(UsuariosRemotosRepository.MENSAJE_SIN_SESION)
                if (r is ResultadoRemoto.Error) return ResultadoPerfil.Error(r.mensaje)
            } else {
                val actualValida = withContext(Dispatchers.Default) {
                    PasswordHasher.verificar(claveActual, usuario.passwordHash)
                }
                if (!actualValida) return ResultadoPerfil.Error(MENSAJE_CLAVE_ACTUAL)
            }
            hash = withContext(Dispatchers.Default) { PasswordHasher.hashear(claveNueva) }
        }

        if (usuario.origenRemoto) {
            // El microservicio separa nombre y apellidos: la primera palabra es el nombre
            val nombrePila = nombreLimpio.substringBefore(" ")
            val apellidos = nombreLimpio.substringAfter(" ", "")
            val r = remoto?.actualizarMiPerfil(nombrePila, apellidos)
                ?: ResultadoRemoto.Error(UsuariosRemotosRepository.MENSAJE_SIN_SESION)
            if (r is ResultadoRemoto.Error) return ResultadoPerfil.Error(r.mensaje)
        }

        val actualizado = usuario.copy(nombre = nombreLimpio, passwordHash = hash)
        dao.actualizar(actualizado)
        return ResultadoPerfil.Ok(actualizado)
    }
    /** Crea o actualiza en Room la cuenta que aceptó el microservicio. */
    private suspend fun guardarCopiaLocal(cuenta: UsuarioRemoto, correo: String, clave: String): Usuario {
        val hash = withContext(Dispatchers.Default) { PasswordHasher.hashear(clave) }
        val rol = Rol.desdeRemoto(cuenta.rol)
        val nombre = listOfNotNull(cuenta.nombre, cuenta.apellidos).joinToString(" ").ifBlank { correo }

        val existente = dao.buscarPorCorreo(correo)
        return if (existente == null) {
            val nuevo = Usuario(
                nombre = nombre,
                correo = correo,
                passwordHash = hash,
                rol = rol,
                origenRemoto = true
            )
            nuevo.copy(id = dao.insertar(nuevo))
        } else {
            val actualizado = existente.copy(
                nombre = nombre,
                passwordHash = hash,
                rol = rol,
                activo = true,
                origenRemoto = true
            )
            dao.actualizar(actualizado)
            actualizado
        }
    }

    suspend fun registrarCliente(nombre: String, correo: String, clave: String): ResultadoRegistro {
        val correoNormalizado = correo.trim().lowercase()
        if (dao.buscarPorCorreo(correoNormalizado) != null) {
            return ResultadoRegistro.Error("Ya existe una cuenta con ese correo")
        }
        val hash = withContext(Dispatchers.Default) { PasswordHasher.hashear(clave) }
        val nuevo = Usuario(
            nombre = nombre.trim(),
            correo = correoNormalizado,
            passwordHash = hash,
            rol = Rol.CLIENTE
        )
        return try {
            val id = dao.insertar(nuevo)
            ResultadoRegistro.Ok(nuevo.copy(id = id))
        } catch (e: SQLiteConstraintException) {
            ResultadoRegistro.Error("Ya existe una cuenta con ese correo")
        }
    }

    // Datos ficticios de prueba
    suspend fun crearUsuariosIniciales() {
        if (dao.contar() > 0) return
        val hashAdmin = withContext(Dispatchers.Default) { PasswordHasher.hashear("Admin123") }
        val hashCliente = withContext(Dispatchers.Default) { PasswordHasher.hashear("Cliente123") }
        dao.insertar(
            Usuario(
                nombre = "Administrador Kaiju",
                correo = "admin@kaiju.cl",
                passwordHash = hashAdmin,
                rol = Rol.ADMIN
            )
        )
        dao.insertar(
            Usuario(
                nombre = "Cliente de Prueba",
                correo = "cliente@kaiju.cl",
                passwordHash = hashCliente,
                rol = Rol.CLIENTE
            )
        )
    }
    companion object {
        const val MENSAJE_CLAVE_ACTUAL = "La contraseña actual no es correcta"
    }
}