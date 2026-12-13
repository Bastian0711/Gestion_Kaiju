package com.example.appkaiju.stock.repository

import io.mockk.just
import io.mockk.Runs
import com.example.appkaiju.stock.data.model.UsuarioRemoto
import android.database.sqlite.SQLiteConstraintException
import com.example.appkaiju.stock.data.PasswordHasher
import com.example.appkaiju.stock.data.UsuarioDao
import com.example.appkaiju.stock.model.Rol
import com.example.appkaiju.stock.model.Usuario
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest

class UsuarioRepositoryTest : StringSpec({

    val hashAdmin = PasswordHasher.hashear("Admin123")
    val admin = Usuario(
        id = 1, nombre = "Administrador Kaiju", correo = "admin@kaiju.cl",
        passwordHash = hashAdmin, rol = Rol.ADMIN
    )

    "autenticar devuelve el usuario con credenciales correctas (ignora mayúsculas del correo)" {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo("admin@kaiju.cl") } returns admin
        val repo = UsuarioRepository(dao)

        runTest {
            repo.autenticar("ADMIN@kaiju.cl", "Admin123") shouldBe admin
        }
    }

    "autenticar devuelve null si la contraseña es incorrecta" {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo("admin@kaiju.cl") } returns admin
        runTest {
            UsuarioRepository(dao).autenticar("admin@kaiju.cl", "otra123").shouldBeNull()
        }
    }

    "autenticar devuelve null si el correo no existe" {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo(any()) } returns null
        runTest {
            UsuarioRepository(dao).autenticar("nadie@kaiju.cl", "Admin123").shouldBeNull()
        }
    }

    "autenticar devuelve null si el usuario está inactivo" {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo("admin@kaiju.cl") } returns admin.copy(activo = false)
        runTest {
            UsuarioRepository(dao).autenticar("admin@kaiju.cl", "Admin123").shouldBeNull()
        }
    }

    "registrarCliente guarda un cliente con correo normalizado y contraseña en hash (RF-02)" {
        val dao = mockk<UsuarioDao>()
        val guardado = slot<Usuario>()
        coEvery { dao.buscarPorCorreo("nuevo@kaiju.cl") } returns null
        coEvery { dao.insertar(capture(guardado)) } returns 9L

        runTest {
            val r = UsuarioRepository(dao).registrarCliente("  Ana  ", " Nuevo@Kaiju.cl ", "Clave123")
            val ok = r.shouldBeInstanceOf<ResultadoRegistro.Ok>()
            ok.usuario.id shouldBe 9L
            ok.usuario.rol shouldBe Rol.CLIENTE
        }
        guardado.captured.nombre shouldBe "Ana"
        guardado.captured.correo shouldBe "nuevo@kaiju.cl"
        PasswordHasher.verificar("Clave123", guardado.captured.passwordHash) shouldBe true
    }

    "registrarCliente rechaza un correo ya registrado" {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo("admin@kaiju.cl") } returns admin
        runTest {
            UsuarioRepository(dao).registrarCliente("Ana", "admin@kaiju.cl", "Clave123") shouldBe
                ResultadoRegistro.Error("Ya existe una cuenta con ese correo")
        }
        coVerify(exactly = 0) { dao.insertar(any()) }
    }

    "registrarCliente informa el error si la base rechaza el correo duplicado" {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo(any()) } returns null
        coEvery { dao.insertar(any()) } throws mockk<SQLiteConstraintException>(relaxed = true)
        runTest {
            UsuarioRepository(dao).registrarCliente("Ana", "ana@kaiju.cl", "Clave123") shouldBe
                ResultadoRegistro.Error("Ya existe una cuenta con ese correo")
        }
    }

    "crearUsuariosIniciales crea un administrador y un cliente si no hay usuarios (RF-25)" {
        val dao = mockk<UsuarioDao>()
        val creados = mutableListOf<Usuario>()
        coEvery { dao.contar() } returns 0
        coEvery { dao.insertar(capture(creados)) } returns 1L

        runTest { UsuarioRepository(dao).crearUsuariosIniciales() }

        creados.map { it.rol } shouldBe listOf(Rol.ADMIN, Rol.CLIENTE)
        creados.map { it.correo } shouldBe listOf("admin@kaiju.cl", "cliente@kaiju.cl")
        PasswordHasher.verificar("Admin123", creados[0].passwordHash) shouldBe true
    }

    "crearUsuariosIniciales no duplica usuarios al reabrir la app" {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.contar() } returns 2
        runTest { UsuarioRepository(dao).crearUsuariosIniciales() }
        coVerify(exactly = 0) { dao.insertar(any()) }
    }

    // ---- Login unificado: primero el microservicio, después Room ----

    val remotoVendedor = UsuarioRemoto(
        id = 7, nombre = "Vale", apellidos = "Soto", correo = "vendedor@maestros.cl", rol = "vendedor", activo = true
    )

    "si el microservicio acepta una cuenta nueva, se guarda una copia en Room" {
        val dao = mockk<UsuarioDao>()
        val remoto = mockk<UsuariosRemotosRepository>()
        val guardado = slot<Usuario>()
        coEvery { remoto.autenticarEnServidor("vendedor@maestros.cl", "Clave123!") } returns
            ResultadoRemoto.Ok(remotoVendedor)
        coEvery { dao.buscarPorCorreo("vendedor@maestros.cl") } returns null
        coEvery { dao.insertar(capture(guardado)) } returns 10L

        runTest {
            val usuario = UsuarioRepository(dao, remoto).autenticar(" Vendedor@Maestros.cl ", "Clave123!")
            usuario?.id shouldBe 10L
            usuario?.nombre shouldBe "Vale Soto"
        }
        guardado.captured.rol shouldBe Rol.VENDEDOR
        guardado.captured.origenRemoto shouldBe true
        PasswordHasher.verificar("Clave123!", guardado.captured.passwordHash) shouldBe true
    }

    "si la cuenta ya existe en Room, se actualiza (rol admin y clave nueva)" {
        val dao = mockk<UsuarioDao>()
        val remoto = mockk<UsuariosRemotosRepository>()
        val actualizado = slot<Usuario>()
        val remotoAdmin = UsuarioRemoto(id = 1, nombre = "Admin", apellidos = "Maestros", correo = "admin@maestros.cl", rol = "admin")
        val copiaVieja = Usuario(
            id = 5, nombre = "Viejo", correo = "admin@maestros.cl",
            passwordHash = PasswordHasher.hashear("Vieja123!"), rol = Rol.CLIENTE, origenRemoto = true
        )
        coEvery { remoto.autenticarEnServidor(any(), any()) } returns ResultadoRemoto.Ok(remotoAdmin)
        coEvery { dao.buscarPorCorreo("admin@maestros.cl") } returns copiaVieja
        coEvery { dao.actualizar(capture(actualizado)) } just Runs

        runTest {
            UsuarioRepository(dao, remoto).autenticar("admin@maestros.cl", "Admin123!")?.rol shouldBe Rol.ADMIN
        }
        actualizado.captured.id shouldBe 5L
        PasswordHasher.verificar("Admin123!", actualizado.captured.passwordHash) shouldBe true
        coVerify(exactly = 0) { dao.insertar(any()) }
    }

    "sin internet, una cuenta del microservicio entra con su copia local" {
        val dao = mockk<UsuarioDao>()
        val remoto = mockk<UsuariosRemotosRepository>()
        val copia = Usuario(
            id = 10, nombre = "Vale Soto", correo = "vendedor@maestros.cl",
            passwordHash = PasswordHasher.hashear("Clave123!"), rol = Rol.CLIENTE, origenRemoto = true
        )
        coEvery { remoto.autenticarEnServidor(any(), any()) } returns
            ResultadoRemoto.Error(UsuariosRemotosRepository.MENSAJE_SIN_CONEXION)
        coEvery { dao.buscarPorCorreo("vendedor@maestros.cl") } returns copia

        runTest {
            UsuarioRepository(dao, remoto).autenticar("vendedor@maestros.cl", "Clave123!") shouldBe copia
        }
    }

    "si el servidor rechaza una cuenta del microservicio (desactivada), la copia local no sirve" {
        val dao = mockk<UsuarioDao>()
        val remoto = mockk<UsuariosRemotosRepository>()
        val copia = Usuario(
            id = 10, nombre = "Vale Soto", correo = "vendedor@maestros.cl",
            passwordHash = PasswordHasher.hashear("Clave123!"), rol = Rol.CLIENTE, origenRemoto = true
        )
        coEvery { remoto.autenticarEnServidor(any(), any()) } returns
            ResultadoRemoto.Error("Credenciales invalidas.")
        coEvery { dao.buscarPorCorreo("vendedor@maestros.cl") } returns copia

        runTest {
            UsuarioRepository(dao, remoto).autenticar("vendedor@maestros.cl", "Clave123!").shouldBeNull()
        }
    }

    "una cuenta solo local (admin@kaiju.cl) sigue entrando aunque el servidor no la conozca" {
        val dao = mockk<UsuarioDao>()
        val remoto = mockk<UsuariosRemotosRepository>()
        coEvery { remoto.autenticarEnServidor(any(), any()) } returns
            ResultadoRemoto.Error("Credenciales invalidas.")
        coEvery { dao.buscarPorCorreo("admin@kaiju.cl") } returns admin

        runTest {
            UsuarioRepository(dao, remoto).autenticar("admin@kaiju.cl", "Admin123") shouldBe admin
        }
    }

    // ---- Mi perfil ----

    val local = Usuario(
        id = 20, nombre = "Ana Pérez", correo = "ana@kaiju.cl",
        passwordHash = PasswordHasher.hashear("Clave123"), rol = Rol.CLIENTE
    )
    val remota = Usuario(
        id = 21, nombre = "Vale Soto", correo = "vendedor@maestros.cl",
        passwordHash = PasswordHasher.hashear("Clave123!"), rol = Rol.VENDEDOR, origenRemoto = true
    )

    "mi perfil: una cuenta local cambia su nombre sin tocar la contraseña" {
        val dao = mockk<UsuarioDao>()
        val guardado = slot<Usuario>()
        coEvery { dao.actualizar(capture(guardado)) } just Runs

        runTest {
            val r = UsuarioRepository(dao).actualizarPerfil(local, "  Ana   María  ", "", "")
            r.shouldBeInstanceOf<ResultadoPerfil.Ok>()
            r.usuario.nombre shouldBe "Ana María"
        }
        guardado.captured.passwordHash shouldBe local.passwordHash
    }

    "mi perfil: con la contraseña actual incorrecta no se guarda nada" {
        val dao = mockk<UsuarioDao>()
        runTest {
            UsuarioRepository(dao).actualizarPerfil(local, "Ana Pérez", "Otra999", "Nueva456") shouldBe
                ResultadoPerfil.Error(UsuarioRepository.MENSAJE_CLAVE_ACTUAL)
        }
        coVerify(exactly = 0) { dao.actualizar(any()) }
    }

    "mi perfil: una cuenta local cambia su contraseña (se guarda el hash nuevo)" {
        val dao = mockk<UsuarioDao>()
        val guardado = slot<Usuario>()
        coEvery { dao.actualizar(capture(guardado)) } just Runs

        runTest {
            UsuarioRepository(dao).actualizarPerfil(local, "Ana Pérez", "Clave123", "Nueva456")
        }
        PasswordHasher.verificar("Nueva456", guardado.captured.passwordHash) shouldBe true
    }

    "mi perfil: una cuenta del microservicio guarda nombre y clave en el servidor y en Room" {
        val dao = mockk<UsuarioDao>()
        val remoto = mockk<UsuariosRemotosRepository>()
        val guardado = slot<Usuario>()
        coEvery { remoto.cambiarMiPassword("Clave123!", "Nueva456!") } returns ResultadoRemoto.Ok(Unit)
        coEvery { remoto.actualizarMiPerfil("Valentina", "Soto Díaz") } returns ResultadoRemoto.Ok(remotoVendedor)
        coEvery { dao.actualizar(capture(guardado)) } just Runs

        runTest {
            UsuarioRepository(dao, remoto).actualizarPerfil(remota, "Valentina Soto Díaz", "Clave123!", "Nueva456!")
                .shouldBeInstanceOf<ResultadoPerfil.Ok>()
        }
        guardado.captured.nombre shouldBe "Valentina Soto Díaz"
        PasswordHasher.verificar("Nueva456!", guardado.captured.passwordHash) shouldBe true
    }

    "mi perfil: si el servidor rechaza el cambio, el celular no se modifica" {
        val dao = mockk<UsuarioDao>()
        val remoto = mockk<UsuariosRemotosRepository>()
        coEvery { remoto.cambiarMiPassword(any(), any()) } returns
            ResultadoRemoto.Error("La contrasena actual no es correcta.")

        runTest {
            UsuarioRepository(dao, remoto).actualizarPerfil(remota, "Vale Soto", "Mala123!", "Nueva456!") shouldBe
                ResultadoPerfil.Error("La contrasena actual no es correcta.")
        }
        coVerify(exactly = 0) { dao.actualizar(any()) }
        coVerify(exactly = 0) { remoto.actualizarMiPerfil(any(), any()) }
    }
})
