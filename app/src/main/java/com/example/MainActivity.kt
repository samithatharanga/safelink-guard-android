package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.SafeLinkDatabase
import com.example.data.preferences.EncryptedInstallTokenStore
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScanHistoryRepository
import com.example.domain.AppThemeMode
import com.example.ui.SafeLinkApp
import com.example.ui.localization.ProvideLocalizedResources
import com.example.ui.theme.SafeLinkGuardTheme
import com.example.viewmodel.SafeLinkViewModel
import com.example.viewmodel.SafeLinkViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val preferencesRepository = UserPreferencesRepository(applicationContext)
        val installTokenStore = EncryptedInstallTokenStore(applicationContext)
        val database = SafeLinkDatabase.getInstance(applicationContext)
        val historyRepository = ScanHistoryRepository(database.scanHistoryDao())
        val viewModelFactory = SafeLinkViewModelFactory(
            preferencesRepository = preferencesRepository,
            historyRepository = historyRepository,
            installTokenStore = installTokenStore
        )

        setContent {
            val viewModel: SafeLinkViewModel = viewModel(factory = viewModelFactory)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val isDark = when (uiState.themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as? Activity)?.window ?: return@SideEffect
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !isDark
                    controller.isAppearanceLightNavigationBars = !isDark
                }
            }

            ProvideLocalizedResources(language = uiState.language) {
                SafeLinkGuardTheme(
                    themeMode = uiState.themeMode,
                    language = uiState.language
                ) {
                    SafeLinkApp(
                        uiState = uiState,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}
