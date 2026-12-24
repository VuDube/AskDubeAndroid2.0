package com.askdube.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.askDubeDataStore: DataStore<Preferences> by preferencesDataStore(name = "askdube_preferences")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val practitionerName: String = "Practitioner",
    val activeMatterId: String? = null,
    val biometricLockEnabled: Boolean = false,
    val lockTimeoutMinutes: Int = 5,
    val lastBackgroundedAtMs: Long = 0L,
    val onlineResearchEnabled: Boolean = false,
    val offlineOnlyMode: Boolean = false,
    val researchGatewayUrl: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val reducedMotion: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val fontScaleMultiplier: Float = 1.0f,
    val preferredExportFormat: String = "PDF",
    val recoveryConfigured: Boolean = false,
    val modelInstalled: Boolean = false,
    val modelLoaded: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PRACTITIONER_NAME = stringPreferencesKey("practitioner_name")
        val ACTIVE_MATTER_ID = stringPreferencesKey("active_matter_id")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val LOCK_TIMEOUT_MINUTES = intPreferencesKey("lock_timeout_minutes")
        val LAST_BACKGROUNDED_AT_MS = longPreferencesKey("last_backgrounded_at_ms")
        val ONLINE_RESEARCH_ENABLED = booleanPreferencesKey("online_research_enabled")
        val OFFLINE_ONLY_MODE = booleanPreferencesKey("offline_only_mode")
        val RESEARCH_GATEWAY_URL = stringPreferencesKey("research_gateway_url")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val FONT_SCALE_MULTIPLIER = floatPreferencesKey("font_scale_multiplier")
        val PREFERRED_EXPORT_FORMAT = stringPreferencesKey("preferred_export_format")
        val RECOVERY_CONFIGURED = booleanPreferencesKey("recovery_configured")
        val MODEL_INSTALLED = booleanPreferencesKey("model_installed")
        val MODEL_LOADED = booleanPreferencesKey("model_loaded")
    }

    val preferences: Flow<UserPreferences> = context.askDubeDataStore.data.map { prefs ->
        UserPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            practitionerName = prefs[Keys.PRACTITIONER_NAME] ?: "Practitioner",
            activeMatterId = prefs[Keys.ACTIVE_MATTER_ID]?.takeIf { it.isNotBlank() },
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
            lockTimeoutMinutes = prefs[Keys.LOCK_TIMEOUT_MINUTES] ?: 5,
            lastBackgroundedAtMs = prefs[Keys.LAST_BACKGROUNDED_AT_MS] ?: 0L,
            onlineResearchEnabled = prefs[Keys.ONLINE_RESEARCH_ENABLED] ?: false,
            offlineOnlyMode = prefs[Keys.OFFLINE_ONLY_MODE] ?: false,
            researchGatewayUrl = prefs[Keys.RESEARCH_GATEWAY_URL] ?: "",
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            fontScaleMultiplier = prefs[Keys.FONT_SCALE_MULTIPLIER] ?: 1.0f,
            preferredExportFormat = prefs[Keys.PREFERRED_EXPORT_FORMAT] ?: "PDF",
            recoveryConfigured = prefs[Keys.RECOVERY_CONFIGURED] ?: false,
            modelInstalled = prefs[Keys.MODEL_INSTALLED] ?: false,
            modelLoaded = prefs[Keys.MODEL_LOADED] ?: false
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.askDubeDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setPractitionerName(name: String) {
        context.askDubeDataStore.edit { it[Keys.PRACTITIONER_NAME] = name.trim().ifEmpty { "Practitioner" } }
    }

    suspend fun setActiveMatterId(matterId: String?) {
        context.askDubeDataStore.edit {
            if (matterId == null) it.remove(Keys.ACTIVE_MATTER_ID)
            else it[Keys.ACTIVE_MATTER_ID] = matterId
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.askDubeDataStore.edit { it[Keys.BIOMETRIC_LOCK_ENABLED] = enabled }
    }

    suspend fun setLockTimeoutMinutes(minutes: Int) {
        context.askDubeDataStore.edit { it[Keys.LOCK_TIMEOUT_MINUTES] = minutes.coerceIn(0, 60) }
    }

    suspend fun setLastBackgroundedAtMs(timestampMs: Long) {
        context.askDubeDataStore.edit { it[Keys.LAST_BACKGROUNDED_AT_MS] = timestampMs }
    }

    suspend fun setOnlineResearchEnabled(enabled: Boolean) {
        context.askDubeDataStore.edit { it[Keys.ONLINE_RESEARCH_ENABLED] = enabled }
    }

    suspend fun setOfflineOnlyMode(enabled: Boolean) {
        context.askDubeDataStore.edit { it[Keys.OFFLINE_ONLY_MODE] = enabled }
    }

    /** Reads the persisted setting at the point of use; callers must not rely on stale UI state. */
    suspend fun isOfflineOnlyModeEnabled(): Boolean =
        context.askDubeDataStore.data.first()[Keys.OFFLINE_ONLY_MODE] ?: false

    suspend fun setResearchGatewayUrl(url: String) {
        context.askDubeDataStore.edit { it[Keys.RESEARCH_GATEWAY_URL] = url.trim() }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.askDubeDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.askDubeDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.askDubeDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setFontScaleMultiplier(scale: Float) {
        context.askDubeDataStore.edit { it[Keys.FONT_SCALE_MULTIPLIER] = scale.coerceIn(0.85f, 1.4f) }
    }

    suspend fun setPreferredExportFormat(format: String) {
        context.askDubeDataStore.edit { it[Keys.PREFERRED_EXPORT_FORMAT] = format }
    }

    suspend fun setRecoveryConfigured(configured: Boolean) {
        context.askDubeDataStore.edit { it[Keys.RECOVERY_CONFIGURED] = configured }
    }

    suspend fun setModelState(installed: Boolean, loaded: Boolean) {
        context.askDubeDataStore.edit {
            it[Keys.MODEL_INSTALLED] = installed
            it[Keys.MODEL_LOADED] = loaded
        }
    }
}
