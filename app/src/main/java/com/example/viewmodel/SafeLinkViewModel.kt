package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScanHistoryRepository
import com.example.domain.AiExplanationProvider
import com.example.domain.AppLanguage
import com.example.domain.AppThemeMode
import com.example.domain.NoOpAiExplanationProvider
import com.example.domain.RiskAnalysisResult
import com.example.domain.RiskAnalyzer
import com.example.domain.RiskVerdict
import com.example.domain.ScanRecord
import com.example.domain.ScanSourceType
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

data class SafeLinkUiState(
    val inputText: String = "",
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val activeResult: RiskAnalysisResult? = null,
    val history: List<ScanRecord> = emptyList(),
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val isQrSheetVisible: Boolean = false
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
    val isQrSheetVisible: Boolean = false
)

class SafeLinkViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val historyRepository: ScanHistoryRepository,
    @Suppress("unused")
    private val aiExplanationProvider: AiExplanationProvider = NoOpAiExplanationProvider()
) : ViewModel() {

    private val transientState = MutableStateFlow(LocalTransientState())

    val uiState: StateFlow<SafeLinkUiState> = combine(
        transientState,
        preferencesRepository.languageFlow,
        preferencesRepository.themeModeFlow,
        historyRepository.scanHistoryFlow
    ) { local, language, themeMode, history ->
        SafeLinkUiState(
            inputText = local.inputText,
            language = language,
            themeMode = themeMode,
            activeResult = local.activeResult,
            history = history,
            historyFilter = local.historyFilter,
            isQrSheetVisible = local.isQrSheetVisible
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SafeLinkUiState()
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
        transientState.update { it.copy(activeResult = result) }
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
                isQrSheetVisible = false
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
        transientState.update { it.copy(activeResult = result) }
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
}

class SafeLinkViewModelFactory(
    private val preferencesRepository: UserPreferencesRepository,
    private val historyRepository: ScanHistoryRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SafeLinkViewModel::class.java)) {
            return SafeLinkViewModel(preferencesRepository, historyRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
