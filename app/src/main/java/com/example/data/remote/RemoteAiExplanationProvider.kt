package com.example.data.remote

import com.example.data.preferences.InstallTokenStore
import com.example.domain.AiDeepScanError
import com.example.domain.AiDeepScanOutcome
import com.example.domain.AiExplanationProvider
import com.example.domain.AppLanguage
import com.example.domain.RiskAnalysisResult
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

class RemoteAiExplanationProvider(
    private val proxyBaseUrl: String,
    private val installTokenStore: InstallTokenStore,
    private val httpClient: AiProxyHttpClient = OkHttpAiProxyClient()
) : AiExplanationProvider {

    private val normalizedBaseUrl: String = proxyBaseUrl.trim().trimEnd('/')

    override val isConfigured: Boolean
        get() = normalizedBaseUrl.startsWith("https://", ignoreCase = true)

    override suspend fun analyzeDeepScan(
        localResult: RiskAnalysisResult,
        language: AppLanguage,
        overrideMessageText: String?
    ): AiDeepScanOutcome {
        if (!isConfigured) {
            return AiDeepScanOutcome.Failure(AiDeepScanError.NotConfigured)
        }

        val rawText = overrideMessageText ?: localResult.inputText
        val sanitizedText = AiProxyCodec.sanitizeMessageForProxy(rawText)
        if (sanitizedText.isBlank()) {
            return AiDeepScanOutcome.Failure(AiDeepScanError.BadRequest)
        }
        if (sanitizedText.length > AiProxyCodec.MAX_MESSAGE_LENGTH) {
            return AiDeepScanOutcome.Failure(AiDeepScanError.InputTooLong)
        }

        val payloadJson = AiProxyCodec.encodeRequestJson(
            messageText = sanitizedText,
            localScore = localResult.score,
            localFlagIds = localResult.flags.map { it.id },
            language = language
        )
        val endpoint = "$normalizedBaseUrl/v1/analyze"
        val installToken = installTokenStore.getOrCreateInstallToken()

        val response = try {
            httpClient.postAnalyze(
                endpointUrl = endpoint,
                installToken = installToken,
                jsonBody = payloadJson
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SocketTimeoutException) {
            return AiDeepScanOutcome.Failure(AiDeepScanError.Timeout)
        } catch (_: IOException) {
            return AiDeepScanOutcome.Failure(AiDeepScanError.NetworkOffline)
        } catch (_: IllegalArgumentException) {
            return AiDeepScanOutcome.Failure(AiDeepScanError.NotConfigured)
        }

        return when (response.statusCode) {
            in 200..299 -> {
                val parsed = AiProxyCodec.parseResponseJson(response.body)
                if (parsed != null) {
                    AiDeepScanOutcome.Success(parsed)
                } else {
                    AiDeepScanOutcome.Failure(AiDeepScanError.InvalidResponse)
                }
            }
            400, 413, 422 -> AiDeepScanOutcome.Failure(AiDeepScanError.BadRequest)
            429 -> {
                val resetAt = AiProxyCodec.parseErrorResetAt(response.body)
                val lowerBody = response.body.lowercase(Locale.ROOT)
                if (resetAt != null || lowerBody.contains("quota") || lowerBody.contains("month")) {
                    AiDeepScanOutcome.Failure(AiDeepScanError.QuotaExhausted(resetAt))
                } else {
                    AiDeepScanOutcome.Failure(AiDeepScanError.RateLimited)
                }
            }
            503, 502, 504 -> AiDeepScanOutcome.Failure(AiDeepScanError.ServiceUnavailable)
            else -> AiDeepScanOutcome.Failure(AiDeepScanError.ServiceUnavailable)
        }
    }
}
