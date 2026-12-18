package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AppLanguage
import com.example.domain.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "safelink_user_preferences"
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val languageFlow: Flow<AppLanguage> = context.userPrefsDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE])
    }

    val themeModeFlow: Flow<AppThemeMode> = context.userPrefsDataStore.data.map { prefs ->
        AppThemeMode.fromKey(prefs[Keys.THEME_MODE])
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
        }
    }

    suspend fun setThemeMode(themeMode: AppThemeMode) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.storageKey
        }
    }
}
