package com.example

import com.example.domain.AppLanguage
import com.example.domain.RiskAnalysisResult
import com.example.domain.RiskAnalyzer
import com.example.domain.RiskVerdict
import com.example.domain.ScanSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskAnalyzerTest {

    private fun assertAllFlagsLocalized(result: RiskAnalysisResult) {
        for (flag in result.flags) {
            assertTrue("titleEn blank for ${flag.id}", flag.titleEn.isNotBlank())
            assertTrue("titleSi blank for ${flag.id}", flag.titleSi.isNotBlank())
            assertTrue("titleTa blank for ${flag.id}", flag.titleTa.isNotBlank())
            assertTrue("explanationEn blank for ${flag.id}", flag.explanationEn.isNotBlank())
            assertTrue("explanationSi blank for ${flag.id}", flag.explanationSi.isNotBlank())
            assertTrue("explanationTa blank for ${flag.id}", flag.explanationTa.isNotBlank())
            AppLanguage.entries.forEach { lang ->
                assertTrue(flag.titleFor(lang).isNotBlank())
                assertTrue(flag.explanationFor(lang).isNotBlank())
            }
        }
    }

    @Test
    fun `empty and blank inputs return safe with zero score`() {
        val emptyResult = RiskAnalyzer.analyze("")
        assertEquals(0, emptyResult.score)
        assertEquals(RiskVerdict.SAFE, emptyResult.verdict)
        assertTrue(emptyResult.extractedUrls.isEmpty())
        assertTrue(emptyResult.flags.isEmpty())

        val blankResult = RiskAnalyzer.analyze("   \n\t  ")
        assertEquals(0, blankResult.score)
        assertEquals(RiskVerdict.SAFE, blankResult.verdict)
    }

    @Test
    fun `safe official message scores safe with extracted https link`() {
        val msg = "Dialog: Your monthly bill of Rs. 1,450.00 is ready. View safely on https://www.dialog.lk/myaccount"
        val result = RiskAnalyzer.analyze(msg)

        assertEquals(RiskVerdict.SAFE, result.verdict)
        assertTrue("Expected score < 25, got ${result.score}", result.score < 25)
        assertEquals(listOf("https://www.dialog.lk/myaccount"), result.extractedUrls)
        assertTrue(result.flags.isEmpty())
    }

    @Test
    fun `bank otp phishing message triggers high risk and localized flags`() {
        val msg = "URGENT: Your BOC account will be blocked within 24 hours. Verify your OTP immediately at http://boc-verify-lk.xyz/login"
        val result = RiskAnalyzer.analyze(msg)

        assertEquals(RiskVerdict.HIGH_RISK, result.verdict)
        assertTrue(result.score >= 60)
        val flagIds = result.flags.map { it.id }.toSet()
        assertTrue(flagIds.contains("credential_request"))
        assertTrue(flagIds.contains("urgency_pressure"))
        assertTrue(flagIds.contains("non_https_link"))
        assertTrue(flagIds.contains("high_risk_tld"))
        assertTrue(flagIds.contains("brand_impersonation"))
        assertAllFlagsLocalized(result)
    }

    @Test
    fun `courier fee scam with url shortener scores high risk`() {
        val msg = "SL Post: Your parcel is held due to incomplete address. Pay Rs. 250 customs fee at https://bit.ly/slpost-fee"
        val result = RiskAnalyzer.analyze(msg)

        assertEquals(RiskVerdict.HIGH_RISK, result.verdict)
        val flagIds = result.flags.map { it.id }.toSet()
        assertTrue(flagIds.contains("fake_delivery_fee"))
        assertTrue(flagIds.contains("url_shortener"))
        assertTrue(flagIds.contains("brand_impersonation"))
        assertAllFlagsLocalized(result)
    }

    @Test
    fun `standalone url shortener is flagged as suspicious`() {
        val result = RiskAnalyzer.analyze("Check this link https://tinyurl.com/promo99")

        assertEquals(RiskVerdict.SUSPICIOUS, result.verdict)
        assertTrue(result.flags.any { it.id == "url_shortener" })
        assertAllFlagsLocalized(result)
    }

    @Test
    fun `raw ip url is flagged as high risk`() {
        val result = RiskAnalyzer.analyze("Log in now at http://192.168.10.45/bank/verify")

        assertEquals(RiskVerdict.HIGH_RISK, result.verdict)
        val flagIds = result.flags.map { it.id }.toSet()
        assertTrue(flagIds.contains("raw_ip_url"))
        assertTrue(flagIds.contains("non_https_link"))
        assertEquals("192.168.10.45", result.extractedLinks.first().domain)
        assertAllFlagsLocalized(result)
    }

    @Test
    fun `at symbol obfuscation extracts real destination domain and flags high risk`() {
        val result = RiskAnalyzer.analyze("Visit https://boc.lk@evil-phish.com/signin")

        assertEquals(RiskVerdict.HIGH_RISK, result.verdict)
        assertTrue(result.flags.any { it.id == "at_obfuscation" })
        assertEquals("evil-phish.com", result.extractedLinks.first().domain)
        assertAllFlagsLocalized(result)
    }

    @Test
    fun `punycode domain triggers homograph flag`() {
        val result = RiskAnalyzer.analyze("Verify PayPal at https://xn--pypal-4ve.com/login")

        assertTrue(result.score >= 35)
        assertTrue(result.flags.any { it.id == "punycode_homograph" })
        assertTrue(result.flags.any { it.id == "brand_impersonation" })
        assertAllFlagsLocalized(result)
    }

    @Test
    fun `defanged urls with hxxps and bracket dots are normalized and flagged`() {
        val result = RiskAnalyzer.analyze("Update password at hxxps://secure-bank[.]xyz/auth")

        assertEquals(listOf("https://secure-bank.xyz/auth"), result.extractedUrls)
        val flagIds = result.flags.map { it.id }.toSet()
        assertTrue(flagIds.contains("defanged_url"))
        assertTrue(flagIds.contains("high_risk_tld"))
        assertTrue(flagIds.contains("credential_request"))
        assertAllFlagsLocalized(result)
    }

    @Test
    fun `zero width characters inside ascii link are detected and stripped for url extraction`() {
        val result = RiskAnalyzer.analyze("Tap https://bit\u200B.ly/free-gift")

        assertTrue(result.flags.any { it.id == "zero_width_obfuscation" })
        assertTrue(result.flags.any { it.id == "url_shortener" })
        assertEquals(listOf("https://bit.ly/free-gift"), result.extractedUrls)
        assertAllFlagsLocalized(result)
    }

    @Test
    fun `legitimate sinhala zwj in official message does not falsely trigger zero width flag`() {
        val sinhalaSafe = "ශ්‍රී ලංකා ටෙලිකොම්: ඔබගේ බිල්පත https://www.slt.lk/bill වෙතින් බලන්න."
        val result = RiskAnalyzer.analyze(sinhalaSafe)

        assertFalse(result.flags.any { it.id == "zero_width_obfuscation" })
        assertEquals(RiskVerdict.SAFE, result.verdict)
    }

    @Test
    fun `singlish and tamil scam cues are detected and localized`() {
        val singlishMsg = "Oyaage BOC account eka block wenawa wahama otp eka ewanna: https://boc-help.top/otp"
        val singlishResult = RiskAnalyzer.analyze(singlishMsg)

        assertEquals(RiskVerdict.HIGH_RISK, singlishResult.verdict)
        val singlishIds = singlishResult.flags.map { it.id }.toSet()
        assertTrue(singlishIds.contains("credential_request"))
        assertTrue(singlishIds.contains("urgency_pressure"))
        assertTrue(singlishIds.contains("brand_impersonation"))
        assertAllFlagsLocalized(singlishResult)

        val tamilMsg = "அவசரம்: உங்கள் பார்சல் சுங்க கட்டணம் செலுத்த https://tinyurl.com/tamil-post பார்க்கவும். otp anuppunga"
        val tamilResult = RiskAnalyzer.analyze(tamilMsg)

        assertEquals(RiskVerdict.HIGH_RISK, tamilResult.verdict)
        val tamilIds = tamilResult.flags.map { it.id }.toSet()
        assertTrue(tamilIds.contains("urgency_pressure"))
        assertTrue(tamilIds.contains("fake_delivery_fee"))
        assertTrue(tamilIds.contains("credential_request"))
        assertTrue(tamilIds.contains("url_shortener"))
        assertAllFlagsLocalized(tamilResult)
    }

    @Test
    fun `multiple urls and mixed case tricks are handled cleanly`() {
        val msg = "First check HtTp://Example.com then login at HTTPS://PAYPAL-VERIFY-USER-SECURE.XYZ/signin"
        val result = RiskAnalyzer.analyze(msg, ScanSourceType.QR)

        assertEquals(2, result.extractedUrls.size)
        assertEquals(ScanSourceType.QR, result.sourceType)
        val flagIds = result.flags.map { it.id }.toSet()
        assertTrue(flagIds.contains("non_https_link"))
        assertTrue(flagIds.contains("high_risk_tld"))
        assertTrue(flagIds.contains("deceptive_subdomain"))
        assertTrue(flagIds.contains("brand_impersonation"))
        assertAllFlagsLocalized(result)
    }
}
