package com.example.core.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sfPrefsDataStore by preferencesDataStore(name = "sf_editor_prefs")

enum class DefaultSaveLocation(val label: String, val subtitle: String) {
    INTERNAL("App Storage", "Private app Documents folder"),
    DOWNLOADS("Downloads/SF PDF Tools", "Public device Downloads folder"),
    SD_CARD("SD Card / External", "Removable or external app storage")
}

enum class CompressionLevelPref(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High")
}

data class AppSettingsState(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val defaultScanFilter: String = "ENHANCED",
    val isPinLockEnabled: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    val isAiFeatureEnabled: Boolean = false,
    val aiConsentAccepted: Boolean = false,
    val isGridView: Boolean = false,
    // Phase 3 Workflow, Security, Storage & Localization Preferences
    val defaultSaveLocation: DefaultSaveLocation = DefaultSaveLocation.DOWNLOADS,
    val defaultExportFormat: String = "PDF",
    val defaultCompressionLevel: CompressionLevelPref = CompressionLevelPref.MEDIUM,
    val isAutoSaveEnabled: Boolean = true,
    val vaultLockTimeoutMinutes: Int = 1, // 0 = Immediate, 1, 5, 15, -1 = Never
    val appLanguage: String = "en", // "en" or "hi"
    val fileNamingPattern: String = "{Type}_{Date}_{Time}"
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
        val DEFAULT_SAVE_LOCATION = stringPreferencesKey("default_save_location")
        val DEFAULT_EXPORT_FORMAT = stringPreferencesKey("default_export_format")
        val DEFAULT_COMPRESSION_LEVEL = stringPreferencesKey("default_compression_level")
        val AUTO_SAVE_ENABLED = booleanPreferencesKey("auto_save_enabled")
        val VAULT_LOCK_TIMEOUT_MIN = intPreferencesKey("vault_lock_timeout_min")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val FILE_NAMING_PATTERN = stringPreferencesKey("file_naming_pattern")
    }

    val settingsFlow: Flow<AppSettingsState> = context.sfPrefsDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.LIGHT)
        val saveLocStr = prefs[Keys.DEFAULT_SAVE_LOCATION] ?: DefaultSaveLocation.DOWNLOADS.name
        val saveLocation = runCatching { DefaultSaveLocation.valueOf(saveLocStr) }
            .getOrDefault(DefaultSaveLocation.DOWNLOADS)
        val compStr = prefs[Keys.DEFAULT_COMPRESSION_LEVEL] ?: CompressionLevelPref.MEDIUM.name
        val compLevel = runCatching { CompressionLevelPref.valueOf(compStr) }
            .getOrDefault(CompressionLevelPref.MEDIUM)
        val expFmt = prefs[Keys.DEFAULT_EXPORT_FORMAT]?.uppercase()
            ?.takeIf { it in setOf("PDF", "JPG", "PNG") } ?: "PDF"
        val lang = prefs[Keys.APP_LANGUAGE]?.lowercase()
            ?.takeIf { it in setOf("en", "hi") } ?: "en"

        AppSettingsState(
            themeMode = themeMode,
            defaultScanFilter = prefs[Keys.DEFAULT_SCAN_FILTER] ?: "ENHANCED",
            isPinLockEnabled = prefs[Keys.PIN_LOCK_ENABLED] ?: false,
            isBiometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            isAiFeatureEnabled = prefs[Keys.AI_ENABLED] ?: false,
            aiConsentAccepted = prefs[Keys.AI_CONSENT_ACCEPTED] ?: false,
            isGridView = prefs[Keys.GRID_VIEW] ?: false,
            defaultSaveLocation = saveLocation,
            defaultExportFormat = expFmt,
            defaultCompressionLevel = compLevel,
            isAutoSaveEnabled = prefs[Keys.AUTO_SAVE_ENABLED] ?: true,
            vaultLockTimeoutMinutes = prefs[Keys.VAULT_LOCK_TIMEOUT_MIN] ?: 1,
            appLanguage = lang,
            fileNamingPattern = prefs[Keys.FILE_NAMING_PATTERN]
                ?.takeIf { it.isNotBlank() } ?: "{Type}_{Date}_{Time}"
        )
    }

    suspend fun getCurrentSettings(): AppSettingsState = settingsFlow.first()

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

    suspend fun setDefaultSaveLocation(location: DefaultSaveLocation) {
        context.sfPrefsDataStore.edit { it[Keys.DEFAULT_SAVE_LOCATION] = location.name }
    }

    suspend fun setDefaultExportFormat(format: String) {
        val normalized = format.uppercase().takeIf { it in setOf("PDF", "JPG", "PNG") } ?: "PDF"
        context.sfPrefsDataStore.edit { it[Keys.DEFAULT_EXPORT_FORMAT] = normalized }
    }

    suspend fun setDefaultCompressionLevel(level: CompressionLevelPref) {
        context.sfPrefsDataStore.edit { it[Keys.DEFAULT_COMPRESSION_LEVEL] = level.name }
    }

    suspend fun setAutoSaveEnabled(enabled: Boolean) {
        context.sfPrefsDataStore.edit { it[Keys.AUTO_SAVE_ENABLED] = enabled }
    }

    suspend fun setVaultLockTimeoutMinutes(minutes: Int) {
        context.sfPrefsDataStore.edit { it[Keys.VAULT_LOCK_TIMEOUT_MIN] = minutes }
    }

    suspend fun setAppLanguage(langCode: String) {
        val clean = if (langCode.equals("hi", true)) "hi" else "en"
        context.sfPrefsDataStore.edit { it[Keys.APP_LANGUAGE] = clean }
    }

    suspend fun setFileNamingPattern(pattern: String) {
        val clean = pattern.trim().ifBlank { "{Type}_{Date}_{Time}" }
        context.sfPrefsDataStore.edit { it[Keys.FILE_NAMING_PATTERN] = clean }
    }
}
