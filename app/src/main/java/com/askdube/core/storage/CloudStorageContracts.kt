package com.askdube.core.storage

/**
 * Provider-neutral contracts for the hybrid cloud-storage layer.
 * The store boundary accepts encrypted envelopes only.
 */
enum class CloudStorageProviderId(val wireValue: String) {
    ANDROID_SAF("android_saf"),
    GOOGLE_DRIVE("google_drive"),
    MICROSOFT_ONEDRIVE("onedrive"),
    MICROSOFT_SHAREPOINT("sharepoint"),
    DROPBOX("dropbox")
}

enum class CloudConnectionState {
    NOT_CONFIGURED, CONNECTING, CONNECTED, OFFLINE, REQUIRES_ATTENTION, DISCONNECTED
}

data class CloudAccountDescriptor(
    val providerId: CloudStorageProviderId,
    val accountId: String,
    val displayName: String,
    val email: String? = null,
    val connectedAtEpochMillis: Long,
    val lastVerifiedAtEpochMillis: Long? = null,
    val state: CloudConnectionState
)

data class EncryptedCloudObject(
    val objectId: String,
    val opaqueName: String,
    val sizeBytes: Long,
    /** Null when the provider listing does not supply a verified content digest. */
    val sha256: String?,
    val modifiedAtEpochMillis: Long?,
    val encryptedEnvelope: Boolean = true
)

data class CloudStorageCapabilities(
    val list: Boolean,
    val createFolder: Boolean,
    val upload: Boolean,
    val download: Boolean,
    val delete: Boolean,
    val resumableUpload: Boolean,
    val changeFeed: Boolean,
    val accountLevelAccess: Boolean
)

/**
 * Low-level encrypted-object store. Implementations must never receive plaintext
 * legal-document bytes or vault keys.
 */
interface EncryptedCloudObjectStore {
    val providerId: CloudStorageProviderId
    suspend fun verifyConnection(): Result<CloudAccountDescriptor>
    suspend fun capabilities(): CloudStorageCapabilities
    suspend fun listEncryptedObjects(): Result<List<EncryptedCloudObject>>
    suspend fun uploadEncryptedObject(opaqueName: String, envelopeBytes: ByteArray): Result<EncryptedCloudObject>
    suspend fun downloadEncryptedObject(objectId: String): Result<ByteArray>
    suspend fun deleteEncryptedObject(objectId: String): Result<Unit>
}
