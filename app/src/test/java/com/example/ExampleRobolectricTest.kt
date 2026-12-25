package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `trilingual string resources resolve non-blank values in English, Sinhala, and Tamil`() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val expectedAppName = baseContext.getString(R.string.app_name)
        assertEquals("SafeLink Guard", expectedAppName)

        val requiredStringIds = listOf(
            R.string.btn_analyze_risk,
            R.string.privacy_card_body,
            R.string.sample_bank_text,
            R.string.disclaimer_card_title,
            R.string.disclaimer_card_body,
            R.string.ai_card_title,
            R.string.ai_card_subtitle,
            R.string.btn_run_ai_deep_scan,
            R.string.ai_scanning_progress,
            R.string.ai_consent_title,
            R.string.ai_consent_body,
            R.string.ai_sensitive_warning_title,
            R.string.ai_sensitive_warning_body,
            R.string.btn_redact_and_send,
            R.string.btn_send_securely,
            R.string.btn_send_without_redacting,
            R.string.ai_conservative_override_note,
            R.string.ai_error_not_configured,
            R.string.ai_error_input_too_long,
            R.string.ai_error_quota_exhausted,
            R.string.ai_error_rate_limited,
            R.string.ai_error_service_unavailable,
            R.string.ai_error_bad_request,
            R.string.ai_error_timeout,
            R.string.ai_error_offline,
            R.string.ai_error_invalid_response
        )

        listOf("en", "si", "ta").forEach { tag ->
            val config = Configuration(baseContext.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            }
            val res = baseContext.createConfigurationContext(config).resources
            requiredStringIds.forEach { resId ->
                assertTrue(
                    "Missing or blank string ${baseContext.resources.getResourceEntryName(resId)} in $tag",
                    res.getString(resId).isNotBlank()
                )
            }
        }
    }

    @Test
    fun `sample phishing scan navigates to result screen and switches language`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sample_bank_chip").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("analyze_risk_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("result_verdict_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lang_chip_si").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_chip_ta").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("result_back_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("analyze_risk_button").performScrollTo().assertIsDisplayed()
    }
}
