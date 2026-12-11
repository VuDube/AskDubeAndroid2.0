package com.askdube.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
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
    val onlineResearchEnabled: Boolean = false,
    val offlineOnlyMode: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val reducedMotion: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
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
        val ONLINE_RESEARCH_ENABLED = booleanPreferencesKey("online_research_enabled")
        val OFFLINE_ONLY_MODE = booleanPreferencesKey("offline_only_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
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
            onlineResearchEnabled = prefs[Keys.ONLINE_RESEARCH_ENABLED] ?: false,
            offlineOnlyMode = prefs[Keys.OFFLINE_ONLY_MODE] ?: false,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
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
        context.askDubeDataStore.edit { it[Keys.LOCK_TIMEOUT_MINUTES] = minutes }
    }

    suspend fun setOnlineResearchEnabled(enabled: Boolean) {
        context.askDubeDataStore.edit { it[Keys.ONLINE_RESEARCH_ENABLED] = enabled }
    }

    suspend fun setOfflineOnlyMode(enabled: Boolean) {
        context.askDubeDataStore.edit { it[Keys.OFFLINE_ONLY_MODE] = enabled }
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
