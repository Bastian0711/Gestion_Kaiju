package com.example.appkaiju.stock.data.model

import com.google.gson.annotations.SerializedName

/**
 * Respuesta de la API de respaldo GET https://open.er-api.com/v6/latest/USD
 * (ExchangeRate-API, gratis y sin clave). Solo trae monedas: no tiene UF ni UTM.
 * "rates" dice cuántas unidades de cada moneda vale 1 dólar. Ejemplo: "CLP": 950.5
 */
data class TasasRespaldoResponse(
    @SerializedName("result") val resultado: String? = null,
    @SerializedName("time_last_update_unix") val actualizadoUnix: Long? = null,
    @SerializedName("rates") val tasas: Map<String, Double>? = null
)