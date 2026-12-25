package com.example.domain

data class AiQuotaCache(
    val remainingQuota: Int = DEFAULT_MONTHLY_LIMIT,
    val monthlyLimit: Int = DEFAULT_MONTHLY_LIMIT,
    val resetAt: String = ""
) {
    companion object {
        const val DEFAULT_MONTHLY_LIMIT = 5
    }
}

data class AiDeepScanResult(
    val aiVerdict: RiskVerdict,
    val aiRiskScore: Int,
    val summary: String,
    val keyReasons: List<String>,
    val safetyAdvice: List<String>,
    val remainingQuota: Int,
    val resetAt: String
)

sealed interface AiDeepScanError {
    data object NotConfigured : AiDeepScanError
    data object InputTooLong : AiDeepScanError
    data class QuotaExhausted(val resetAt: String? = null) : AiDeepScanError
    data object RateLimited : AiDeepScanError
    data object ServiceUnavailable : AiDeepScanError
    data object BadRequest : AiDeepScanError
    data object Timeout : AiDeepScanError
    data object NetworkOffline : AiDeepScanError
    data object InvalidResponse : AiDeepScanError
}

sealed interface AiDeepScanOutcome {
    data class Success(val result: AiDeepScanResult) : AiDeepScanOutcome
    data class Failure(val error: AiDeepScanError) : AiDeepScanOutcome
}

data class HybridRiskAssessment(
    val combinedVerdict: RiskVerdict,
    val localResult: RiskAnalysisResult,
    val aiResult: AiDeepScanResult?,
    val wasConservativelyHeld: Boolean
)

object HybridRiskCombiner {
    fun combine(
        localResult: RiskAnalysisResult,
        aiResult: AiDeepScanResult?
    ): HybridRiskAssessment {
        if (aiResult == null) {
            return HybridRiskAssessment(
                combinedVerdict = localResult.verdict,
                localResult = localResult,
                aiResult = null,
                wasConservativelyHeld = false
            )
        }

        val localSeverity = severityRank(localResult.verdict)
        val aiSeverity = severityRank(aiResult.aiVerdict)
        val combinedVerdict = if (localSeverity >= aiSeverity) {
            localResult.verdict
        } else {
            aiResult.aiVerdict
        }

        // Prevent AI from ever downgrading a higher local risk verdict (especially HIGH_RISK deterministic findings)
        val conservativelyHeld = localSeverity > aiSeverity

        return HybridRiskAssessment(
            combinedVerdict = combinedVerdict,
            localResult = localResult,
            aiResult = aiResult,
            wasConservativelyHeld = conservativelyHeld
        )
    }

    private fun severityRank(verdict: RiskVerdict): Int = when (verdict) {
        RiskVerdict.SAFE -> 0
        RiskVerdict.SUSPICIOUS -> 1
        RiskVerdict.HIGH_RISK -> 2
    }
}
