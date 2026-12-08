package com.example.appkaiju.stock.data.remote

import com.example.appkaiju.stock.data.model.TasasRespaldoResponse
import retrofit2.http.GET

/** API de respaldo para el dólar y el euro, por si mindicador.cl no responde. */
interface TasasRespaldoApi {

    /** GET https://open.er-api.com/v6/latest/USD : valor de 1 dólar en cada moneda. */
    @GET("v6/latest/USD")
    suspend fun tasasDesdeDolar(): TasasRespaldoResponse
}