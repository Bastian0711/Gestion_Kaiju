package com.example.appkaiju.stock.repository

import com.example.appkaiju.stock.data.model.CambioPasswordRequest
import com.example.appkaiju.stock.data.model.ErrorRemoto
import com.example.appkaiju.stock.data.model.LoginRemotoRequest
import com.example.appkaiju.stock.data.model.RestablecerPasswordRequest
import com.example.appkaiju.stock.data.model.UsuarioActualizarRequest
import com.example.appkaiju.stock.data.model.UsuarioCrearRequest
import com.example.appkaiju.stock.data.model.UsuarioRemoto
import com.example.appkaiju.stock.data.remote.UsuariosApi
import com.google.gson.Gson
import com.google.gson.JsonParseException
import retrofit2.HttpException
import java.io.IOException

sealed class ResultadoRemoto<out T> {
    data class Ok<T>(val datos: T) : ResultadoRemoto<T>()
    data class Error(val mensaje: String) : ResultadoRemoto<Nothing>()
}


class UsuariosRemotosRepository(private val api: UsuariosApi) {

    private var token: String? = null

    // Sesión propia de quien entró por el login principal (cualquier rol), para editar su perfil
    private var tokenPropio: String? = null
    private var cuentaPropia: UsuarioRemoto? = null

// True si hay un administrador con sesion iniciada en el microservicio
    val conectado: Boolean get() = token != null

    suspend fun iniciarSesion(correo: String, clave: String): ResultadoRemoto<UsuarioRemoto> {
        val r = llamar { api.login(LoginRemotoRequest(correo.trim().lowercase(), clave)) }
        if (r is ResultadoRemoto.Error) return r
        val respuesta = (r as ResultadoRemoto.Ok).datos
        val usuario = respuesta.usuario
        val accessToken = respuesta.accessToken
        if (usuario == null || accessToken.isNullOrBlank()) {
            return ResultadoRemoto.Error(MENSAJE_RESPUESTA_INVALIDA)
        }
        if (usuario.rol != ROL_ADMIN) {
            return ResultadoRemoto.Error(MENSAJE_SOLO_ADMIN)
        }
        token = "Bearer $accessToken"
        return ResultadoRemoto.Ok(usuario)
    }

    /**
     * Login del inicio de la app: acepta cualquier rol (admin, vendedor, contratista, cliente).
     * Si es admin, guarda el token para que la pantalla "Usuarios (microservicio)" ya quede conectada.
     */
    suspend fun autenticarEnServidor(correo: String, clave: String): ResultadoRemoto<UsuarioRemoto> {
        val r = llamar { api.login(LoginRemotoRequest(correo.trim().lowercase(), clave)) }
        if (r is ResultadoRemoto.Error) return r
        val respuesta = (r as ResultadoRemoto.Ok).datos
        val usuario = respuesta.usuario
        val accessToken = respuesta.accessToken
        if (usuario == null || accessToken.isNullOrBlank()) {
            return ResultadoRemoto.Error(MENSAJE_RESPUESTA_INVALIDA)
        }
        token = if (usuario.rol == ROL_ADMIN) "Bearer $accessToken" else null
        tokenPropio = "Bearer $accessToken"
        cuentaPropia = usuario
        return ResultadoRemoto.Ok(usuario)
    }

    /**
     * "Mi perfil": PUT /api/v1/usuarios/{id} sobre la propia cuenta (el backend lo permite a cualquier rol).
     * Se envía la misma dirección y rol = null, activo = null: un usuario no puede cambiar su rol.
     */
    suspend fun actualizarMiPerfil(nombre: String, apellidos: String): ResultadoRemoto<UsuarioRemoto> {
        val t = tokenPropio
        val cuenta = cuentaPropia
        val id = cuenta?.id
        if (t == null || id == null) return ResultadoRemoto.Error(MENSAJE_SIN_SESION)
        val r = llamar {
            api.actualizar(t, id, UsuarioActualizarRequest(nombre, apellidos, cuenta.direccion, null, null))
        }
        if (r is ResultadoRemoto.Ok) cuentaPropia = r.datos
        return r
    }

    /** "Mi perfil": cambiar la contraseña de la propia cuenta. El servidor revisa la actual. */
    suspend fun cambiarMiPassword(actual: String, nueva: String): ResultadoRemoto<Unit> {
        val t = tokenPropio ?: return ResultadoRemoto.Error(MENSAJE_SIN_SESION)
        return llamar { api.cambiarMiPassword(t, CambioPasswordRequest(actual, nueva)) }
    }

    /** Recuperación: el admin asigna una contraseña nueva a quien la olvidó. */
    suspend fun restablecerPassword(id: Int, nueva: String): ResultadoRemoto<Unit> =
        conToken { api.restablecerPassword(it, id, RestablecerPasswordRequest(nueva)) }
    fun cerrarSesion() {
        token = null
        tokenPropio = null
        cuentaPropia = null
    }

    suspend fun listar(): ResultadoRemoto<List<UsuarioRemoto>> = conToken { api.listar(it) }

    suspend fun crear(datos: UsuarioCrearRequest): ResultadoRemoto<UsuarioRemoto> =
        conToken { api.crear(it, datos) }

    suspend fun actualizar(id: Int, datos: UsuarioActualizarRequest): ResultadoRemoto<UsuarioRemoto> =
        conToken { api.actualizar(it, id, datos) }

    suspend fun desactivar(id: Int): ResultadoRemoto<Unit> = conToken { api.desactivar(it, id) }

    private suspend fun <T> conToken(bloque: suspend (String) -> T): ResultadoRemoto<T> {
        val actual = token ?: return ResultadoRemoto.Error(MENSAJE_SIN_SESION)
        return llamar { bloque(actual) }
    }

    private suspend fun <T> llamar(bloque: suspend () -> T): ResultadoRemoto<T> =
        try {
            ResultadoRemoto.Ok(bloque())
        } catch (e: HttpException) {
            // 401: el token vencio o es invalido,  hay que volver a iniciar sesion
            if (e.code() == 401) token = null
            ResultadoRemoto.Error(mensajeDe(e))
        } catch (e: IOException) {
            ResultadoRemoto.Error(MENSAJE_SIN_CONEXION)
        } catch (e: JsonParseException) {
            ResultadoRemoto.Error(MENSAJE_RESPUESTA_INVALIDA)
        }

    private fun mensajeDe(e: HttpException): String {
        val cuerpo = try {
            e.response()?.errorBody()?.string()
        } catch (io: IOException) {
            null
        }
        val error = cuerpo?.let {
            try {
                Gson().fromJson(it, ErrorRemoto::class.java)
            } catch (ex: RuntimeException) {
                null
            }
        }
        val mensaje = error?.mensaje ?: "El servidor respondió con error ${e.code()}"
        val detalles = error?.detalles.orEmpty()
        return if (detalles.isEmpty()) mensaje else mensaje + "\n" + detalles.joinToString("\n")
    }

    companion object {
        const val ROL_ADMIN = "admin"
        const val MENSAJE_SIN_CONEXION = "No se pudo conectar con el microservicio de usuarios"
        const val MENSAJE_RESPUESTA_INVALIDA = "El microservicio respondió con datos inválidos"
        const val MENSAJE_SOLO_ADMIN = "Solo un administrador puede gestionar usuarios"
        const val MENSAJE_SIN_SESION = "Primero inicia sesión en el microservicio"
    }
}