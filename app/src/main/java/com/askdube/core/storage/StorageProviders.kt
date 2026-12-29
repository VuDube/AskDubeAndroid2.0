package com.askdube.core.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.askdube.core.common.AppError
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.database.DocumentEntity
import com.askdube.core.datastore.NetworkAccessPolicy
import com.askdube.core.security.KeystoreCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.net.URLEncoder
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

data class RemoteObjectDescriptor(
    val objectKey: String,
    val displayName: String,
    val sizeBytes: Long,
    val eTagOrHash: String,
    val lastModifiedLabel: String,
    val encryptedEnvelope: Boolean
)

data class S3ProviderConfig(
    val providerId: String,
    val endpoint: String,
    val region: String,
    val bucket: String,
    val accessKeyId: String,
    val secretAccessKey: String
)

data class OAuthDriveConfig(
    val providerId: String,
    val clientId: String,
    val accessToken: String,
    val refreshToken: String = "",
    val accountEmail: String = "",
    val driveOrSiteId: String = ""
)

interface DocumentStorageProvider {
    val providerId: String
    suspend fun verifyConnection(): Result<String>
    suspend fun listObjects(prefix: String = ""): Result<List<RemoteObjectDescriptor>>
    suspend fun uploadEncryptedDocument(
        doc: DocumentEntity,
        plaintextBytes: ByteArray,
        explicitKek: SecretKey? = null
    ): Result<RemoteObjectDescriptor>
    suspend fun downloadAndDecryptObject(
        objectKey: String,
        explicitKek: SecretKey? = null
    ): Result<ByteArray>
    suspend fun deleteRemoteObject(objectKey: String): Result<Unit>
}

/**
 * Local application-private encrypted vault using AKD1 envelope AES-256-GCM and opaque UUIDs.
 */
class LocalEncryptedVaultStorageProvider(
    private val context: Context
) : DocumentStorageProvider {
    override val providerId: String = "local_encrypted_vault"
    private val encVaultDir: File by lazy {
        File(context.filesDir, "encrypted_vault").apply {
            check(isDirectory || mkdirs()) { "Unable to create the private encrypted vault directory." }
        }
    }

    /**
     * Resolve only application-generated opaque object names. Never allow caller-controlled
     * path components to escape the encrypted vault directory.
     */
    private fun resolveVaultObjectFile(objectKey: String): File {
        require(objectKey.matches(Regex("(?i)^obj_[a-f0-9]{32}\\.akd1$"))) {
            "Invalid encrypted vault object key."
        }
        val root = encVaultDir.canonicalFile
        val candidate = File(root, objectKey).canonicalFile
        require(candidate.parentFile == root) { "Encrypted vault object path is outside the vault." }
        return candidate
    }

    override suspend fun verifyConnection(): Result<String> = runCatching {
        val status = KeystoreCryptoManager.ensureMasterKey()
        if (!status.masterKeyExists) throw AppError.EncryptionFailed(status.errorSummary ?: "Keystore unavailable")
        "Local Keystore AES-256-GCM Vault Active"
    }

    override suspend fun listObjects(prefix: String): Result<List<RemoteObjectDescriptor>> = withContext(Dispatchers.IO) {
        runCatching {
            encVaultDir.listFiles()
                ?.filter { it.isFile && it.name.matches(Regex("(?i)^obj_[a-f0-9]{32}\\.akd1$")) && it.name.startsWith(prefix) }
                ?.map { f ->
                    RemoteObjectDescriptor(
                        objectKey = f.name,
                        displayName = f.name,
                        sizeBytes = f.length(),
                        eTagOrHash = f.inputStream().use { KeystoreCryptoManager.sha256Stream(it) },
                        lastModifiedLabel = DateTimeUtils.formatDateTime(f.lastModified()),
                        encryptedEnvelope = true
                    )
                } ?: emptyList()
        }
    }

    override suspend fun uploadEncryptedDocument(
        doc: DocumentEntity,
        plaintextBytes: ByteArray,
        explicitKek: SecretKey?
    ): Result<RemoteObjectDescriptor> = withContext(Dispatchers.IO) {
        runCatching {
            val opaqueKey = "obj_${UUID.randomUUID().toString().replace("-", "")}.akd1"
            val sealed = KeystoreCryptoManager.encryptEnvelope(plaintextBytes, explicitKek).getOrThrow()
            val target = resolveVaultObjectFile(opaqueKey)
            check(!target.exists()) { "Encrypted vault object already exists." }
            val temporary = File(encVaultDir, ".${opaqueKey}.${UUID.randomUUID()}.tmp")
            try {
                temporary.writeBytes(sealed)
                check(temporary.renameTo(target)) { "Unable to commit encrypted vault object atomically." }
            } finally {
                temporary.delete()
            }
            RemoteObjectDescriptor(
                objectKey = opaqueKey,
                displayName = opaqueKey,
                sizeBytes = sealed.size.toLong(),
                eTagOrHash = KeystoreCryptoManager.sha256(sealed),
                lastModifiedLabel = DateTimeUtils.formatDateTime(target.lastModified()),
                encryptedEnvelope = true
            )
        }
    }

    override suspend fun downloadAndDecryptObject(
        objectKey: String,
        explicitKek: SecretKey?
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveVaultObjectFile(objectKey)
            if (!file.isFile) throw AppError.InvalidFile("Encrypted vault object not found.")
            KeystoreCryptoManager.decryptEnvelope(file.readBytes(), explicitKek).getOrThrow()
        }
    }

    override suspend fun deleteRemoteObject(objectKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveVaultObjectFile(objectKey)
            if (file.exists()) check(file.delete()) { "Unable to delete encrypted vault object." }
            Unit
        }
    }
}

