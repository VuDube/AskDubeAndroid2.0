package com.askdube.core.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import com.askdube.BuildConfig
import com.askdube.core.datastore.NetworkAccessPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

internal fun validateUpdateManifestEndpoint(manifestUrl: String): URI {
    val uri = URI(manifestUrl)
    require(
        uri.scheme == "https" &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            uri.fragment == null &&
            uri.query == null &&
            uri.port in listOf(-1, 443) &&
            uri.path == "/v1/updates/latest"
    ) { "AskDube update manifest must use the exact HTTPS update-gateway endpoint." }
    return uri
}

internal fun validateUpdateDownloadEndpoint(downloadUrl: String, manifestUri: URI): URI {
    val uri = URI(downloadUrl)
    require(
        uri.scheme == "https" &&
            uri.host.equals(manifestUri.host, ignoreCase = true) &&
            uri.port == manifestUri.port &&
            uri.userInfo == null &&
            uri.fragment == null &&
            uri.query == null &&
            uri.path == "/v1/updates/apk"
    ) { "APK download URL is outside the configured update gateway." }
    return uri
}

data class AppUpdateManifest(
    val versionName: String,
    val versionCode: Int,
    val releaseNotes: String,
    val apkSizeBytes: Long,
    val sha256: String,
    val downloadUrl: String,
    val releasePageUrl: String
)

enum class AppUpdateInstallOutcome {
    INSTALLER_LAUNCHED,
    INSTALL_PERMISSION_REQUIRED
}

/**
 * Checks the configured HTTPS update gateway and downloads only a manifest-matched APK.
 * The Android package installer remains responsible for enforcing the app signing identity.
 */
