package com.askdube.core.common

/**
 * Explicit application error taxonomy per AGENTS.md §60.
 * Never displays raw stack traces or confidential document excerpts to ordinary users.
 */
sealed class AppError(
    val code: String,
    val userMessage: String,
    val recoverable: Boolean = true,
    cause: Throwable? = null
) : Exception(userMessage, cause) {

    class NetworkUnavailable(
        message: String = "Network is unavailable. AskDube continues in offline local mode."
    ) : AppError("NETWORK_UNAVAILABLE", message, recoverable = true)

    class AuthenticationRequired(
        message: String = "Account or provider authentication is required."
    ) : AppError("AUTHENTICATION_REQUIRED", message, recoverable = true)

    class PermissionDenied(
        message: String = "Permission was denied or revoked by the system."
    ) : AppError("PERMISSION_DENIED", message, recoverable = true)

    class ProviderUnavailable(
        provider: String,
        detail: String = "Service did not respond."
    ) : AppError("PROVIDER_UNAVAILABLE", "$provider unavailable: $detail", recoverable = true)

    class RateLimited(
        message: String = "Provider rate limit reached. Retry after backoff."
    ) : AppError("RATE_LIMITED", message, recoverable = true)

    class InvalidFile(
        message: String = "The selected file could not be read or appears malformed."
    ) : AppError("INVALID_FILE", message, recoverable = false)

    class UnsupportedFormat(
        format: String
    ) : AppError(
        "UNSUPPORTED_FORMAT",
        "Format '.$format' is not supported by a validated native extractor.",
        recoverable = false
    )

    class ExtractionFailed(
        detail: String,
        cause: Throwable? = null
    ) : AppError("EXTRACTION_FAILED", "Text extraction failed: $detail", recoverable = true, cause = cause)

    class OcrUnavailable(
        message: String = "Scanned PDF or image requires on-device OCR. No offline OCR binary is currently installed."
    ) : AppError("OCR_UNAVAILABLE", message, recoverable = true)

    class ModelUnavailable(
        message: String = "On-device generative model artifact is not installed."
    ) : AppError("MODEL_UNAVAILABLE", message, recoverable = true)

    class ModelInitialisationFailed(
        detail: String,
        cause: Throwable? = null
    ) : AppError("MODEL_INIT_FAILED", "Model initialisation failed: $detail", recoverable = true, cause = cause)

    class InsufficientMemory(
        message: String = "Insufficient free physical RAM to load the generative model safely."
    ) : AppError("INSUFFICIENT_MEMORY", message, recoverable = true)

    class InsufficientStorage(
        requiredBytes: Long,
        availableBytes: Long
    ) : AppError(
        "INSUFFICIENT_STORAGE",
        "Insufficient free storage: need ${DateTimeUtils.formatBytes(requiredBytes)}, have ${DateTimeUtils.formatBytes(availableBytes)}.",
        recoverable = true
    )

    class EncryptionFailed(
        detail: String = "Local encryption operation failed.",
        cause: Throwable? = null
    ) : AppError("ENCRYPTION_FAILED", detail, recoverable = false, cause = cause)

    class DecryptionFailed(
        detail: String = "Local decryption failed or Keystore key was invalidated.",
        cause: Throwable? = null
    ) : AppError("DECRYPTION_FAILED", detail, recoverable = false, cause = cause)

    class IntegrityCheckFailed(
        expectedPrefix: String,
        actualPrefix: String
    ) : AppError(
        "INTEGRITY_CHECK_FAILED",
        "SHA-256 verification failed (expected ${expectedPrefix.take(12)}, got ${actualPrefix.take(12)}).",
        recoverable = false
    )

    class SyncConflict(
        fileName: String
    ) : AppError(
        "SYNC_CONFLICT",
        "Sync conflict detected for '$fileName'. Both local and remote versions have been preserved for review.",
        recoverable = true
    )

    class DatabaseError(
        detail: String,
        cause: Throwable? = null
    ) : AppError("DATABASE_ERROR", "Local database operation failed: $detail", recoverable = false, cause = cause)

    class CitationVerificationFailed(
        detail: String
    ) : AppError("CITATION_VERIFICATION_FAILED", detail, recoverable = true)

    class InvalidGeneratedOutput(
        detail: String
    ) : AppError("INVALID_GENERATED_OUTPUT", detail, recoverable = true)
}
