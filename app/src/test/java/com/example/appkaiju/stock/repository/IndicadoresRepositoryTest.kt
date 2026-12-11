package com.example.appkaiju.stock.repository

import io.mockk.coVerify
import com.example.appkaiju.stock.data.remote.TasasRespaldoApi
import com.example.appkaiju.stock.data.model.TasasRespaldoResponse
import com.example.appkaiju.stock.data.model.Indicador
import com.example.appkaiju.stock.data.model.IndicadoresResponse
import com.example.appkaiju.stock.data.remote.IndicadoresApi
import com.google.gson.JsonSyntaxException
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class IndicadoresRepositoryTest : StringSpec({

    val dolar = Indicador("dolar", "Dólar observado", "Pesos", "2026-11-18T03:00:00.000Z", 950.5)
    val uf = Indicador("uf", "Unidad de fomento (UF)", "Pesos", "2026-11-18T03:00:00.000Z", 39800.0)

    "getIndicadores entrega los indicadores simulados de la API" {
        // 1. Simulamos la API con MockK
        val api = mockk<IndicadoresApi>()
        coEvery { api.obtenerIndicadores() } returns IndicadoresResponse(dolar = dolar, uf = uf)
        // 2. Creamos el repositorio con la API simulada
        val repo = IndicadoresRepository(api)
        // 3. Ejecutamos y comprobamos
        runTest {
            repo.obtenerIndicadores() shouldBe ResultadoIndicadores.Ok(listOf(dolar, uf))
        }
    }

    "se descartan indicadores sin valor" {
        val api = mockk<IndicadoresApi>()
        coEvery { api.obtenerIndicadores() } returns IndicadoresResponse(
            dolar = dolar, euro = Indicador(codigo = "euro", valor = null), utm = Indicador(codigo = "utm", valor = 0.0)
        )
        runTest {
            IndicadoresRepository(api).obtenerIndicadores() shouldBe ResultadoIndicadores.Ok(listOf(dolar))
        }
    }

    "una respuesta sin indicadores válidos es un error" {
        val api = mockk<IndicadoresApi>()
        coEvery { api.obtenerIndicadores() } returns IndicadoresResponse()
        runTest {
            IndicadoresRepository(api).obtenerIndicadores() shouldBe
                ResultadoIndicadores.Error(IndicadoresRepository.MENSAJE_SIN_DATOS)
        }
    }

    "sin internet se informa un mensaje en vez de fallar" {
        val api = mockk<IndicadoresApi>()
        coEvery { api.obtenerIndicadores() } throws IOException("sin red")
        runTest {
            IndicadoresRepository(api).obtenerIndicadores() shouldBe
                ResultadoIndicadores.Error(IndicadoresRepository.MENSAJE_SIN_CONEXION)
        }
    }

    "un error HTTP informa el código de respuesta" {
        val api = mockk<IndicadoresApi>()
        coEvery { api.obtenerIndicadores() } throws
            HttpException(Response.error<IndicadoresResponse>(503, "".toResponseBody(null)))
        runTest {
            val error = IndicadoresRepository(api).obtenerIndicadores()
                .shouldBeInstanceOf<ResultadoIndicadores.Error>()
            error.mensaje shouldBe "El servicio de indicadores respondió con error 503"
        }
    }

    "un JSON con formato inesperado se informa como error" {
        val api = mockk<IndicadoresApi>()
        coEvery { api.obtenerIndicadores() } throws JsonSyntaxException("formato")
        runTest {
            IndicadoresRepository(api).obtenerIndicadores() shouldBe
                ResultadoIndicadores.Error(IndicadoresRepository.MENSAJE_SIN_DATOS)
        }
    }

    // ---- API de respaldo (open.er-api.com) ----

    val tasasOk = TasasRespaldoResponse(
        resultado = "success",
        actualizadoUnix = 1795910400L, // 29-11-2026 en segundos
        tasas = mapOf("CLP" to 950.0, "EUR" to 0.95)
    )

    "si mindicador.cl falla, el dólar y el euro salen del respaldo" {
        val api = mockk<IndicadoresApi>()
        val respaldo = mockk<TasasRespaldoApi>()
        coEvery { api.obtenerIndicadores() } throws IOException("mindicador caído")
        coEvery { respaldo.tasasDesdeDolar() } returns tasasOk

        runTest {
            val r = IndicadoresRepository(api, respaldo).obtenerIndicadores()
            r.shouldBeInstanceOf<ResultadoIndicadores.Ok>()
            r.fuente shouldBe IndicadoresRepository.FUENTE_RESPALDO
            r.indicadores.map { it.codigo } shouldBe listOf("dolar", "euro")
            r.indicadores[0].valor shouldBe 950.0
            r.indicadores[1].valor shouldBe 1000.0 // 950 / 0.95
            r.indicadores[0].fecha?.take(10) shouldBe "2026-11-29"
        }
    }

    "si mindicador.cl responde bien, no se llama al respaldo" {
        val api = mockk<IndicadoresApi>()
        val respaldo = mockk<TasasRespaldoApi>()
        coEvery { api.obtenerIndicadores() } returns IndicadoresResponse(dolar = dolar, uf = uf)

        runTest {
            IndicadoresRepository(api, respaldo).obtenerIndicadores() shouldBe
                ResultadoIndicadores.Ok(listOf(dolar, uf), IndicadoresRepository.FUENTE_PRINCIPAL)
        }
        coVerify(exactly = 0) { respaldo.tasasDesdeDolar() }
    }

    "si las dos APIs fallan, se muestra el error de mindicador.cl" {
        val api = mockk<IndicadoresApi>()
        val respaldo = mockk<TasasRespaldoApi>()
        coEvery { api.obtenerIndicadores() } throws IOException("sin red")
        coEvery { respaldo.tasasDesdeDolar() } throws IOException("sin red")

        runTest {
            IndicadoresRepository(api, respaldo).obtenerIndicadores() shouldBe
                ResultadoIndicadores.Error(IndicadoresRepository.MENSAJE_SIN_CONEXION)
        }
    }

    "si el respaldo responde sin el peso chileno, se muestra el error original" {
        val api = mockk<IndicadoresApi>()
        val respaldo = mockk<TasasRespaldoApi>()
        coEvery { api.obtenerIndicadores() } throws IOException("sin red")
        coEvery { respaldo.tasasDesdeDolar() } returns TasasRespaldoResponse(resultado = "error")

        runTest {
            IndicadoresRepository(api, respaldo).obtenerIndicadores() shouldBe
                ResultadoIndicadores.Error(IndicadoresRepository.MENSAJE_SIN_CONEXION)
        }
    }
})
