@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.appkaiju.stock.viewmodel

import com.example.appkaiju.stock.Datos
import com.example.appkaiju.stock.repository.ResultadoPerfil
import com.example.appkaiju.stock.repository.UsuarioRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

class PerfilViewModelTest : StringSpec({

    beforeTest { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterTest { Dispatchers.resetMain() }

    fun PerfilViewModel.claves(actual: String, nueva: String, confirmacion: String) {
        onClaveActualChange(actual)
        onClaveNuevaChange(nueva)
        onConfirmacionChange(confirmacion)
    }

    "al abrir muestra el nombre del usuario" {
        PerfilViewModel(mockk(), Datos.cliente).estado.value.nombre shouldBe "Cliente de Prueba"
    }

    "un nombre vacío o muy corto no se guarda" {
        val repo = mockk<UsuarioRepository>()
        val vm = PerfilViewModel(repo, Datos.cliente)

        vm.onNombreChange("")
        vm.guardar()
        vm.estado.value.nombreError shouldBe "Ingresa tu nombre"

        vm.onNombreChange("Al")
        vm.guardar()
        vm.estado.value.nombreError shouldBe "Debe tener al menos 3 caracteres"
        coVerify(exactly = 0) { repo.actualizarPerfil(any(), any(), any(), any()) }
    }

    "una cuenta del microservicio necesita nombre y apellido" {
        val vm = PerfilViewModel(mockk(), Datos.vendedor)
        vm.onNombreChange("Vale")
        vm.guardar()
        vm.estado.value.nombreError shouldBe "Escribe tu nombre y apellido"
    }

    "para cambiar la clave se valida cada campo" {
        val vm = PerfilViewModel(mockk(), Datos.cliente)

        vm.claves("", "abc", "abd")
        vm.guardar()
        vm.estado.value.claveActualError shouldBe "Ingresa tu contraseña actual"
        vm.estado.value.claveNuevaError shouldBe "Debe tener al menos 6 caracteres"
        vm.estado.value.confirmacionError shouldBe "Las contraseñas no coinciden"

        vm.claves("Clave123", "Clave123", "Clave123")
        vm.guardar()
        vm.estado.value.claveNuevaError shouldBe "Debe ser distinta de la actual"
    }

    "una cuenta del microservicio usa la regla de clave fuerte del servidor" {
        val vm = PerfilViewModel(mockk(), Datos.vendedor)
        vm.claves("Clave123!", "clave123", "clave123")
        vm.guardar()
        vm.estado.value.claveNuevaError shouldBe "Mínimo 8 caracteres, con mayúscula, minúscula, número y símbolo"
    }

    "al guardar bien muestra el mensaje y limpia las claves" {
        val repo = mockk<UsuarioRepository>()
        val actualizado = Datos.cliente.copy(nombre = "Cliente Nuevo")
        coEvery { repo.actualizarPerfil(Datos.cliente, "Cliente Nuevo", "Clave123", "Nueva456") } returns
            ResultadoPerfil.Ok(actualizado)
        val vm = PerfilViewModel(repo, Datos.cliente)
        vm.onNombreChange("Cliente Nuevo")
        vm.claves("Clave123", "Nueva456", "Nueva456")

        vm.guardar()

        val s = vm.estado.value
        s.mensaje shouldBe "Perfil actualizado"
        s.usuarioActualizado shouldBe actualizado
        s.claveActual shouldBe ""
        s.claveNueva shouldBe ""
        s.guardando shouldBe false
    }

    "si la clave actual es incorrecta, el error aparece bajo ese campo" {
        val repo = mockk<UsuarioRepository>()
        coEvery { repo.actualizarPerfil(any(), any(), any(), any()) } returns
            ResultadoPerfil.Error(UsuarioRepository.MENSAJE_CLAVE_ACTUAL)
        val vm = PerfilViewModel(repo, Datos.cliente)
        vm.claves("Mala123", "Nueva456", "Nueva456")

        vm.guardar()

        vm.estado.value.claveActualError shouldBe UsuarioRepository.MENSAJE_CLAVE_ACTUAL
        vm.estado.value.errorGeneral.shouldBeNull()
    }

    "otros errores (por ejemplo, sin conexión) se muestran abajo" {
        val repo = mockk<UsuarioRepository>()
        coEvery { repo.actualizarPerfil(any(), any(), any(), any()) } returns
            ResultadoPerfil.Error("Sin conexión con el microservicio")
        val vm = PerfilViewModel(repo, Datos.vendedor)

        vm.guardar()

        vm.estado.value.errorGeneral shouldBe "Sin conexión con el microservicio"
    }
})
