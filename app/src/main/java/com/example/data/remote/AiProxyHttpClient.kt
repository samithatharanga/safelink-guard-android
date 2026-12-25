package com.example.data.remote

data class ProxyHttpResponse(
    val statusCode: Int,
    val body: String
)

interface AiProxyHttpClient {
    suspend fun postAnalyze(
        endpointUrl: String,
        installToken: String,
        jsonBody: String
    ): ProxyHttpResponse
}
