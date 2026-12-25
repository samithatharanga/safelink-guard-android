package com.example.data.remote

import com.example.BuildConfig
import com.example.data.preferences.InstallTokenStore
import com.example.domain.AiExplanationProvider

object AiProviderFactory {
    val isDebugPreviewSimulationAvailable: Boolean
        get() = BuildConfig.AI_PROXY_BASE_URL.isBlank()

    fun create(
        installTokenStore: InstallTokenStore,
        debugPreviewModeProvider: () -> DebugPreviewSimulationMode
    ): AiExplanationProvider {
        val baseUrl = BuildConfig.AI_PROXY_BASE_URL.trim()
        if (baseUrl.isNotBlank()) {
            return RemoteAiExplanationProvider(
                proxyBaseUrl = baseUrl,
                installTokenStore = installTokenStore
            )
        }
        return if (debugPreviewModeProvider() != DebugPreviewSimulationMode.DISABLED) {
            PreviewAiExplanationProvider(modeProvider = debugPreviewModeProvider)
        } else {
            RemoteAiExplanationProvider(
                proxyBaseUrl = "",
                installTokenStore = installTokenStore
            )
        }
    }
}
