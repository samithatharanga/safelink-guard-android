package com.example.data.remote

import com.example.domain.AiDeepScanError
import com.example.domain.AiDeepScanOutcome
import com.example.domain.AiDeepScanResult
import com.example.domain.AiExplanationProvider
import com.example.domain.AppLanguage
import com.example.domain.RiskAnalysisResult
import com.example.domain.RiskVerdict
import kotlinx.coroutines.delay

enum class DebugPreviewSimulationMode {
    DISABLED,
    SUCCESS,
    QUOTA_EXHAUSTED
}

/**
 * DEBUG-only fake provider for Compose previews and unconfigured emulator UI testing.
 * Never compiled into release builds.
 */
class PreviewAiExplanationProvider(
    private val modeProvider: () -> DebugPreviewSimulationMode = { DebugPreviewSimulationMode.SUCCESS }
) : AiExplanationProvider {

    override val isConfigured: Boolean = true

    override suspend fun analyzeDeepScan(
        localResult: RiskAnalysisResult,
        language: AppLanguage,
        overrideMessageText: String?
    ): AiDeepScanOutcome {
        delay(850L)
        return when (modeProvider()) {
            DebugPreviewSimulationMode.DISABLED -> {
                AiDeepScanOutcome.Failure(AiDeepScanError.NotConfigured)
            }
            DebugPreviewSimulationMode.QUOTA_EXHAUSTED -> {
                AiDeepScanOutcome.Failure(AiDeepScanError.QuotaExhausted(resetAt = "2027-01-01T00:00:00Z"))
            }
            DebugPreviewSimulationMode.SUCCESS -> {
                val simulatedVerdict = when (localResult.verdict) {
                    RiskVerdict.SAFE -> RiskVerdict.SAFE
                    RiskVerdict.SUSPICIOUS -> RiskVerdict.HIGH_RISK
                    RiskVerdict.HIGH_RISK -> RiskVerdict.HIGH_RISK
                }
                val simulatedScore = when (simulatedVerdict) {
                    RiskVerdict.SAFE -> 8
                    RiskVerdict.SUSPICIOUS -> 52
                    RiskVerdict.HIGH_RISK -> maxOf(localResult.score, 88)
                }
                val result = when (language) {
                    AppLanguage.ENGLISH -> AiDeepScanResult(
                        aiVerdict = simulatedVerdict,
                        aiRiskScore = simulatedScore,
                        summary = if (simulatedVerdict == RiskVerdict.SAFE) {
                            "Preview AI check agrees this message looks normal, with no urgent credential traps detected."
                        } else {
                            "Preview AI check detects social-engineering pressure paired with an untrusted link destination."
                        },
                        keyReasons = if (simulatedVerdict == RiskVerdict.SAFE) {
                            listOf("Standard service wording without fear tactics", "Domain matches expected brand pattern")
                        } else {
                            listOf("Urgent action framing pushes quick tapping", "Link destination does not match an official portal")
                        },
                        safetyAdvice = listOf(
                            "Never share OTPs or PINs over links",
                            "Verify using the official app or card helpline"
                        ),
                        remainingQuota = 4,
                        resetAt = "2027-01-01T00:00:00Z"
                    )
                    AppLanguage.SINHALA -> AiDeepScanResult(
                        aiVerdict = simulatedVerdict,
                        aiRiskScore = simulatedScore,
                        summary = if (simulatedVerdict == RiskVerdict.SAFE) {
                            "පෙරදසුන් AI පරීක්ෂාව අනුව මෙම පණිවිඩය සාමාන්‍ය එකක් ලෙස පෙනේ."
                        } else {
                            "පෙරදසුන් AI පරීක්ෂාව මගින් හදිසි පීඩනය සහ අවිශ්වාසදායක සබැඳියක් හඳුනා ගන්නා ලදී."
                        },
                        keyReasons = listOf("සබැඳි ගමනාන්තය නිල වෙබ් අඩවියට නොගැලපේ", "හදිසි පියවර ගැනීමට බලපෑම් කරයි"),
                        safetyAdvice = listOf("කිසි විටෙක OTP හෝ PIN ලබා නොදෙන්න", "නිල දුරකථන අංකයෙන් තහවුරු කරන්න"),
                        remainingQuota = 4,
                        resetAt = "2027-01-01T00:00:00Z"
                    )
                    AppLanguage.TAMIL -> AiDeepScanResult(
                        aiVerdict = simulatedVerdict,
                        aiRiskScore = simulatedScore,
                        summary = if (simulatedVerdict == RiskVerdict.SAFE) {
                            "முன்னோட்ட AI சோதனையில் இந்தச் செய்தி பாதுகாப்பானதாகத் தெரிகிறது."
                        } else {
                            "முன்னோட்ட AI சோதனையில் அவசர அழுத்தம் மற்றும் நம்பகமற்ற இணைப்பு கண்டறியப்பட்டது."
                        },
                        keyReasons = listOf("இணைப்பு அதிகாரப்பூர்வ தளத்துடன் பொருந்தவில்லை", "உடனடி நடவடிக்கைக்கு அழுத்தம் தருகிறது"),
                        safetyAdvice = listOf("OTP அல்லது PIN எண்ணை ஒருபோதும் பகிராதீர்கள்", "அதிகாரப்பூர்வ எண்ணில் உறுதிப்படுத்தவும்"),
                        remainingQuota = 4,
                        resetAt = "2027-01-01T00:00:00Z"
                    )
                }
                AiDeepScanOutcome.Success(result)
            }
        }
    }
}
