package com.askdube.core.documents

import android.content.Context
import androidx.room.withTransaction
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.security.KeystoreCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID

data class LegacyFileMigrationSummary(
    val encryptedDocuments: Int,
    val alreadyEncryptedDocuments: Int,
    val missingFiles: Int
)

/**
 * Stores document originals as authenticated AKD1 envelopes in app-private internal storage.
 * Decrypted staging files are private cache files and must be deleted by the caller after use.
 */
class EncryptedDocumentStorage(private val context: Context) {
    private val vaultDirectory = File(context.filesDir, VAULT_DIRECTORY_NAME)
    private val stagingDirectory = File(context.cacheDir, STAGING_DIRECTORY_NAME)

    fun encryptedObjectFile(documentId: String): File {
        require(Regex("^[A-Za-z0-9_-]{8,128}$").matches(documentId)) {
            "Invalid document identifier for encrypted object naming."
        }
        ensureDirectory(vaultDirectory)
        return File(vaultDirectory, "obj_${documentId.replace("-", "")}.akd1")
    }

    suspend fun encryptStream(input: InputStream, destination: File): Long = withContext(Dispatchers.IO) {
        require(isInside(destination, vaultDirectory)) { "Encrypted originals must remain in the app-private vault." }
        ensureDirectory(vaultDirectory)
        require(!destination.exists()) { "Encrypted object already exists; refusing to overwrite it." }

        val temporary = File(vaultDirectory, destination.name + ".tmp")
        if (temporary.exists() && !temporary.delete()) {
            throw IOException("Could not clear an incomplete encrypted temporary file.")
        }

        try {
            val plaintextBytes = FileOutputStream(temporary).use { output ->
                val count = KeystoreCryptoManager.encryptEnvelopeStream(input, output).getOrThrow()
                output.fd.sync()
                count
            }
            check(temporary.length() >= MINIMUM_ENVELOPE_BYTES) { "Encrypted output is incomplete." }
            if (!temporary.renameTo(destination)) {
                throw IOException("Could not atomically publish the encrypted document.")
            }
            plaintextBytes
        } catch (failure: Throwable) {
            temporary.delete()
            destination.takeIf { it.exists() }?.delete()
            throw failure
        }
    }

    suspend fun decryptToTemporaryFile(encryptedFile: File, extension: String): File = withContext(Dispatchers.IO) {
        require(isInside(encryptedFile, vaultDirectory)) { "Encrypted source is outside the private vault." }
        require(encryptedFile.isFile && encryptedFile.exists()) { "Encrypted source document is missing." }
        require(hasEnvelopeMagic(encryptedFile)) { "Document is not stored as an AKD1 encrypted object." }

        ensureDirectory(stagingDirectory)
        val safeExtension = extension.lowercase().filter { it.isLetterOrDigit() }.take(12).ifBlank { "bin" }
        val outputFile = File(stagingDirectory, "dec_${UUID.randomUUID()}.$safeExtension")
        val temporary = File(stagingDirectory, outputFile.name + ".tmp")
        try {
            FileInputStream(encryptedFile).use { input ->
                FileOutputStream(temporary).use { output ->
                    KeystoreCryptoManager.decryptEnvelopeStream(input, output).getOrThrow()
                    output.fd.sync()
                }
            }
            if (!temporary.renameTo(outputFile)) {
                throw IOException("Could not publish the temporary decrypted document.")
            }
            outputFile
        } catch (failure: Throwable) {
            temporary.delete()
            outputFile.delete()
            throw failure
        }
    }

    suspend fun plaintextSha256(encryptedFile: File): String = withContext(Dispatchers.IO) {
        require(isInside(encryptedFile, vaultDirectory)) { "Encrypted source is outside the private vault." }
        val digest = MessageDigest.getInstance("SHA-256")
        val sink = DigestSinkOutputStream(digest)
        FileInputStream(encryptedFile).use { input ->
            KeystoreCryptoManager.decryptEnvelopeStream(input, sink).getOrThrow()
        }
        digest.digest().toHex()
    }

