package com.mhasanzare82.chartjadid.market

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** Shared HTTPS transport for native market providers. */
class NativeMarketClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun getText(url: String, headers: Map<String, String> = emptyMap()): String =
        execute(url, "GET", null, headers)

    fun postJson(url: String, body: String, headers: Map<String, String> = emptyMap()): String =
        execute(
            url,
            "POST",
            body,
            mapOf("Content-Type" to "application/json") + headers
        )

    private fun execute(
        url: String,
        method: String,
        body: String?,
        headers: Map<String, String>
    ): String {
        require(url.startsWith("https://")) { "Only HTTPS market endpoints are allowed." }
        val builder = Request.Builder().url(url).header("Accept", "application/json")
        headers.forEach { (key, value) -> builder.header(key, value) }
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(
                (body ?: "").toRequestBody("application/json; charset=utf-8".toMediaType())
            )
            else -> error("Unsupported HTTP method: $method")
        }
        http.newCall(builder.build()).execute().use { response ->
            val payload = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw MarketProviderException("HTTP ${response.code}: market provider request failed")
            }
            if (payload.isBlank()) throw MarketProviderException("Market provider returned an empty response")
            return payload
        }
    }
}
