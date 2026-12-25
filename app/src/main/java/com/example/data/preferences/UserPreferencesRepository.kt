package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AiQuotaCache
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
        val AI_REMAINING_QUOTA = intPreferencesKey("ai_remaining_quota")
        val AI_RESET_AT = stringPreferencesKey("ai_reset_at")
    }

    val languageFlow: Flow<AppLanguage> = context.userPrefsDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE])
    }

    val themeModeFlow: Flow<AppThemeMode> = context.userPrefsDataStore.data.map { prefs ->
        AppThemeMode.fromKey(prefs[Keys.THEME_MODE])
    }

    val quotaCacheFlow: Flow<AiQuotaCache> = context.userPrefsDataStore.data.map { prefs ->
        val remaining = (prefs[Keys.AI_REMAINING_QUOTA] ?: AiQuotaCache.DEFAULT_MONTHLY_LIMIT)
            .coerceIn(0, AiQuotaCache.DEFAULT_MONTHLY_LIMIT)
        val resetAt = prefs[Keys.AI_RESET_AT].orEmpty()
        AiQuotaCache(
            remainingQuota = remaining,
            monthlyLimit = AiQuotaCache.DEFAULT_MONTHLY_LIMIT,
            resetAt = resetAt
        )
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

    /**
     * Updates cached monthly quota strictly from verified server responses.
     */
    suspend fun updateQuotaFromServer(remainingQuota: Int, resetAt: String) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.AI_REMAINING_QUOTA] = remainingQuota.coerceIn(0, AiQuotaCache.DEFAULT_MONTHLY_LIMIT)
            if (resetAt.isNotBlank()) {
                prefs[Keys.AI_RESET_AT] = resetAt.take(40)
            }
        }
    }
}
