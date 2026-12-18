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

        listOf("en", "si", "ta").forEach { tag ->
            val config = Configuration(baseContext.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            }
            val res = baseContext.createConfigurationContext(config).resources
            assertTrue("Missing analyze button in $tag", res.getString(R.string.btn_analyze_risk).isNotBlank())
            assertTrue("Missing privacy card in $tag", res.getString(R.string.privacy_card_body).isNotBlank())
            assertTrue("Missing sample bank text in $tag", res.getString(R.string.sample_bank_text).isNotBlank())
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
