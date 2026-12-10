package com.example.core.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sfPrefsDataStore by preferencesDataStore(name = "sf_editor_prefs")

data class AppSettingsState(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val defaultScanFilter: String = "ENHANCED",
    val isPinLockEnabled: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    val isAiFeatureEnabled: Boolean = false,
    val aiConsentAccepted: Boolean = false,
    val isGridView: Boolean = false
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_SCAN_FILTER = stringPreferencesKey("default_scan_filter")
        val PIN_LOCK_ENABLED = booleanPreferencesKey("pin_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val AI_CONSENT_ACCEPTED = booleanPreferencesKey("ai_consent_accepted")
        val GRID_VIEW = booleanPreferencesKey("grid_view")
    }

    val settingsFlow: Flow<AppSettingsState> = context.sfPrefsDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.LIGHT)
        AppSettingsState(
            themeMode = themeMode,
            defaultScanFilter = prefs[Keys.DEFAULT_SCAN_FILTER] ?: "ENHANCED",
            isPinLockEnabled = prefs[Keys.PIN_LOCK_ENABLED] ?: false,
            isBiometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            isAiFeatureEnabled = prefs[Keys.AI_ENABLED] ?: false,
            aiConsentAccepted = prefs[Keys.AI_CONSENT_ACCEPTED] ?: false,
            isGridView = prefs[Keys.GRID_VIEW] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.sfPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultScanFilter(filter: String) {
        context.sfPrefsDataStore.edit { it[Keys.DEFAULT_SCAN_FILTER] = filter }
    }

    suspend fun setPinLockEnabled(enabled: Boolean) {
        context.sfPrefsDataStore.edit { it[Keys.PIN_LOCK_ENABLED] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.sfPrefsDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setAiEnabled(enabled: Boolean, consentAccepted: Boolean? = null) {
        context.sfPrefsDataStore.edit { prefs ->
            prefs[Keys.AI_ENABLED] = enabled
            if (consentAccepted != null) {
                prefs[Keys.AI_CONSENT_ACCEPTED] = consentAccepted
            }
        }
    }

    suspend fun setGridView(grid: Boolean) {
        context.sfPrefsDataStore.edit { it[Keys.GRID_VIEW] = grid }
    }
}