class AppUpdateManager(
    private val context: Context,
    private val manifestUrl: String,
    private val networkAccessPolicy: NetworkAccessPolicy? = null
) {
    companion object {
        const val UPDATE_PREFERENCES_NAME = "askdube_app_updates"
        const val DISMISSED_VERSION_CODE_KEY = "dismissed_version_code"
        const val NOTIFICATION_PERMISSION_REQUESTED_KEY = "notification_permission_requested"
        const val UPDATE_NOTIFICATION_CHANNEL_ID = "askdube_app_updates"
        const val UPDATE_NOTIFICATION_ID = 74101
        const val UPDATE_CHECK_WORK_NAME = "askdube_periodic_update_check"
        const val ACTION_UPDATE_NOW = "com.aistudio.askdube.legalza.action.UPDATE_NOW"
        const val ACTION_UPDATE_LATER = "com.aistudio.askdube.legalza.action.UPDATE_LATER"
        const val EXTRA_VERSION_CODE = "askdube_update_version_code"

        internal const val NETWORK_POLICY_RECHECK_INTERVAL_BYTES = 1024L * 1024L

        internal fun shouldRecheckNetworkPolicy(downloadedBytes: Long, lastCheckedBytes: Long): Boolean =
            downloadedBytes < lastCheckedBytes ||
                downloadedBytes - lastCheckedBytes >= NETWORK_POLICY_RECHECK_INTERVAL_BYTES

        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val MAX_MANIFEST_BYTES = 32 * 1024L
        private const val MAX_APK_BYTES = 300L * 1024L * 1024L
        private const val APK_MIME = "application/vnd.android.package-archive"
    }

    suspend fun checkForUpdate(): AppUpdateManifest? = withContext(Dispatchers.IO) {
        if (manifestUrl.isBlank()) return@withContext null
        check(networkAccessPolicy?.isNetworkAllowed() == true) {
            "Network access is disabled by Offline-only mode or the network policy is unavailable."
        }

        val manifestUri = validateUpdateManifestEndpoint(manifestUrl)

        check(networkAccessPolicy?.isNetworkAllowed() == true) {
            "Network access was disabled before the update manifest request."
        }
        val connection = (URL(manifestUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
        }

        try {
            val status = connection.responseCode
            check(status == HttpURLConnection.HTTP_OK) {
                "Update service returned HTTP $status."
            }
            val declaredLength = connection.getHeaderField("Content-Length")?.toLongOrNull()
            require(declaredLength == null || declaredLength in 1..MAX_MANIFEST_BYTES) {
                "Update manifest exceeds the permitted size."
            }

            val payload = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_MANIFEST_BYTES) { "Update manifest exceeds the permitted size." }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }

            val json = JSONObject(String(payload, Charsets.UTF_8))
            require(json.optBoolean("ok", false)) { "Update service did not confirm a valid response." }

            val versionName = json.getString("versionName")
            require(Regex("^\\d+\\.\\d+\\.\\d+(?:[-+][0-9A-Za-z.-]+)?$").matches(versionName)) {
                "Update manifest contains an invalid version name."
            }
            val versionCode = json.getInt("versionCode")
            require(versionCode in 1..2_100_000_000) { "Update manifest contains an invalid version code." }

            val apkSize = json.getLong("apkSizeBytes")
            require(apkSize in 1..MAX_APK_BYTES) { "APK size is outside the allowed range." }

            val sha256 = json.getString("sha256").lowercase()
            require(Regex("^[a-f0-9]{64}$").matches(sha256)) { "Update manifest contains an invalid SHA-256 digest." }

            val downloadUrl = json.getString("downloadUrl")
            validateUpdateDownloadEndpoint(downloadUrl, manifestUri)

            val releasePageUrl = json.getString("releasePageUrl")
            val releaseUri = URI(releasePageUrl)
            require(
                releaseUri.scheme == "https" &&
                    releaseUri.host.equals("github.com", ignoreCase = true) &&
                    releaseUri.userInfo == null
            ) { "Release page URL is not a trusted GitHub URL." }

            val update = AppUpdateManifest(
                versionName = versionName,
                versionCode = versionCode,
                releaseNotes = json.optString("releaseNotes", "").take(12_000),
                apkSizeBytes = apkSize,
                sha256 = sha256,
                downloadUrl = downloadUrl,
                releasePageUrl = releasePageUrl
            )
            update.takeIf { it.versionCode > BuildConfig.VERSION_CODE }
        } finally {
            connection.disconnect()
        }
    }

    private fun verifyApkPackageIdentity(apkFile: File, update: AppUpdateManifest) {
        val expectedCertificate = BuildConfig.RELEASE_CERT_SHA256
            .replace(":", "")
            .uppercase()
        require(Regex("^[A-F0-9]{64}$").matches(expectedCertificate)) {
            "The trusted AskDube release signing certificate is not configured in this build."
        }

        val flags = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val packageInfo = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: error("Downloaded APK package metadata could not be read.")
        require(packageInfo.packageName == BuildConfig.APPLICATION_ID) {
            "Downloaded APK package ID does not match AskDube."
        }
        val apkVersionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }
        require(apkVersionCode == update.versionCode.toLong()) {
            "Downloaded APK versionCode does not match the update manifest."
        }
        require(packageInfo.versionName == update.versionName) {
            "Downloaded APK versionName does not match the update manifest."
        }

        val signers = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            packageInfo.signatures
        }
        val signer = signers?.singleOrNull()
            ?: error("Downloaded APK does not have exactly one expected release signer.")
        val actualCertificate = MessageDigest.getInstance("SHA-256")
            .digest(signer.toByteArray())
            .joinToString("") { "%02X".format(it) }
        require(actualCertificate == expectedCertificate) {
            "Downloaded APK signing certificate does not match the pinned AskDube release identity."
        }
    }

    suspend fun downloadAndLaunchInstaller(
        update: AppUpdateManifest
    ): Result<AppUpdateInstallOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            check(networkAccessPolicy?.isNetworkAllowed() == true) {
                "Network access is disabled by Offline-only mode or the network policy is unavailable."
            }
            require(update.versionCode > BuildConfig.VERSION_CODE) { "This update is not newer than the installed version." }
            require(update.apkSizeBytes in 1..MAX_APK_BYTES) { "APK size is outside the allowed range." }
            require(Regex("^[a-f0-9]{64}$").matches(update.sha256)) { "Invalid APK checksum." }

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(settingsIntent)
                return@runCatching AppUpdateInstallOutcome.INSTALL_PERMISSION_REQUIRED
            }

            val directory = File(context.cacheDir, "updates").apply {
                check(isDirectory || mkdirs()) { "Unable to create the update download directory." }
            }
            val safeVersion = update.versionName.replace(Regex("[^A-Za-z0-9._+-]"), "_")
            val apkFile = File(directory, "AskDube-$safeVersion.apk")
            val manifestUri = validateUpdateManifestEndpoint(manifestUrl)
            validateUpdateDownloadEndpoint(update.downloadUrl, manifestUri)

            check(networkAccessPolicy?.isNetworkAllowed() == true) {
                "Network access was disabled before the APK download request."
            }
            val connection = (URL(update.downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept", APK_MIME)
            }
            val temporaryApkFile = File.createTempFile("AskDube-$safeVersion-", ".apk.part", directory)

            try {
                check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                    "APK download failed with HTTP ${connection.responseCode}."
                }
                val contentType = connection.contentType?.substringBefore(';')?.trim()
                require(contentType == APK_MIME) { "Update service returned an unexpected APK content type." }
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastPolicyCheckBytes = 0L
                BufferedInputStream(connection.inputStream).use { input ->
                    FileOutputStream(temporaryApkFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloaded += count
                            require(downloaded <= update.apkSizeBytes) { "Downloaded APK is larger than the release manifest." }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)

                            // Re-read the persisted Offline-only preference at bounded intervals
                            // during large transfers, rather than trusting the pre-request check.
                            if (shouldRecheckNetworkPolicy(downloaded, lastPolicyCheckBytes)) {
                                check(networkAccessPolicy?.isNetworkAllowed() == true) {
                                    "Network access was disabled during APK download. The partial APK was discarded."
                                }
                                lastPolicyCheckBytes = downloaded
                            }
                        }
                        output.fd.sync()
                    }
                }

                // Catch a policy change after the last interval but before the stream completed.
                check(networkAccessPolicy?.isNetworkAllowed() == true) {
                    "Network access was disabled before APK verification. The downloaded APK was discarded."
                }
                require(downloaded == update.apkSizeBytes) { "Downloaded APK size does not match the release manifest." }
                val actualDigest = digest.digest().joinToString("") { "%02x".format(it) }
                require(actualDigest == update.sha256) { "APK SHA-256 verification failed. Installation was blocked." }
                verifyApkPackageIdentity(temporaryApkFile, update)
            } catch (error: Throwable) {
                temporaryApkFile.delete()
                throw error
            } finally {
                connection.disconnect()
            }

            // Publish only a fully downloaded, checksum- and signer-verified APK.
            // The temporary file shares the destination directory for an atomic same-filesystem move.
            try {
                java.nio.file.Files.move(
                    temporaryApkFile.toPath(),
                    apkFile.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                )
            } catch (failure: Throwable) {
                temporaryApkFile.delete()
                throw failure
            }

            // Install through PackageInstaller.Session. The APK is streamed from app-private
            // storage into the system installer session; no ACTION_VIEW APK hand-off is used.
            val packageInstaller = context.packageManager.packageInstaller
            val sessionParams = android.content.pm.PackageInstaller.SessionParams(
                android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL
            ).apply {
                setAppPackageName(BuildConfig.APPLICATION_ID)
                setSize(apkFile.length())
            }
            val sessionId = packageInstaller.createSession(sessionParams)
            try {
                packageInstaller.openSession(sessionId).use { session ->
                    val writeDigest = MessageDigest.getInstance("SHA-256")
                    var writtenBytes = 0L
                    session.openWrite("AskDube-${safeVersion}.apk", 0L, apkFile.length()).use { output ->
                        BufferedInputStream(apkFile.inputStream()).use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                writtenBytes += count
                                require(writtenBytes <= update.apkSizeBytes) {
                                    "APK changed after verification; installation was cancelled."
                                }
                                writeDigest.update(buffer, 0, count)
                                output.write(buffer, 0, count)
                            }
                        }
                        session.fsync(output)
                    }
                    val copiedDigest = writeDigest.digest().joinToString("") { "%02x".format(it) }
                    require(writtenBytes == update.apkSizeBytes && copiedDigest == update.sha256) {
                        "APK integrity changed while staging the PackageInstaller session."
                    }

                    val callback = Intent(context, ApkInstallStatusReceiver::class.java).apply {
                        action = ApkInstallStatusReceiver.ACTION_INSTALL_STATUS
                    }
                    val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            PendingIntent.FLAG_MUTABLE
                        } else {
                            0
                        }
                    val statusPendingIntent = PendingIntent.getBroadcast(
                        context,
                        sessionId,
                        callback,
                        pendingFlags
                    )
                    session.commit(statusPendingIntent.intentSender)
                }
            } catch (failure: Throwable) {
                packageInstaller.abandonSession(sessionId)
                throw failure
            }
            AppUpdateInstallOutcome.INSTALLER_LAUNCHED
        }
    }
}
