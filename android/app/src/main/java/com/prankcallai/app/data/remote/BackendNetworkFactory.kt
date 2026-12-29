package com.prankcallai.app.data.remote

import com.google.gson.Gson
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

data class LiveSocketEvent(
    val event: String,
    val status: String? = null,
    val detail: String? = null,
    val speaker: String? = null,
    val text: String? = null,
    val call: CallApiResponse? = null
)

/**
 * Factory creating Retrofit services and live OkHttp WebSocket listeners for the FastAPI backend.
 */
object BackendNetworkFactory {
    private val gson = Gson()

    fun buildOkHttp(apiKey: String): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val builder = chain.request().newBuilder()
                if (apiKey.isNotBlank()) {
                    builder.header("X-API-Key", apiKey.trim())
                }
                chain.proceed(builder.build())
            }
            .build()
    }

    fun createApi(baseUrl: String, apiKey: String): PrankCallApiService {
        val normalized = normalizeHttpUrl(baseUrl)
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(buildOkHttp(apiKey))
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(PrankCallApiService::class.java)
    }

    fun normalizeHttpUrl(raw: String): String {
        val cleaned = raw.trim().trimEnd('/').ifEmpty { "http://10.0.2.2:8000" }
        val withScheme = if (cleaned.startsWith("http://") || cleaned.startsWith("https://")) {
            cleaned
        } else {
            "http://$cleaned"
        }
        return "$withScheme/"
    }

    fun toWebSocketUrl(baseHttpUrl: String, callId: String): String {
        val clean = normalizeHttpUrl(baseHttpUrl).trimEnd('/')
        val wsBase = when {
            clean.startsWith("https://") -> "wss://" + clean.removePrefix("https://")
            clean.startsWith("http://") -> "ws://" + clean.removePrefix("http://")
            else -> "ws://$clean"
        }
        return "$wsBase/ws/calls/$callId"
    }

    fun connectCallSocket(
        baseUrl: String,
        apiKey: String,
        callId: String,
        onEvent: (LiveSocketEvent) -> Unit,
        onFailure: (String) -> Unit
    ): WebSocket {
        val request = Request.Builder()
            .url(toWebSocketUrl(baseUrl, callId))
            .apply { if (apiKey.isNotBlank()) header("X-API-Key", apiKey.trim()) }
            .build()

        return buildOkHttp(apiKey).newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    try {
                        val parsed = gson.fromJson(text, LiveSocketEvent::class.java)
                        if (parsed != null) onEvent(parsed)
                    } catch (_: Exception) {
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    onFailure(t.message ?: "Live WebSocket disconnected")
                }
            }
        )
    }
}