    suspend fun verifyPlaintextSha256(encryptedFile: File, expectedSha256: String): Boolean =
        runCatching {
            expectedSha256.isNotBlank() &&
                plaintextSha256(encryptedFile).equals(expectedSha256, ignoreCase = true)
        }.getOrDefault(false)

    /**
     * Idempotently migrates legacy plaintext files before the workspace is exposed to the UI.
     * The DB path is switched transactionally only after ciphertext authentication and SHA-256
     * verification succeed; the old plaintext file is deleted only after that transaction commits.
     */
    suspend fun migrateLegacyPlaintextDocuments(database: AskDubeDatabase): LegacyFileMigrationSummary =
        withContext(Dispatchers.IO) {
            ensureDirectory(vaultDirectory)
            cleanupStagingFiles()

            var encryptedCount = 0
            var alreadyEncryptedCount = 0
            var missingCount = 0
            val documents = database.documentDao().observeAllDocuments().first()

            for (document in documents) {
                val storedPath = document.localFilePath
                if (storedPath.isBlank()) continue
                val source = File(storedPath)
                if (!source.exists()) {
                    missingCount++
                    continue
                }
                require(isInside(source, vaultDirectory)) {
                    "A legacy document path is outside AskDube's private vault; migration stopped without deleting it."
                }

                if (hasEnvelopeMagic(source)) {
                    val actualHash = plaintextSha256(source)
                    if (document.sha256Hash.isNotBlank()) {
                        check(actualHash.equals(document.sha256Hash, ignoreCase = true)) {
                            "An encrypted document failed its stored SHA-256 integrity check."
                        }
                    }
                    alreadyEncryptedCount++
                    continue
                }

                val sourceHash = hashPlaintextFile(source)
                if (document.sha256Hash.isNotBlank()) {
                    check(sourceHash.equals(document.sha256Hash, ignoreCase = true)) {
                        "A legacy plaintext document failed its stored SHA-256 integrity check; original was preserved."
                    }
                }

                val encrypted = encryptedObjectFile(document.id)
                if (encrypted.exists()) {
                    val existingHash = runCatching { plaintextSha256(encrypted) }.getOrNull()
                    if (existingHash != sourceHash) {
                        if (!encrypted.delete()) {
                            throw IOException("Could not replace an incomplete encrypted migration artifact.")
                        }
                    }
                }
                if (!encrypted.exists()) {
                    FileInputStream(source).use { input -> encryptStream(input, encrypted) }
                }

                check(plaintextSha256(encrypted).equals(sourceHash, ignoreCase = true)) {
                    "Encrypted document verification failed; the original plaintext was preserved."
                }

                database.withTransaction {
                    val current = database.documentDao().getDocumentById(document.id)
                        ?: throw IllegalStateException("Document record disappeared during secure migration.")
                    if (current.localFilePath == storedPath) {
                        database.documentDao().upsertDocument(
                            current.copy(localFilePath = encrypted.absolutePath)
                        )
                    } else if (current.localFilePath != encrypted.absolutePath) {
                        throw IllegalStateException("Document path changed during secure migration.")
                    }
                }

                if (!source.delete() && source.exists()) {
                    throw IOException("Encrypted document is active, but its legacy plaintext copy could not be removed.")
                }
                encryptedCount++
            }

            cleanupUnreferencedVaultFiles(database)
            LegacyFileMigrationSummary(encryptedCount, alreadyEncryptedCount, missingCount)
        }


    /**
     * Reject paths outside the app-private encrypted vault before a matter deletion transaction
     * begins. This prevents a corrupted database row from turning deletion into arbitrary file
     * deletion. Missing files are allowed so stale metadata can still be reconciled.
     */
    fun validateMatterDocumentPaths(documents: List<com.askdube.core.database.DocumentEntity>) {
        documents.forEach { document ->
            if (document.localFilePath.isNotBlank()) {
                val candidate = File(document.localFilePath)
                require(isInside(candidate, vaultDirectory)) {
                    "A matter document path is outside AskDube's private encrypted vault; deletion was stopped."
                }
                require(!candidate.exists() || candidate.isFile) {
                    "A matter document path is not a regular file; deletion was stopped."
                }
            }
        }
    }

