package com.example.appkaiju.stock.repository

import com.example.appkaiju.stock.data.model.Indicador
import com.example.appkaiju.stock.data.remote.IndicadoresApi
import com.example.appkaiju.stock.data.remote.TasasRespaldoApi
import com.google.gson.JsonParseException
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant

sealed class ResultadoIndicadores {
    data class Ok(
        val indicadores: List<Indicador>,
        // De dónde salieron los datos: mindicador.cl o la API de respaldo
        val fuente: String = IndicadoresRepository.FUENTE_PRINCIPAL
    ) : ResultadoIndicadores()
    data class Error(val mensaje: String) : ResultadoIndicadores()
}

/**
 * Obtiene los indicadores económicos desde la API externa.
 * 1) Pregunta a mindicador.cl (dólar, euro, UF y UTM).
 * 2) Si falla, pide el dólar y el euro a la API de respaldo (open.er-api.com).
 * 3) Si las dos fallan, entrega el mensaje de error para la interfaz.
 * Así la falta de internet nunca detiene el resto de la aplicación.
 */
class IndicadoresRepository(
    private val api: IndicadoresApi,
    // Es null en las pruebas que solo revisan mindicador.cl
    private val respaldo: TasasRespaldoApi? = null
) {

    suspend fun obtenerIndicadores(): ResultadoIndicadores {
        val principal = desdeMindicador()
        if (principal is ResultadoIndicadores.Ok || respaldo == null) return principal
        // Si el respaldo también falla, se muestra el error de la API principal
        return desdeRespaldo(respaldo) ?: principal
    }

    private suspend fun desdeMindicador(): ResultadoIndicadores =
        try {
            val respuesta = api.obtenerIndicadores()
            val lista = listOfNotNull(respuesta.dolar, respuesta.euro, respuesta.uf, respuesta.utm)
                .filter { (it.valor ?: 0.0) > 0.0 }
            if (lista.isEmpty()) {
                ResultadoIndicadores.Error(MENSAJE_SIN_DATOS)
            } else {
                ResultadoIndicadores.Ok(lista)
            }
        } catch (e: IOException) {
            ResultadoIndicadores.Error(MENSAJE_SIN_CONEXION)
        } catch (e: HttpException) {
            ResultadoIndicadores.Error("El servicio de indicadores respondió con error ${e.code()}")
        } catch (e: JsonParseException) {
            ResultadoIndicadores.Error(MENSAJE_SIN_DATOS)
        }

    /** Arma el dólar y el euro en pesos con la API de respaldo. Devuelve null si falla. */
    private suspend fun desdeRespaldo(api: TasasRespaldoApi): ResultadoIndicadores.Ok? =
        try {
            val r = api.tasasDesdeDolar()
            val pesosPorDolar = r.tasas?.get("CLP")
            val eurosPorDolar = r.tasas?.get("EUR")
            if (r.resultado != "success" || pesosPorDolar == null || pesosPorDolar <= 0.0) {
                null
            } else {
                // La fecha llega en segundos (unix); se pasa a "2026-12-03T..." como la de mindicador
                val fecha = r.actualizadoUnix?.let { Instant.ofEpochSecond(it).toString() }
                val dolar = Indicador("dolar", "Dólar", "Pesos", fecha, pesosPorDolar)
                // 1 euro en pesos = (pesos por dólar) / (euros por dólar)
                val euro = eurosPorDolar?.takeIf { it > 0.0 }?.let {
                    Indicador("euro", "Euro", "Pesos", fecha, pesosPorDolar / it)
                }
                ResultadoIndicadores.Ok(listOfNotNull(dolar, euro), FUENTE_RESPALDO)
            }
        } catch (e: IOException) {
            null
        } catch (e: HttpException) {
            null
        } catch (e: JsonParseException) {
            null
        }

    companion object {
        const val MENSAJE_SIN_CONEXION = "Sin conexión: no se pudieron cargar los indicadores"
        const val MENSAJE_SIN_DATOS = "La API no devolvió indicadores válidos"
        const val FUENTE_PRINCIPAL = "mindicador.cl"
        const val FUENTE_RESPALDO = "ExchangeRate-API (exchangerate-api.com)"
    }
}