package com.example.data.remote

import com.example.BuildConfig
import com.example.data.preferences.InstallTokenStore
import com.example.domain.AiExplanationProvider

enum class DebugPreviewSimulationMode {
    DISABLED,
    SUCCESS,
    QUOTA_EXHAUSTED
}

object AiProviderFactory {
    val isDebugPreviewSimulationAvailable: Boolean = false

    fun create(
        installTokenStore: InstallTokenStore,
        @Suppress("UNUSED_PARAMETER")
        debugPreviewModeProvider: () -> DebugPreviewSimulationMode
    ): AiExplanationProvider {
        return RemoteAiExplanationProvider(
            proxyBaseUrl = BuildConfig.AI_PROXY_BASE_URL,
            installTokenStore = installTokenStore
        )
    }
}