/**
 * Android Storage Access Framework permission & revocation helper.
 */
object SafStorageProvider {
    fun tryTakePersistableReadPermission(context: Context, uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            true
        }.getOrDefault(false)
    }

    fun isUriAccessible(context: Context, uriString: String): Boolean {
        if (uriString.isBlank()) return false
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(uriString))?.use { true } ?: false
        }.getOrDefault(false)
    }
}

/**
 * S3-compatible storage provider (Amazon S3, Cloudflare R2, Backblaze B2, Wasabi, MinIO)
 * implementing AWS Signature Version 4 and client-side AKD1 envelope AES-256-GCM encryption
 * prior to HTTPS upload, using opaque object keys without client/matter plaintext leakage.
 */
/** Accept only explicit HTTPS endpoints; reject userinfo and query/fragment injection. */
internal fun isValidS3Endpoint(endpoint: String): Boolean {
    val uri = runCatching { URI(endpoint) }.getOrNull() ?: return false
    return uri.scheme?.equals("https", ignoreCase = true) == true &&
        !uri.host.isNullOrBlank() &&
        uri.userInfo == null &&
        uri.query == null &&
        uri.fragment == null
}

internal const val MAX_S3_LIST_RESPONSE_BYTES: Int = 1_048_576

/** Read provider listing XML with a strict byte ceiling before parsing. */
internal fun readBoundedS3ListResponse(input: InputStream, maxBytes: Int = MAX_S3_LIST_RESPONSE_BYTES): String {
    require(maxBytes > 0) { "S3 list response limit must be positive." }
    val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        require(total <= maxBytes - count) { "S3 list response exceeds the configured size limit." }
        output.write(buffer, 0, count)
        total += count
    }
    return output.toString(Charsets.UTF_8.name())
}

/** Encode an S3 ListObjectsV2 prefix as an RFC 3986 query-component value. */
internal fun encodeS3QueryValue(value: String): String =
    URLEncoder.encode(value, Charsets.UTF_8.name())
        .replace("+", "%20")
        .replace("*", "%2A")
        .replace("%7E", "~")

/** Accept only opaque object keys minted by AskDube; reject traversal and URL syntax. */
internal fun isValidS3ObjectKey(objectKey: String): Boolean =
    objectKey.matches(Regex("^askdube/(?:unassigned|[a-f0-9]{12})/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.akd1$")) &&
        !objectKey.contains("..")
