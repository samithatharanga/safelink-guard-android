package com.example.data.remote

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * TLS-only OkHttp client for the SafeLink Guard AI Deep Scan proxy.
 * Uses default platform certificate verification (no trust-all overrides) and never logs payloads/tokens.
 */
class OkHttpAiProxyClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
) : AiProxyHttpClient {

    override suspend fun postAnalyze(
        endpointUrl: String,
        installToken: String,
        jsonBody: String
    ): ProxyHttpResponse {
        require(endpointUrl.startsWith("https://", ignoreCase = true)) {
            "AI proxy endpoint must use HTTPS."
        }

        val request = Request.Builder()
            .url(endpointUrl)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("X-Install-Token", installToken)
            .header("X-App-Platform", "android")
            .build()

        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }

            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val bodyText = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
                        if (continuation.isActive) {
                            continuation.resume(
                                ProxyHttpResponse(
                                    statusCode = res.code,
                                    body = bodyText
                                )
                            )
                        }
                    }
                }
            })
        }
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
