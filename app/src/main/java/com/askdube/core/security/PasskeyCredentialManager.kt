package com.askdube.core.security

import android.app.Activity
import android.os.Build
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.NoCredentialException
import com.askdube.core.datastore.NetworkAccessPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

enum class PasskeyBackendState {
    BACKEND_NOT_CONFIGURED,
    VERIFICATION_UNAVAILABLE,
    READY_FOR_REGISTRATION,
    REGISTERED
}

data class PasskeyRegistrationOutcome(
    val credentialId: String,
    val rpId: String,
    val attestationJson: String
)

/**
 * Integrates Jetpack Credential Manager for WebAuthn passkeys.
 * Per AGENTS.md §32, never claims passkeys are active without a configured
 * server-side relying party generating & verifying challenges.
 */
object PasskeyCredentialManager {

    fun inspectBackendState(gatewayBaseUrl: String, hasRegisteredPasskey: Boolean): PasskeyBackendState {
        if (gatewayBaseUrl.isBlank()) return PasskeyBackendState.BACKEND_NOT_CONFIGURED
        // A configured URL is not proof that a WebAuthn relying party can verify credentials.
        // The current gateway intentionally fails closed, so local credential records are not trusted.
        return PasskeyBackendState.VERIFICATION_UNAVAILABLE
    }

    suspend fun registerPasskey(
        activity: Activity,
        gatewayBaseUrl: String,
        practitionerDisplayName: String,
        networkAccessPolicy: NetworkAccessPolicy? = null
    ): Result<PasskeyRegistrationOutcome> = runCatching {
        require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            "Android 9 (API 28) or later is required for passkey registration."
        }
        require(networkAccessPolicy?.isNetworkAllowed() == true) {
            "Passkey network access is disabled by Offline-only mode or the network policy is unavailable."
        }
        require(gatewayBaseUrl.startsWith("https://")) {
            "A valid HTTPS relying-party gateway URL must be configured in Settings before passkey registration."
        }
        val challengeEnvelope = fetchChallenge(
            endpoint = "${gatewayBaseUrl.trimEnd('/')}/v1/auth/passkeys/register/challenge",
            payload = JSONObject().put("displayName", practitionerDisplayName).toString()
        )
        val envJson = JSONObject(challengeEnvelope)
        val optionsObj = envJson.optJSONObject("publicKeyCredentialCreationOptions") ?: envJson
        val challengeOptionsJson = optionsObj.toString()
        val rpId = optionsObj.optJSONObject("rp")?.optString("id").orEmpty()
        require(rpId.isNotBlank()) { "Server did not return a valid WebAuthn Relying Party ID." }

        val manager = CredentialManager.create(activity)
        val request = CreatePublicKeyCredentialRequest(requestJson = challengeOptionsJson)
        val response = manager.createCredential(activity, request) as CreatePublicKeyCredentialResponse

        require(networkAccessPolicy?.isNetworkAllowed() == true) {
            "Passkey network access was disabled before registration verification."
        }
        val verifyResult = postVerification(
            endpoint = "${gatewayBaseUrl.trimEnd('/')}/v1/auth/passkeys/register/verify",
            payload = JSONObject()
                .put("credentialJson", response.registrationResponseJson)
                .toString()
        )
        val verification = JSONObject(verifyResult)
        if (!verification.optBoolean("ok", false) || !verification.optBoolean("verified", false)) {
            error(
                verification.optString(
                    "error",
                    "The relying-party server did not cryptographically verify this passkey registration."
                )
            )
        }
        val credentialId = verification.optString("credentialId")
        require(credentialId.isNotBlank()) {
            "The relying-party server did not return a persisted credential identifier."
        }

        PasskeyRegistrationOutcome(
            credentialId = credentialId,
            rpId = rpId,
            attestationJson = response.registrationResponseJson
        )
    }

    suspend fun authenticateWithPasskey(
        activity: Activity,
        gatewayBaseUrl: String,
        networkAccessPolicy: NetworkAccessPolicy? = null
    ): Result<String> = runCatching {
        require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            "Android 9 (API 28) or later is required for passkey sign-in."
        }
        require(networkAccessPolicy?.isNetworkAllowed() == true) {
            "Passkey network access is disabled by Offline-only mode or the network policy is unavailable."
        }
        require(gatewayBaseUrl.startsWith("https://")) {
            "A valid HTTPS relying-party gateway URL must be configured before passkey sign-in."
        }
        val requestEnvelope = fetchChallenge(
            endpoint = "${gatewayBaseUrl.trimEnd('/')}/v1/auth/passkeys/login/challenge",
            payload = "{}"
        )
        val envJson = JSONObject(requestEnvelope)
        val requestOptionsJson = (envJson.optJSONObject("publicKeyCredentialRequestOptions") ?: envJson).toString()
        val manager = CredentialManager.create(activity)
        val getReq = GetCredentialRequest(
            listOf(GetPublicKeyCredentialOption(requestJson = requestOptionsJson))
        )
        val result = try {
            manager.getCredential(activity, getReq)
        } catch (noCredential: NoCredentialException) {
            throw IllegalStateException(
                "No passkey is available for this relying party on this device.",
                noCredential
            )
        }
        val credential = result.credential as? PublicKeyCredential
            ?: error("Credential Manager did not return a PublicKeyCredential.")

        require(networkAccessPolicy?.isNetworkAllowed() == true) {
            "Passkey network access was disabled before sign-in verification."
        }
        val verifyBody = postVerification(
            endpoint = "${gatewayBaseUrl.trimEnd('/')}/v1/auth/passkeys/login/verify",
            payload = JSONObject()
                .put("credentialJson", credential.authenticationResponseJson)
                .toString()
        )
        val verifyObj = JSONObject(verifyBody)
        if (!verifyObj.optBoolean("ok", false) || !verifyObj.optBoolean("verified", false)) {
            error(
                verifyObj.optString(
                    "error",
                    "The relying-party server did not cryptographically verify this passkey assertion."
                )
            )
        }
        verifyObj.optString("credentialId").also { id ->
            require(id.isNotBlank()) {
                "The relying-party server did not return a verified credential identifier."
            }
        }
    }

    private suspend fun fetchChallenge(endpoint: String, payload: String): String = withContext(Dispatchers.IO) {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 8000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val body = if (code in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else {
            val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            error("Gateway HTTP $code: ${err.take(200)}")
        }
        conn.disconnect()
        body
    }

    private suspend fun postVerification(endpoint: String, payload: String): String = fetchChallenge(endpoint, payload)
}