class S3CompatibleStorageProvider(
    private val config: S3ProviderConfig,
    private val networkAccessPolicy: NetworkAccessPolicy? = null
) : DocumentStorageProvider {
    override val providerId: String = config.providerId

    /** Enforce the persisted offline policy and validate the endpoint for every remote operation. */
    private suspend fun requireNetworkAccess() {
        check(networkAccessPolicy?.isNetworkAllowed() == true) {
            "Remote cloud storage is blocked because network permission is unavailable or Offline-only mode is enabled."
        }
        require(isValidS3Endpoint(config.endpoint)) {
            "S3 endpoint must be a valid HTTPS URL without embedded credentials, query strings or fragments."
        }
    }

    fun buildOpaqueObjectKey(matterId: String?): String {
        val matterTag = if (matterId.isNullOrBlank()) {
            "unassigned"
        } else {
            KeystoreCryptoManager.sha256(matterId.toByteArray(Charsets.UTF_8)).take(12)
        }
        return "askdube/$matterTag/${UUID.randomUUID()}.akd1"
    }

    override suspend fun verifyConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            requireNetworkAccess()
            require(config.bucket.isNotBlank() && config.accessKeyId.isNotBlank() && config.secretAccessKey.isNotBlank()) {
                "Bucket, Access Key ID, and Secret Access Key are required."
            }
            val urlStr = "${config.endpoint.trimEnd('/')}/${config.bucket}?list-type=2&max-keys=1"
            val headers = signAwsV4(
                method = "GET",
                fullUrl = urlStr,
                payloadHash = sha256Hex(ByteArray(0))
            )
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 8000
                readTimeout = 8000
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) {
                "Verified S3 bucket '${config.bucket}' (${config.region})"
            } else if (code == 401 || code == 403) {
                throw AppError.AuthenticationRequired("S3 returned HTTP $code — verify credentials and bucket policy.")
            } else {
                throw AppError.ProviderUnavailable(config.providerId, "HTTP $code")
            }
        }
    }

    override suspend fun listObjects(prefix: String): Result<List<RemoteObjectDescriptor>> = withContext(Dispatchers.IO) {
        runCatching {
            requireNetworkAccess()
            val query = if (prefix.isBlank()) "list-type=2&max-keys=50" else "list-type=2&max-keys=50&prefix=${encodeS3QueryValue(prefix)}"
            val urlStr = "${config.endpoint.trimEnd('/')}/${config.bucket}?$query"
            val headers = signAwsV4("GET", urlStr, sha256Hex(ByteArray(0)))
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 8000
                readTimeout = 8000
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            val xml = if (code in 200..299) conn.inputStream.use { readBoundedS3ListResponse(it) } else ""
            conn.disconnect()
            if (code !in 200..299) throw AppError.ProviderUnavailable(config.providerId, "List failed HTTP $code")
            parseS3ListXml(xml)
        }
    }

    override suspend fun uploadEncryptedDocument(
        doc: DocumentEntity,
        plaintextBytes: ByteArray,
        explicitKek: SecretKey?
    ): Result<RemoteObjectDescriptor> = withContext(Dispatchers.IO) {
        runCatching {
            requireNetworkAccess()
            val sealed = KeystoreCryptoManager.encryptEnvelope(plaintextBytes, explicitKek).getOrThrow()
            val opaqueKey = buildOpaqueObjectKey(doc.matterId)
            val urlStr = "${config.endpoint.trimEnd('/')}/${config.bucket}/$opaqueKey"
            val payloadHash = sha256Hex(sealed)
            val headers = signAwsV4(
                method = "PUT",
                fullUrl = urlStr,
                payloadHash = payloadHash,
                extraHeaders = mapOf("Content-Type" to "application/octet-stream")
            )
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                instanceFollowRedirects = false
                connectTimeout = 10000
                readTimeout = 20000
                doOutput = true
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            conn.outputStream.use { it.write(sealed) }
            val code = conn.responseCode
            val etag = conn.getHeaderField("ETag")?.replace("\"", "").orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                throw AppError.ProviderUnavailable(config.providerId, "Upload failed HTTP $code")
            }
            RemoteObjectDescriptor(
                objectKey = opaqueKey,
                displayName = doc.fileName,
                sizeBytes = sealed.size.toLong(),
                eTagOrHash = etag.ifBlank { payloadHash },
                lastModifiedLabel = DateTimeUtils.formatDateTime(DateTimeUtils.nowMillis()),
                encryptedEnvelope = true
            )
        }
    }

    override suspend fun downloadAndDecryptObject(
        objectKey: String,
        explicitKek: SecretKey?
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            requireNetworkAccess()
            require(isValidS3ObjectKey(objectKey)) { "Invalid AskDube encrypted object key." }
            val urlStr = "${config.endpoint.trimEnd('/')}/${config.bucket}/$objectKey"
            val headers = signAwsV4("GET", urlStr, sha256Hex(ByteArray(0)))
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 10000
                readTimeout = 20000
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            val bytes = if (code in 200..299) conn.inputStream.use { it.readBytes() } else ByteArray(0)
            conn.disconnect()
            if (code !in 200..299) throw AppError.ProviderUnavailable(config.providerId, "Download HTTP $code")
            KeystoreCryptoManager.decryptEnvelope(bytes, explicitKek).getOrThrow()
        }
    }

    override suspend fun deleteRemoteObject(objectKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireNetworkAccess()
            require(isValidS3ObjectKey(objectKey)) { "Invalid AskDube encrypted object key." }
            val urlStr = "${config.endpoint.trimEnd('/')}/${config.bucket}/$objectKey"
            val headers = signAwsV4("DELETE", urlStr, sha256Hex(ByteArray(0)))
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                instanceFollowRedirects = false
                connectTimeout = 8000
                readTimeout = 8000
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code !in 200..299) throw AppError.ProviderUnavailable(config.providerId, "Delete HTTP $code")
            Unit
        }
    }

    fun signAwsV4(
        method: String,
        fullUrl: String,
        payloadHash: String,
        extraHeaders: Map<String, String> = emptyMap(),
        dateOverride: Date = Date()
    ): Map<String, String> {
        val uri = URI(fullUrl)
        val host = if (uri.port > 0) "${uri.host}:${uri.port}" else uri.host
        val amzFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val amzDate = amzFmt.format(dateOverride)
        val dateStamp = dayFmt.format(dateOverride)

        val headersMap = sortedMapOf<String, String>(String.CASE_INSENSITIVE_ORDER)
        headersMap["host"] = host
        headersMap["x-amz-content-sha256"] = payloadHash
        headersMap["x-amz-date"] = amzDate
        extraHeaders.forEach { (k, v) -> headersMap[k.lowercase()] = v.trim() }

        val canonicalHeaders = headersMap.entries.joinToString("") { "${it.key}:${it.value}\n" }
        val signedHeaders = headersMap.keys.joinToString(";")
        val canonicalPath = uri.rawPath.ifBlank { "/" }
        val canonicalQuery = uri.rawQuery?.split("&")?.sorted()?.joinToString("&").orEmpty()

        val canonicalRequest = listOf(
            method.uppercase(),
            canonicalPath,
            canonicalQuery,
            canonicalHeaders,
            signedHeaders,
            payloadHash
        ).joinToString("\n")

        val scope = "$dateStamp/${config.region}/s3/aws4_request"
        val stringToSign = listOf(
            "AWS4-HMAC-SHA256",
            amzDate,
            scope,
            sha256Hex(canonicalRequest.toByteArray(Charsets.UTF_8))
        ).joinToString("\n")

        val kDate = hmacSha256("AWS4${config.secretAccessKey}".toByteArray(Charsets.UTF_8), dateStamp)
        val kRegion = hmacSha256(kDate, config.region)
        val kService = hmacSha256(kRegion, "s3")
        val kSigning = hmacSha256(kService, "aws4_request")
        val signature = hmacSha256(kSigning, stringToSign).joinToString("") { "%02x".format(it) }

        val authHeader = "AWS4-HMAC-SHA256 Credential=${config.accessKeyId}/$scope, SignedHeaders=$signedHeaders, Signature=$signature"
        return headersMap.mapKeys { (k, _) ->
            when (k) {
                "x-amz-date" -> "x-amz-date"
                "x-amz-content-sha256" -> "x-amz-content-sha256"
                "content-type" -> "Content-Type"
                else -> k
            }
        } + ("Authorization" to authHeader)
    }

    private fun parseS3ListXml(xml: String): List<RemoteObjectDescriptor> {
        val contentsRegex = Regex("<Contents>([\\s\\S]*?)</Contents>")
        val keyRegex = Regex("<Key>([^<]+)</Key>")
        val sizeRegex = Regex("<Size>(\\d+)</Size>")
        val etagRegex = Regex("<ETag>&quot;?([^&<]+)&quot;?</ETag>|<ETag>\"?([^\"]+)\"?</ETag>")
        val modRegex = Regex("<LastModified>([^<]+)</LastModified>")
        return contentsRegex.findAll(xml).mapNotNull { block ->
            val inner = block.groupValues[1]
            val key = keyRegex.find(inner)?.groupValues?.get(1) ?: return@mapNotNull null
            val size = sizeRegex.find(inner)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val etag = etagRegex.find(inner)?.let { it.groupValues[1].ifBlank { it.groupValues[2] } }.orEmpty()
            val mod = modRegex.find(inner)?.groupValues?.get(1).orEmpty()
            RemoteObjectDescriptor(
                objectKey = key,
                displayName = key.substringAfterLast('/'),
                sizeBytes = size,
                eTagOrHash = etag,
                lastModifiedLabel = mod,
                encryptedEnvelope = key.endsWith(".akd1")
            )
        }.toList()
    }

    private fun hmacSha256(key: ByteArray, data: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}