    /**
     * Remove only objects belonging to deleted documents and not referenced by remaining rows.
     * Startup orphan reconciliation retries cleanup if this operation is interrupted.
     */
    suspend fun deleteUnreferencedMatterObjects(
        database: AskDubeDatabase,
        documents: List<com.askdube.core.database.DocumentEntity>
    ): Int = withContext(Dispatchers.IO) {
        val activePaths = database.documentDao().observeAllDocuments().first()
            .mapNotNull { it.localFilePath.takeIf(String::isNotBlank)?.let(::File) }
            .mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
            .toSet()

        val candidates = linkedMapOf<String, File>()
        documents.forEach { document ->
            if (document.localFilePath.isNotBlank()) {
                val file = File(document.localFilePath).canonicalFile
                candidates[file.canonicalPath] = file
            }
            runCatching { encryptedObjectFile(document.id).canonicalFile }
                .getOrNull()
                ?.let { candidates[it.canonicalPath] = it }
        }

        var deleted = 0
        candidates.forEach { (canonicalPath, file) ->
            require(isInside(file, vaultDirectory)) {
                "Refusing to delete a document object outside the private vault."
            }
            if (canonicalPath in activePaths || !file.exists()) return@forEach
            if (!file.isFile || (!file.delete() && file.exists())) {
                throw IOException("An encrypted matter document could not be removed; cleanup remains pending.")
            }
            deleted++
        }
        deleted
    }

    fun cleanupStagingFiles() {
        if (!stagingDirectory.exists()) return
        stagingDirectory.listFiles()?.forEach { file ->
            if (file.isFile) file.delete()
        }
    }

    private suspend fun cleanupUnreferencedVaultFiles(database: AskDubeDatabase) {
        val activePaths = database.documentDao().observeAllDocuments().first()
            .mapNotNull { it.localFilePath.takeIf(String::isNotBlank)?.let(::File) }
            .mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
            .toSet()

        vaultDirectory.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return@forEach
            if (canonical !in activePaths) {
                if (!file.delete() && file.exists()) {
                    throw IOException("Could not remove an unreferenced file from the private vault.")
                }
            }
        }
    }

    private fun hashPlaintextFile(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                digest.update(buffer, 0, count)
            }
            buffer.fill(0)
        }
        return digest.digest().toHex()
    }

    private fun hasEnvelopeMagic(file: File): Boolean {
        if (!file.isFile || file.length() < MINIMUM_ENVELOPE_BYTES) return false
        val expected = byteArrayOf(0x41, 0x4B, 0x44, 0x31)
        val actual = ByteArray(4)
        FileInputStream(file).use { input ->
            var offset = 0
            while (offset < actual.size) {
                val count = input.read(actual, offset, actual.size - offset)
                if (count < 0) return false
                offset += count
            }
        }
        return actual.contentEquals(expected)
    }

    private fun ensureDirectory(directory: File) {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create private document storage.")
        }
        check(directory.isDirectory) { "Private document storage path is not a directory." }
    }

    private fun isInside(file: File, directory: File): Boolean {
        val root = directory.canonicalFile
        val target = file.canonicalFile
        return target.parentFile == root
    }

    private class DigestSinkOutputStream(private val digest: MessageDigest) : OutputStream() {
        override fun write(value: Int) {
            digest.update(value.toByte())
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            digest.update(buffer, offset, length)
        }
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }

    companion object {
        private const val VAULT_DIRECTORY_NAME = "vault"
        private const val STAGING_DIRECTORY_NAME = "askdube-decrypted"
        private const val MINIMUM_ENVELOPE_BYTES = 4 + 1 + 12 + 2 + 48 + 1 + 12 + 16
    }
}
