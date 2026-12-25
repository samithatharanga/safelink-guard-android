package com.example

import com.example.data.preferences.InstallTokenStore
import com.example.data.remote.AiProxyCodec
import com.example.data.remote.AiProxyHttpClient
import com.example.data.remote.ProxyHttpResponse
import com.example.data.remote.RemoteAiExplanationProvider
import com.example.domain.AiDeepScanError
import com.example.domain.AiDeepScanOutcome
import com.example.domain.AiDeepScanResult
import com.example.domain.AppLanguage
import com.example.domain.HybridRiskCombiner
import com.example.domain.RiskAnalyzer
import com.example.domain.RiskVerdict
import com.example.domain.SensitiveInputChecker
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiDeepScanTest {

    private class FakeInstallTokenStore(
        private val token: String = "11111111-2222-4333-8444-555555555555"
    ) : InstallTokenStore {
        override fun getOrCreateInstallToken(): String = token
    }

    private class FakeHttpClient(
        private val handler: (endpointUrl: String, installToken: String, jsonBody: String) -> ProxyHttpResponse
    ) : AiProxyHttpClient {
        var callCount: Int = 0
            private set
        var lastBody: String = ""
            private set
        var lastToken: String = ""
            private set
        var lastUrl: String = ""
            private set

        override suspend fun postAnalyze(
            endpointUrl: String,
            installToken: String,
            jsonBody: String
        ): ProxyHttpResponse {
            callCount++
            lastUrl = endpointUrl
            lastToken = installToken
            lastBody = jsonBody
            return handler(endpointUrl, installToken, jsonBody)
        }
    }

    @Test
    fun `strict json parser clamps score and quota and truncates long strings`() {
        val longSummary = "S".repeat(520)
        val longBullet = "B".repeat(220)
        val json = """
            {
              "aiVerdict": "HIGH_RISK",
              "aiRiskScore": 999,
              "summary": "$longSummary",
              "keyReasons": ["$longBullet", "R2", "R3", "R4", "R5", "R6_ignored"],
              "safetyAdvice": ["$longBullet", "A2", "A3", "A4", "A5_ignored"],
              "remainingQuota": 42,
              "resetAt": "2027-01-01T00:00:00Z",
              "unexpectedField": { "nested": true }
            }
        """.trimIndent()

        val parsed = AiProxyCodec.parseResponseJson(json)
        assertNotNull(parsed)
        parsed!!
        assertEquals(RiskVerdict.HIGH_RISK, parsed.aiVerdict)
        assertEquals(100, parsed.aiRiskScore)
        assertEquals(400, parsed.summary.length)
        assertEquals(5, parsed.keyReasons.size)
        assertEquals(160, parsed.keyReasons.first().length)
        assertEquals(4, parsed.safetyAdvice.size)
        assertEquals(160, parsed.safetyAdvice.first().length)
        assertEquals(5, parsed.remainingQuota)
        assertEquals("2027-01-01T00:00:00Z", parsed.resetAt)
    }

    @Test
    fun `strict json parser clamps negative score and quota to zero and rejects invalid verdicts`() {
        val negativeClamped = AiProxyCodec.parseResponseJson(
            """
            {
              "aiVerdict": "SAFE",
              "aiRiskScore": -25,
              "summary": "Clean",
              "keyReasons": [],
              "safetyAdvice": [],
              "remainingQuota": -3,
              "resetAt": "2027-01-01T00:00:00Z"
            }
            """.trimIndent()
        )
        assertNotNull(negativeClamped)
        assertEquals(0, negativeClamped!!.aiRiskScore)
        assertEquals(0, negativeClamped.remainingQuota)

        val invalidVerdict = AiProxyCodec.parseResponseJson(
            """{"aiVerdict":"UNKNOWN","aiRiskScore":10,"summary":"x"}"""
        )
        assertNull(invalidVerdict)

        val malformed = AiProxyCodec.parseResponseJson("{not valid json")
        assertNull(malformed)
    }

    @Test
    fun `hybrid risk combiner prevents ai from downgrading deterministic high risk`() {
        val localHighRisk = RiskAnalyzer.analyze(
            "URGENT: Your BOC account is blocked. Verify OTP at http://192.168.1.99/boc"
        )
        assertEquals(RiskVerdict.HIGH_RISK, localHighRisk.verdict)

        val optimisticAi = AiDeepScanResult(
            aiVerdict = RiskVerdict.SAFE,
            aiRiskScore = 10,
            summary = "Looks okay",
            keyReasons = emptyList(),
            safetyAdvice = emptyList(),
            remainingQuota = 4,
            resetAt = "2027-01-01T00:00:00Z"
        )

        val combined = HybridRiskCombiner.combine(localHighRisk, optimisticAi)
        assertEquals(RiskVerdict.HIGH_RISK, combined.combinedVerdict)
        assertTrue(combined.wasConservativelyHeld)
    }

    @Test
    fun `sensitive pattern checker detects otp pins cards and redacts without breaking urls`() {
        val otpMsg = "My BOC OTP is 482910 please check https://example.com/verify/123456"
        assertTrue(SensitiveInputChecker.containsPotentialSensitiveDigits(otpMsg))
        val redactedOtp = SensitiveInputChecker.redactSensitiveDigits(otpMsg)
        assertFalse(redactedOtp.contains("482910"))
        assertTrue(redactedOtp.contains("[REDACTED]"))
        assertTrue(redactedOtp.contains("https://example.com/verify/123456"))

        val cardMsg = "Card 4532 1234 5678 9012 blocked"
        assertTrue(SensitiveInputChecker.containsPotentialSensitiveDigits(cardMsg))
        val redactedCard = SensitiveInputChecker.redactSensitiveDigits(cardMsg)
        assertTrue(redactedCard.contains("[REDACTED]"))
        assertFalse(redactedCard.contains("9012"))

        val safeMsg = "Your parcel arrives within 24 hours via https://www.dialog.lk"
        assertFalse(SensitiveInputChecker.containsPotentialSensitiveDigits(safeMsg))
    }

    @Test
    fun `provider handles blank proxy url and rejects non-https proxy url`() = runTest {
        val localResult = RiskAnalyzer.analyze("Check https://example.com")
        val fakeClient = FakeHttpClient { _, _, _ -> ProxyHttpResponse(200, "{}") }

        val blankProvider = RemoteAiExplanationProvider("", FakeInstallTokenStore(), fakeClient)
        assertFalse(blankProvider.isConfigured)
        val blankOutcome = blankProvider.analyzeDeepScan(localResult, AppLanguage.ENGLISH)
        assertEquals(AiDeepScanOutcome.Failure(AiDeepScanError.NotConfigured), blankOutcome)
        assertEquals(0, fakeClient.callCount)

        val httpProvider = RemoteAiExplanationProvider("http://insecure.example.com", FakeInstallTokenStore(), fakeClient)
        assertFalse(httpProvider.isConfigured)
        val httpOutcome = httpProvider.analyzeDeepScan(localResult, AppLanguage.ENGLISH)
        assertEquals(AiDeepScanOutcome.Failure(AiDeepScanError.NotConfigured), httpOutcome)
        assertEquals(0, fakeClient.callCount)
    }

    @Test
    fun `provider refuses input exceeding 2000 characters and strips control characters`() = runTest {
        val fakeClient = FakeHttpClient { _, _, _ ->
            ProxyHttpResponse(
                200,
                """{"aiVerdict":"SAFE","aiRiskScore":5,"summary":"Ok","keyReasons":[],"safetyAdvice":[],"remainingQuota":4,"resetAt":"2027-01-01T00:00:00Z"}"""
            )
        }
        val provider = RemoteAiExplanationProvider(
            proxyBaseUrl = "https://proxy.safelink.example",
            installTokenStore = FakeInstallTokenStore(),
            httpClient = fakeClient
        )

        val tooLong = "A".repeat(2001)
        val longResult = RiskAnalyzer.analyze(tooLong)
        val tooLongOutcome = provider.analyzeDeepScan(longResult, AppLanguage.ENGLISH)
        assertEquals(AiDeepScanOutcome.Failure(AiDeepScanError.InputTooLong), tooLongOutcome)
        assertEquals(0, fakeClient.callCount)

        val withControlChars = "Hello\u0000\u0007\u200B world\u001F\nhttps://example.com"
        val cleanResult = RiskAnalyzer.analyze(withControlChars)
        val successOutcome = provider.analyzeDeepScan(cleanResult, AppLanguage.SINHALA)
        assertTrue(successOutcome is AiDeepScanOutcome.Success)
        assertEquals(1, fakeClient.callCount)
        assertEquals("https://proxy.safelink.example/v1/analyze", fakeClient.lastUrl)
        assertEquals("11111111-2222-4333-8444-555555555555", fakeClient.lastToken)
        assertFalse(fakeClient.lastBody.contains('\u0000'))
        assertFalse(fakeClient.lastBody.contains('\u200B'))
        assertTrue(fakeClient.lastBody.contains("\"language\":\"si\""))
    }

    @Test
    fun `provider maps 429, 503, 400, timeout, offline, and malformed responses cleanly`() = runTest {
        val localResult = RiskAnalyzer.analyze("Check https://bit.ly/test")
        val tokenStore = FakeInstallTokenStore()

        val quotaProvider = RemoteAiExplanationProvider(
            "https://proxy.safelink.example",
            tokenStore,
            FakeHttpClient { _, _, _ ->
                ProxyHttpResponse(429, """{"error":"monthly quota reached","resetAt":"2027-01-01T00:00:00Z"}""")
            }
        )
        assertEquals(
            AiDeepScanOutcome.Failure(AiDeepScanError.QuotaExhausted("2027-01-01T00:00:00Z")),
            quotaProvider.analyzeDeepScan(localResult, AppLanguage.ENGLISH)
        )

        val unavailableProvider = RemoteAiExplanationProvider(
            "https://proxy.safelink.example",
            tokenStore,
            FakeHttpClient { _, _, _ -> ProxyHttpResponse(503, "unavailable") }
        )
        assertEquals(
            AiDeepScanOutcome.Failure(AiDeepScanError.ServiceUnavailable),
            unavailableProvider.analyzeDeepScan(localResult, AppLanguage.ENGLISH)
        )

        val badRequestProvider = RemoteAiExplanationProvider(
            "https://proxy.safelink.example",
            tokenStore,
            FakeHttpClient { _, _, _ -> ProxyHttpResponse(400, "bad") }
        )
        assertEquals(
            AiDeepScanOutcome.Failure(AiDeepScanError.BadRequest),
            badRequestProvider.analyzeDeepScan(localResult, AppLanguage.ENGLISH)
        )

        val malformedProvider = RemoteAiExplanationProvider(
            "https://proxy.safelink.example",
            tokenStore,
            FakeHttpClient { _, _, _ -> ProxyHttpResponse(200, "not-json") }
        )
        assertEquals(
            AiDeepScanOutcome.Failure(AiDeepScanError.InvalidResponse),
            malformedProvider.analyzeDeepScan(localResult, AppLanguage.ENGLISH)
        )

        val timeoutProvider = RemoteAiExplanationProvider(
            "https://proxy.safelink.example",
            tokenStore,
            object : AiProxyHttpClient {
                override suspend fun postAnalyze(endpointUrl: String, installToken: String, jsonBody: String): ProxyHttpResponse {
                    throw SocketTimeoutException("timed out")
                }
            }
        )
        assertEquals(
            AiDeepScanOutcome.Failure(AiDeepScanError.Timeout),
            timeoutProvider.analyzeDeepScan(localResult, AppLanguage.ENGLISH)
        )

        val offlineProvider = RemoteAiExplanationProvider(
            "https://proxy.safelink.example",
            tokenStore,
            object : AiProxyHttpClient {
                override suspend fun postAnalyze(endpointUrl: String, installToken: String, jsonBody: String): ProxyHttpResponse {
                    throw IOException("offline")
                }
            }
        )
        assertEquals(
            AiDeepScanOutcome.Failure(AiDeepScanError.NetworkOffline),
            offlineProvider.analyzeDeepScan(localResult, AppLanguage.ENGLISH)
        )
    }
}
