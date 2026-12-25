package com.example.domain

enum class RiskVerdict {
    SAFE,
    SUSPICIOUS,
    HIGH_RISK
}

enum class FlagSeverity(val weight: Int) {
    LOW(10),
    MEDIUM(22),
    HIGH(35),
    CRITICAL(45)
}

enum class ScanSourceType {
    MESSAGE,
    QR
}

data class RiskFlag(
    val id: String,
    val severity: FlagSeverity,
    val titleEn: String,
    val titleSi: String,
    val titleTa: String,
    val explanationEn: String,
    val explanationSi: String,
    val explanationTa: String,
    val matchedText: String
) {
    fun titleFor(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> titleEn
        AppLanguage.SINHALA -> titleSi
        AppLanguage.TAMIL -> titleTa
    }

    fun explanationFor(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> explanationEn
        AppLanguage.SINHALA -> explanationSi
        AppLanguage.TAMIL -> explanationTa
    }
}

data class ExtractedLinkInfo(
    val rawText: String,
    val normalizedUrl: String,
    val domain: String,
    val scheme: String,
    val wasDefanged: Boolean = false
)

data class RiskAnalysisResult(
    val inputText: String,
    val score: Int,
    val verdict: RiskVerdict,
    val extractedUrls: List<String>,
    val extractedLinks: List<ExtractedLinkInfo>,
    val flags: List<RiskFlag>,
    val sourceType: ScanSourceType = ScanSourceType.MESSAGE,
    val analyzedAtMillis: Long = System.currentTimeMillis()
)

data class ScanRecord(
    val id: Long = 0L,
    val timestamp: Long,
    val inputText: String,
    val messageSnippet: String,
    val extractedUrls: List<String>,
    val riskScore: Int,
    val verdict: RiskVerdict,
    val flagCount: Int,
    val sourceType: ScanSourceType
)

/**
 * Decoupled interface for optional, user-consented AI Deep Scan proxy analysis.
 * Core local RiskAnalyzer remains unlimited and offline by default.
 */
interface AiExplanationProvider {
    val isConfigured: Boolean

    suspend fun analyzeDeepScan(
        localResult: RiskAnalysisResult,
        language: AppLanguage,
        overrideMessageText: String? = null
    ): AiDeepScanOutcome
}

class NoOpAiExplanationProvider : AiExplanationProvider {
    override val isConfigured: Boolean = false

    override suspend fun analyzeDeepScan(
        localResult: RiskAnalysisResult,
        language: AppLanguage,
        overrideMessageText: String?
    ): AiDeepScanOutcome = AiDeepScanOutcome.Failure(AiDeepScanError.NotConfigured)
}
