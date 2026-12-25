package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.InstallTokenStore
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.remote.AiProviderFactory
import com.example.data.remote.AiProxyCodec
import com.example.data.remote.DebugPreviewSimulationMode
import com.example.data.repository.ScanHistoryRepository
import com.example.domain.AiDeepScanError
import com.example.domain.AiDeepScanOutcome
import com.example.domain.AiExplanationProvider
import com.example.domain.AiQuotaCache
import com.example.domain.AppLanguage
import com.example.domain.AppThemeMode
import com.example.domain.HybridRiskAssessment
import com.example.domain.HybridRiskCombiner
import com.example.domain.RiskAnalysisResult
import com.example.domain.RiskAnalyzer
import com.example.domain.RiskVerdict
import com.example.domain.ScanRecord
import com.example.domain.ScanSourceType
import com.example.domain.SensitiveInputChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistoryFilter {
    ALL,
    HIGH_RISK,
    SUSPICIOUS,
    SAFE
}

sealed interface AiDeepScanUiState {
    data object Idle : AiDeepScanUiState
    data object Loading : AiDeepScanUiState
    data class Success(val assessment: HybridRiskAssessment) : AiDeepScanUiState
    data class Error(val error: AiDeepScanError) : AiDeepScanUiState
}

data class SafeLinkUiState(
    val inputText: String = "",
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val activeResult: RiskAnalysisResult? = null,
    val history: List<ScanRecord> = emptyList(),
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val isQrSheetVisible: Boolean = false,
    val aiQuotaCache: AiQuotaCache = AiQuotaCache(),
    val aiDeepScanState: AiDeepScanUiState = AiDeepScanUiState.Idle,
    val isAiConsentDialogVisible: Boolean = false,
    val hasSensitiveDigitsWarning: Boolean = false,
    val isAiConfigured: Boolean = false,
    val debugPreviewMode: DebugPreviewSimulationMode = DebugPreviewSimulationMode.DISABLED
) {
    val totalScanned: Int get() = history.size
    val threatsCaught: Int get() = history.count { it.verdict != RiskVerdict.SAFE }
    val lastScanVerdict: RiskVerdict? get() = history.firstOrNull()?.verdict
    val filteredHistory: List<ScanRecord>
        get() = when (historyFilter) {
            HistoryFilter.ALL -> history
            HistoryFilter.HIGH_RISK -> history.filter { it.verdict == RiskVerdict.HIGH_RISK }
            HistoryFilter.SUSPICIOUS -> history.filter { it.verdict == RiskVerdict.SUSPICIOUS }
            HistoryFilter.SAFE -> history.filter { it.verdict == RiskVerdict.SAFE }
        }
}

private data class LocalTransientState(
    val inputText: String = "",
    val activeResult: RiskAnalysisResult? = null,
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val isQrSheetVisible: Boolean = false,
    val aiDeepScanState: AiDeepScanUiState = AiDeepScanUiState.Idle,
    val isAiConsentDialogVisible: Boolean = false,
    val hasSensitiveDigitsWarning: Boolean = false,
    val debugPreviewMode: DebugPreviewSimulationMode = DebugPreviewSimulationMode.DISABLED
)

class SafeLinkViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val historyRepository: ScanHistoryRepository,
    private val aiProviderFactory: (DebugPreviewSimulationMode) -> AiExplanationProvider
) : ViewModel() {

    private val transientState = MutableStateFlow(LocalTransientState())

    val uiState: StateFlow<SafeLinkUiState> = combine(
        transientState,
        preferencesRepository.languageFlow,
        preferencesRepository.themeModeFlow,
        preferencesRepository.quotaCacheFlow,
        historyRepository.scanHistoryFlow
    ) { local, language, themeMode, quotaCache, history ->
        val provider = aiProviderFactory(local.debugPreviewMode)
        SafeLinkUiState(
            inputText = local.inputText,
            language = language,
            themeMode = themeMode,
            activeResult = local.activeResult,
            history = history,
            historyFilter = local.historyFilter,
            isQrSheetVisible = local.isQrSheetVisible,
            aiQuotaCache = quotaCache,
            aiDeepScanState = local.aiDeepScanState,
            isAiConsentDialogVisible = local.isAiConsentDialogVisible,
            hasSensitiveDigitsWarning = local.hasSensitiveDigitsWarning,
            isAiConfigured = provider.isConfigured,
            debugPreviewMode = local.debugPreviewMode
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SafeLinkUiState(
            isAiConfigured = aiProviderFactory(DebugPreviewSimulationMode.DISABLED).isConfigured
        )
    )

    fun onInputTextChanged(newText: String) {
        transientState.update { it.copy(inputText = newText) }
    }

    fun onClearInput() {
        transientState.update { it.copy(inputText = "") }
    }

    fun analyzeCurrentInput(): Boolean {
        val text = transientState.value.inputText.trim()
        if (text.isEmpty()) return false

        val result = RiskAnalyzer.analyze(
            rawInput = text,
            sourceType = ScanSourceType.MESSAGE
        )
        transientState.update {
            it.copy(
                activeResult = result,
                aiDeepScanState = AiDeepScanUiState.Idle,
                isAiConsentDialogVisible = false,
                hasSensitiveDigitsWarning = false
            )
        }
        viewModelScope.launch {
            historyRepository.saveResult(result)
        }
        return true
    }

    fun inspectQrPayload(payload: String): Boolean {
        val trimmed = payload.trim()
        if (trimmed.isEmpty()) return false

        val result = RiskAnalyzer.analyze(
            rawInput = trimmed,
            sourceType = ScanSourceType.QR
        )
        transientState.update {
            it.copy(
                activeResult = result,
                isQrSheetVisible = false,
                aiDeepScanState = AiDeepScanUiState.Idle,
                isAiConsentDialogVisible = false,
                hasSensitiveDigitsWarning = false
            )
        }
        viewModelScope.launch {
            historyRepository.saveResult(result)
        }
        return true
    }

    fun openHistoryRecord(record: ScanRecord) {
        val result = RiskAnalyzer.analyze(
            rawInput = record.inputText,
            sourceType = record.sourceType,
            nowMillis = record.timestamp
        )
        transientState.update {
            it.copy(
                activeResult = result,
                aiDeepScanState = AiDeepScanUiState.Idle,
                isAiConsentDialogVisible = false,
                hasSensitiveDigitsWarning = false
            )
        }
    }

    fun deleteHistoryRecord(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteScan(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyRepository.clearAllScans()
        }
    }

    fun onHistoryFilterSelected(filter: HistoryFilter) {
        transientState.update { it.copy(historyFilter = filter) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
        }
    }

    fun setThemeMode(themeMode: AppThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(themeMode)
        }
    }

    fun toggleLightDark(isCurrentlyDark: Boolean) {
        val nextMode = if (isCurrentlyDark) AppThemeMode.LIGHT else AppThemeMode.DARK
        setThemeMode(nextMode)
    }

    fun setQrSheetVisible(visible: Boolean) {
        transientState.update { it.copy(isQrSheetVisible = visible) }
    }

    fun setDebugPreviewMode(mode: DebugPreviewSimulationMode) {
        transientState.update {
            it.copy(
                debugPreviewMode = mode,
                aiDeepScanState = AiDeepScanUiState.Idle
            )
        }
    }

    fun requestAiDeepScan() {
        val snapshot = transientState.value
        if (snapshot.aiDeepScanState is AiDeepScanUiState.Loading) return
        val active = snapshot.activeResult ?: return
        val provider = aiProviderFactory(snapshot.debugPreviewMode)

        if (!provider.isConfigured) {
            transientState.update {
                it.copy(aiDeepScanState = AiDeepScanUiState.Error(AiDeepScanError.NotConfigured))
            }
            return
        }

        val sanitized = AiProxyCodec.sanitizeMessageForProxy(active.inputText)
        if (sanitized.length > AiProxyCodec.MAX_MESSAGE_LENGTH) {
            transientState.update {
                it.copy(aiDeepScanState = AiDeepScanUiState.Error(AiDeepScanError.InputTooLong))
            }
            return
        }

        val hasSensitive = SensitiveInputChecker.containsPotentialSensitiveDigits(active.inputText)
        transientState.update {
            it.copy(
                isAiConsentDialogVisible = true,
                hasSensitiveDigitsWarning = hasSensitive
            )
        }
    }

    fun dismissAiConsentDialog() {
        transientState.update {
            it.copy(
                isAiConsentDialogVisible = false,
                hasSensitiveDigitsWarning = false
            )
        }
    }

    fun confirmAiDeepScan(redactSensitiveDigits: Boolean) {
        val snapshot = transientState.value
        if (snapshot.aiDeepScanState is AiDeepScanUiState.Loading) return
        val active = snapshot.activeResult ?: return
        val currentLanguage = uiState.value.language
        val provider = aiProviderFactory(snapshot.debugPreviewMode)

        transientState.update {
            it.copy(
                isAiConsentDialogVisible = false,
                hasSensitiveDigitsWarning = false,
                aiDeepScanState = AiDeepScanUiState.Loading
            )
        }

        val textToSend = if (redactSensitiveDigits) {
            SensitiveInputChecker.redactSensitiveDigits(active.inputText)
        } else {
            active.inputText
        }

        viewModelScope.launch {
            when (val outcome = provider.analyzeDeepScan(active, currentLanguage, textToSend)) {
                is AiDeepScanOutcome.Success -> {
                    preferencesRepository.updateQuotaFromServer(
                        remainingQuota = outcome.result.remainingQuota,
                        resetAt = outcome.result.resetAt
                    )
                    val combined = HybridRiskCombiner.combine(active, outcome.result)
                    transientState.update {
                        it.copy(aiDeepScanState = AiDeepScanUiState.Success(combined))
                    }
                }

                is AiDeepScanOutcome.Failure -> {
                    if (outcome.error is AiDeepScanError.QuotaExhausted) {
                        preferencesRepository.updateQuotaFromServer(
                            remainingQuota = 0,
                            resetAt = outcome.error.resetAt.orEmpty()
                        )
                    }
                    transientState.update {
                        it.copy(aiDeepScanState = AiDeepScanUiState.Error(outcome.error))
                    }
                }
            }
        }
    }
}

class SafeLinkViewModelFactory(
    private val preferencesRepository: UserPreferencesRepository,
    private val historyRepository: ScanHistoryRepository,
    private val installTokenStore: InstallTokenStore
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SafeLinkViewModel::class.java)) {
            return SafeLinkViewModel(
                preferencesRepository = preferencesRepository,
                historyRepository = historyRepository,
                aiProviderFactory = { previewMode ->
                    AiProviderFactory.create(
                        installTokenStore = installTokenStore,
                        debugPreviewModeProvider = { previewMode }
                    )
                }
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