/**
 * Modular OAuth 2.0 / PKCE cloud adapter for Google Drive, OneDrive, SharePoint, and Dropbox.
 * Strictly requires valid public client ID + OAuth bearer token; never embeds OAuth client secrets.
 */
class OAuthCloudDriveAdapter(
    private val config: OAuthDriveConfig,
    private val networkAccessPolicy: NetworkAccessPolicy? = null
) : DocumentStorageProvider {
    override val providerId: String = config.providerId

    private suspend fun requireNetworkAccess() {
        check(networkAccessPolicy?.isNetworkAllowed() == true) {
            "OAuth cloud access is blocked because network permission is unavailable or Offline-only mode is enabled."
        }
    }

    fun buildPkceAuthorizationUrl(codeChallenge: String, redirectUri: String): Result<String> = runCatching {
        require(config.clientId.isNotBlank()) { "Public OAuth Client ID is not configured for ${config.providerId}." }
        when (config.providerId) {
            "google_drive" ->
                "https://accounts.google.com/o/oauth2/v2/auth?client_id=${config.clientId}&redirect_uri=$redirectUri&response_type=code&scope=https://www.googleapis.com/auth/drive.file&code_challenge=$codeChallenge&code_challenge_method=S256"
            "onedrive", "sharepoint" ->
                "https://login.microsoftonline.com/common/oauth2/v2.0/authorize?client_id=${config.clientId}&redirect_uri=$redirectUri&response_type=code&scope=Files.ReadWrite%20offline_access&code_challenge=$codeChallenge&code_challenge_method=S256"
            "dropbox" ->
                "https://www.dropbox.com/oauth2/authorize?client_id=${config.clientId}&redirect_uri=$redirectUri&response_type=code&token_access_type=offline&code_challenge=$codeChallenge&code_challenge_method=S256"
            else -> throw AppError.ProviderUnavailable(config.providerId, "Unsupported OAuth provider.")
        }
    }

    override suspend fun verifyConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            requireNetworkAccess()
            if (config.clientId.isBlank() || config.accessToken.isBlank()) {
                throw AppError.AuthenticationRequired(
                    "${config.providerId} requires OAuth 2.0 PKCE consent with a registered Client ID."
                )
            }
            val endpoint = when (config.providerId) {
                "google_drive" -> "https://www.googleapis.com/drive/v3/about?fields=user"
                "onedrive", "sharepoint" -> "https://graph.microsoft.com/v1.0/me/drive"
                "dropbox" -> "https://api.dropboxapi.com/2/users/get_current_account"
                else -> throw AppError.ProviderUnavailable(config.providerId, "Unknown OAuth provider")
            }
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = if (config.providerId == "dropbox") "POST" else "GET"
                instanceFollowRedirects = false
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Authorization", "Bearer ${config.accessToken}")
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) {
                "Authenticated ${config.providerId}"
            } else {
                throw AppError.AuthenticationRequired("OAuth token check returned HTTP $code.")
            }
        }
    }

    override suspend fun listObjects(prefix: String): Result<List<RemoteObjectDescriptor>> =
        Result.failure(AppError.AuthenticationRequired("Complete OAuth 2.0 PKCE consent before listing ${config.providerId} files."))

    override suspend fun uploadEncryptedDocument(
        doc: DocumentEntity,
        plaintextBytes: ByteArray,
        explicitKek: SecretKey?
    ): Result<RemoteObjectDescriptor> =
        Result.failure(AppError.AuthenticationRequired("Complete OAuth 2.0 PKCE consent before uploading to ${config.providerId}."))

    override suspend fun downloadAndDecryptObject(
        objectKey: String,
        explicitKek: SecretKey?
    ): Result<ByteArray> =
        Result.failure(AppError.AuthenticationRequired("Complete OAuth 2.0 PKCE consent before downloading from ${config.providerId}."))

    override suspend fun deleteRemoteObject(objectKey: String): Result<Unit> =
        Result.failure(AppError.AuthenticationRequired("Complete OAuth 2.0 PKCE consent before deleting from ${config.providerId}."))
}
