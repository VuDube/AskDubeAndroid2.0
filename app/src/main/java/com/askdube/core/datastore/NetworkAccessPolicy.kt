package com.askdube.core.datastore

/**
 * Central fail-closed decision point for operations that may use the network.
 *
 * This policy only enforces the user's global Offline-only switch. Feature-specific
 * consent (for example, Online Research enabled) must still be checked separately.
 * Biometrics and provider OAuth are independent controls and are not replaced here.
 */
class NetworkAccessPolicy(
    private val preferencesRepository: UserPreferencesRepository
) {
    suspend fun isNetworkAllowed(): Boolean =
        !preferencesRepository.isOfflineOnlyModeEnabled()

    companion object {
        /** Pure decision function used by unit tests and policy documentation. */
        fun allowsNetwork(offlineOnlyMode: Boolean): Boolean = !offlineOnlyMode
    }
}
