package com.askdube.core.documents

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.IdGenerator
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.ConfidentialityClass
import com.askdube.core.database.DocumentChunkEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DocumentState
import com.askdube.core.database.DocumentVersionEntity
import com.askdube.core.security.KeystoreCryptoManager
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.Writer
import java.util.zip.ZipInputStream
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class IngestionResult(
    val document: DocumentEntity,
    val isDuplicate: Boolean,
    val chunkCount: Int
)

data class OcrPageResult(
    val text: String,
    val confidence: Float?,
    val engineName: String
)

internal const val MAX_OFFICE_ARCHIVE_ENTRIES = 4_096
internal const val MAX_OFFICE_ARCHIVE_ENTRY_BYTES = 16L * 1024L * 1024L
internal const val MAX_OFFICE_ARCHIVE_TOTAL_BYTES = 64L * 1024L * 1024L
internal const val MAX_OFFICE_EXTRACTED_TEXT_CHARS = 4_000_000
internal const val MAX_PDF_PAGES_PER_IMPORT = 100
internal const val MAX_PDF_INPUT_BYTES = 200L * 1024L * 1024L
internal const val MAX_PDF_SCRATCH_BYTES = 256L * 1024L * 1024L
internal const val MAX_PDF_EXTRACTED_TEXT_CHARS = 4_000_000
private const val PDF_CACHE_RESERVE_BYTES = 16L * 1024L * 1024L

private object PdfBoxAndroidRuntime {
    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                PDFBoxResourceLoader.init(context.applicationContext)
                initialized = true
            }
        }
    }
}

/** Keeps one PDF page's extracted text bounded before it enters the document index. */
private class BoundedPdfTextWriter(
    private val maxChars: Int
) : Writer() {
    private val buffer = StringBuilder(minOf(maxChars, 16_384))
    var wasTruncated: Boolean = false
        private set

    fun text(): String = buffer.toString()

    override fun write(cbuf: CharArray, off: Int, len: Int) {
        require(off >= 0 && len >= 0 && off <= cbuf.size - len)
        val remaining = (maxChars - buffer.length).coerceAtLeast(0)
        val accepted = minOf(remaining, len)
        if (accepted > 0) buffer.append(cbuf, off, accepted)
        if (accepted < len) wasTruncated = true
    }

    override fun write(str: String, off: Int, len: Int) {
        require(off >= 0 && len >= 0 && off <= str.length - len)
        val remaining = (maxChars - buffer.length).coerceAtLeast(0)
        val accepted = minOf(remaining, len)
        if (accepted > 0) buffer.append(str, off, accepted)
        if (accepted < len) wasTruncated = true
    }

    override fun flush() = Unit
    override fun close() = Unit
}


private class BoundedZipEntryInputStream(
    private val zip: ZipInputStream,
    private val maxEntryBytes: Long,
    private val maxTotalBytes: Long,
    private val totalBytesRead: LongArray
) : InputStream() {
    private var entryBytesRead = 0L

    private fun account(bytes: Int) {
        if (bytes <= 0) return
        check(bytes.toLong() <= maxEntryBytes - entryBytesRead) {
            "Office archive entry exceeded the decompressed entry-size limit."
        }
        check(bytes.toLong() <= maxTotalBytes - totalBytesRead[0]) {
            "Office archive exceeded the aggregate decompressed-size limit."
        }
        entryBytesRead += bytes
        totalBytesRead[0] += bytes
    }

    override fun read(): Int {
        val value = zip.read()
        if (value >= 0) account(1)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = zip.read(buffer, offset, length)
        if (count > 0) account(count)
        return count
    }

    override fun skip(count: Long): Long {
        if (count <= 0L) return 0L
        val buffer = ByteArray(minOf(8_192L, count).toInt())
        var skipped = 0L
        while (skipped < count) {
            val read = read(buffer, 0, minOf(buffer.size.toLong(), count - skipped).toInt())
            if (read < 0) break
            skipped += read
        }
        return skipped
    }

    fun drain() {
        val buffer = ByteArray(8_192)
        while (read(buffer) >= 0) Unit
    }

    override fun close() = Unit
}

private fun isSafeOfficeArchiveEntryName(name: String): Boolean {
    if (
        name.isBlank() ||
        name.startsWith("/") ||
        name.startsWith("\\") ||
        name.contains("\\") ||
        Regex("^[A-Za-z]:").containsMatchIn(name)
    ) return false

    val path = name.removeSuffix("/")
    return path.isNotBlank() && path.split('/').all { segment ->
        segment.isNotBlank() && segment != "." && segment != ".."
    }
}

/** Processes every archive member through bounded input, including ignored entries. */
internal fun forEachBoundedZipEntry(
    file: File,
    maxEntries: Int = MAX_OFFICE_ARCHIVE_ENTRIES,
    maxEntryBytes: Long = MAX_OFFICE_ARCHIVE_ENTRY_BYTES,
    maxTotalUncompressedBytes: Long = MAX_OFFICE_ARCHIVE_TOTAL_BYTES,
    onEntry: (String, InputStream) -> Unit
) {
    require(maxEntries > 0 && maxEntryBytes > 0L && maxTotalUncompressedBytes > 0L) {
        "Office archive limits must be positive."
    }
    val totalBytesRead = longArrayOf(0L)
    ZipInputStream(file.inputStream().buffered()).use { zip ->
        var entryCount = 0
        while (true) {
            val entry = zip.nextEntry ?: break
            entryCount += 1
            require(entryCount <= maxEntries) {
                "Office archive contains more than the allowed number of entries."
            }
            require(isSafeOfficeArchiveEntryName(entry.name)) {
                "Office archive contains an unsafe entry path."
            }

            val bounded = BoundedZipEntryInputStream(
                zip,
                maxEntryBytes,
                maxTotalUncompressedBytes,
                totalBytesRead
            )
            try {
                onEntry(entry.name, bounded)
            } finally {
                bounded.drain()
                zip.closeEntry()
            }
        }
    }
}

interface OcrEngine {
    val isAvailableOffline: Boolean
    val engineName: String
    suspend fun recogniseImage(file: File): Result<OcrPageResult>
    suspend fun recogniseBitmap(bitmap: Bitmap): Result<OcrPageResult> =
        Result.failure(UnsupportedOperationException("This OCR engine does not accept rendered PDF pages."))
}

class UnavailableOfflineOcrEngine : OcrEngine {
    override val isAvailableOffline: Boolean = false
    override val engineName: String = "Offline OCR unavailable"
    override suspend fun recogniseImage(file: File): Result<OcrPageResult> =
        Result.failure(IllegalStateException("Offline OCR engine is not provisioned on this build."))
}

class MlKitOfflineOcrEngine : OcrEngine {
    override val isAvailableOffline: Boolean = true
    override val engineName: String = "ML Kit Text Recognition v2 (bundled Latin model)"

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recogniseImage(file: File): Result<OcrPageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Image dimensions could not be decoded." }
            val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, 2400)
            val bitmap = BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: error("Image could not be decoded for OCR.")
            try {
                recogniseBitmap(bitmap).getOrThrow()
            } finally {
                bitmap.recycle()
            }
        }
    }

    override suspend fun recogniseBitmap(bitmap: Bitmap): Result<OcrPageResult> = runCatching {
        require(!bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
            "OCR input bitmap is invalid."
        }
        val recognised = recognizer.process(InputImage.fromBitmap(bitmap, 0)).awaitTask()
        OcrPageResult(
            text = recognised.text.trim(),
            confidence = null,
            engineName = engineName
        )
    }

    private fun calculateSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sample = 1
        while (width / sample > maxDimension || height / sample > maxDimension) {
            sample *= 2
        }
        return sample
    }

    private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { value ->
            if (continuation.isActive) continuation.resume(value)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
        addOnCanceledListener {
            if (continuation.isActive) continuation.cancel()
        }
    }
}

enum class FormatSupportLevel {
    FULL_TEXT,
    PARTIAL_TEXT,
    STRUCTURE_AND_TEXT,
    METADATA_ONLY_OCR_REQUIRED,
    UNSUPPORTED_LEGACY_BINARY
}

internal fun pdfOcrSupportLevel(
    totalPages: Int,
    processedPages: Int,
    pagesWithoutReadableText: Int
): FormatSupportLevel {
    require(totalPages >= 0 && processedPages in 0..totalPages && pagesWithoutReadableText in 0..processedPages)
    return if (processedPages < totalPages || pagesWithoutReadableText > 0) {
        FormatSupportLevel.PARTIAL_TEXT
    } else {
        FormatSupportLevel.FULL_TEXT
    }
}

class DocumentIngestionService(
    private val context: Context,
    private val database: AskDubeDatabase,
    private val ocrEngine: OcrEngine = MlKitOfflineOcrEngine()
) {
    private val documentDao = database.documentDao()
    private val auditDao = database.draftingAndResearchDao()
    private val encryptedStorage = EncryptedDocumentStorage(context)

    private suspend fun <T> captureResult(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

    suspend fun importFromUri(
        uri: Uri,
        matterId: String?,
        confidentiality: ConfidentialityClass,
        pinOffline: Boolean,
        providerSource: String = "Android SAF"
    ): Result<IngestionResult> = withContext(Dispatchers.IO) {
        captureResult {
            val (fileName, _) = queryDisplayNameAndSize(uri)
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val declaredMime = context.contentResolver.getType(uri) ?: inferMime(ext)
            val docId = IdGenerator.newId()
            val encryptedFile = encryptedStorage.encryptedObjectFile(docId)
            var plaintextStage: File? = null
            var documentRowSaved = false

            try {
                val actualSize = context.contentResolver.openInputStream(uri)?.use { input ->
                    encryptedStorage.encryptStream(input, encryptedFile)
                } ?: error("Unable to open selected document stream.")
                require(actualSize > 0L) { "The selected document is empty." }

                // Decrypt only into app-private cache for parsing/OCR. The persistent vault stores AKD1.
                plaintextStage = encryptedStorage.decryptToTemporaryFile(encryptedFile, ext)
                val plaintextFile = requireNotNull(plaintextStage)
                val sha256 = plaintextFile.inputStream().use { KeystoreCryptoManager.sha256Stream(it) }
                val duplicate = documentDao.findByHash(sha256)
                val verifiedMime = verifyMagicMime(plaintextFile, ext, declaredMime)
                val extraction = extractTextWithOcr(plaintextFile, ext, verifiedMime)
                val now = DateTimeUtils.nowMillis()

                val state = when {
                    extraction.supportLevel == FormatSupportLevel.UNSUPPORTED_LEGACY_BINARY ->
                        DocumentState.FAILED.name
                    extraction.supportLevel in setOf(
                        FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED,
                        FormatSupportLevel.PARTIAL_TEXT
                    ) ||
                        (extraction.warning != null && extraction.text.isBlank() && (ext == "pdf" || isImageExt(ext))) ->
                        DocumentState.OCR_REQUIRED.name
                    extraction.warning != null && extraction.text.isBlank() ->
                        DocumentState.FAILED.name
                    pinOffline -> DocumentState.PINNED_OFFLINE.name
                    else -> DocumentState.INDEXED.name
                }

                val chunks = if (extraction.text.isNotBlank()) {
                    chunkText(
                        documentId = docId,
                        documentTitle = fileName,
                        matterId = matterId,
                        text = extraction.text,
                        sha256Hash = sha256,
                        ocrDerived = extraction.ocrDerived,
                        createdAt = now
                    )
                } else emptyList()

                check(plaintextFile.delete() || !plaintextFile.exists()) {
                    "Could not remove the temporary plaintext import after processing."
                }
                plaintextStage = null

                val versionNo = if (duplicate != null && duplicate.matterId == matterId) duplicate.versionNumber + 1 else 1
                val entity = DocumentEntity(
                    id = docId,
                    matterId = matterId,
                    title = fileName.substringBeforeLast('.').ifBlank { fileName },
                    fileName = fileName,
                    mimeType = verifiedMime,
                    extension = ext,
                    sizeBytes = actualSize,
                    sha256Hash = sha256,
                    versionNumber = versionNo,
                    providerSource = providerSource,
                    localFilePath = encryptedFile.absolutePath,
                    sourceUri = uri.toString(),
                    confidentiality = confidentiality.name,
                    state = state,
                    pinnedOffline = pinOffline,
                    parserUsed = extraction.parserName,
                    pageCount = extraction.pageCount,
                    chunkCount = chunks.size,
                    extractedPreview = extraction.text.take(800),
                    extractionWarning = extraction.warning,
                    ocrDerived = extraction.ocrDerived,
                    createdAt = now,
                    updatedAt = now
                )

                database.withTransaction {
                    documentDao.upsertDocument(entity)
                    documentDao.upsertDocumentVersion(
                        DocumentVersionEntity(
                            id = IdGenerator.newId(),
                            documentId = docId,
                            matterId = matterId,
                            versionNumber = versionNo,
                            sha256Hash = sha256,
                            sizeBytes = actualSize,
                            providerSource = providerSource,
                            note = if (duplicate != null) "Imported matching digest v$versionNo" else "Initial import",
                            createdAt = now
                        )
                    )
                    if (chunks.isNotEmpty()) documentDao.insertChunks(chunks)
                    auditDao.insertAuditEvent(
                        AuditEventEntity(
                            id = IdGenerator.newId(),
                            matterId = matterId,
                            eventType = "DOCUMENT_IMPORTED",
                            description = "Imported $fileName (${chunks.size} indexed chunks, SHA-256 ${sha256.take(12)}, parser=${extraction.parserName})",
                            createdAt = now
                        )
                    )
                }
                documentRowSaved = true
                IngestionResult(
                    document = entity,
                    isDuplicate = duplicate != null,
                    chunkCount = chunks.size
                )
            } catch (failure: Throwable) {
                if (!documentRowSaved) {
                    encryptedFile.delete()
                }
                throw failure
            } finally {
                plaintextStage?.let { stage ->
                    if (stage.exists() && !stage.delete()) {
                        // Startup cleanup also removes abandoned decrypted staging files.
                    }
                }
            }
        }
    }

    suspend fun importPastedText(
        title: String,
        rawText: String,
        matterId: String?,
        confidentiality: ConfidentialityClass,
        pinOffline: Boolean
    ): Result<IngestionResult> = withContext(Dispatchers.IO) {
        captureResult {
            val cleanTitle = title.trim().ifEmpty { "Pasted Legal Text" }
            val cleanBody = rawText.trim()
            require(cleanBody.isNotEmpty()) { "Pasted text cannot be empty." }

            val docId = IdGenerator.newId()
            val fileName = "${cleanTitle.replace(Regex("[^A-Za-z0-9._-]"), "_")}.txt"
            val plaintextBytes = cleanBody.toByteArray(Charsets.UTF_8)
            val sha256 = KeystoreCryptoManager.sha256(plaintextBytes)
            val encryptedFile = encryptedStorage.encryptedObjectFile(docId)
            var documentRowSaved = false

            try {
                ByteArrayInputStream(plaintextBytes).use { input ->
                    encryptedStorage.encryptStream(input, encryptedFile)
                }
                check(encryptedStorage.verifyPlaintextSha256(encryptedFile, sha256)) {
                    "Encrypted text source failed its SHA-256 verification."
                }
                val sizeBytes = plaintextBytes.size.toLong()
                val now = DateTimeUtils.nowMillis()
                val chunks = chunkText(
                    documentId = docId,
                    documentTitle = cleanTitle,
                    matterId = matterId,
                    text = cleanBody,
                    sha256Hash = sha256,
                    ocrDerived = false,
                    createdAt = now
                )

                val entity = DocumentEntity(
                    id = docId,
                    matterId = matterId,
                    title = cleanTitle,
                    fileName = fileName,
                    mimeType = "text/plain",
                    extension = "txt",
                    sizeBytes = sizeBytes,
                    sha256Hash = sha256,
                    versionNumber = 1,
                    providerSource = "Direct Text Entry",
                    localFilePath = encryptedFile.absolutePath,
                    sourceUri = "",
                    confidentiality = confidentiality.name,
                    state = if (pinOffline) DocumentState.PINNED_OFFLINE.name else DocumentState.INDEXED.name,
                    pinnedOffline = pinOffline,
                    parserUsed = "UTF-8 Text Parser v2",
                    pageCount = 1,
                    chunkCount = chunks.size,
                    extractedPreview = cleanBody.take(800),
                    extractionWarning = null,
                    ocrDerived = false,
                    createdAt = now,
                    updatedAt = now
                )

                database.withTransaction {
                    documentDao.upsertDocument(entity)
                    documentDao.upsertDocumentVersion(
                        DocumentVersionEntity(
                            id = IdGenerator.newId(),
                            documentId = docId,
                            matterId = matterId,
                            versionNumber = 1,
                            sha256Hash = sha256,
                            sizeBytes = sizeBytes,
                            providerSource = "Direct Text Entry",
                            note = "Direct text entry",
                            createdAt = now
                        )
                    )
                    documentDao.insertChunks(chunks)
                    auditDao.insertAuditEvent(
                        AuditEventEntity(
                            id = IdGenerator.newId(),
                            matterId = matterId,
                            eventType = "TEXT_IMPORTED",
                            description = "Added text source '$cleanTitle' (${chunks.size} chunks)",
                            createdAt = now
                        )
                    )
                }
                documentRowSaved = true
                IngestionResult(document = entity, isDuplicate = false, chunkCount = chunks.size)
            } catch (failure: Throwable) {
                if (!documentRowSaved) encryptedFile.delete()
                throw failure
            } finally {
                plaintextBytes.fill(0)
            }
        }
    }

    suspend fun savePractitionerTranscription(
        document: DocumentEntity,
        transcribedText: String
    ): Result<DocumentEntity> = withContext(Dispatchers.IO) {
        captureResult {
            val clean = transcribedText.trim()
            require(clean.isNotEmpty()) { "Transcription cannot be empty." }
            val now = DateTimeUtils.nowMillis()
            val chunks = chunkText(
                documentId = document.id,
                documentTitle = document.fileName,
                matterId = document.matterId,
                text = clean,
                sha256Hash = document.sha256Hash,
                ocrDerived = true,
                createdAt = now
            )
            val updated = document.copy(
                chunkCount = chunks.size,
                extractedPreview = clean.take(800),
                extractionWarning = "Practitioner-entered / OCR transcription (${chunks.size} chunks) — verify against original scan.",
                ocrDerived = true,
                state = if (document.pinnedOffline) DocumentState.PINNED_OFFLINE.name else DocumentState.INDEXED.name,
                updatedAt = now
            )
            database.withTransaction {
                documentDao.deleteChunksForDocument(document.id)
                documentDao.insertChunks(chunks)
                documentDao.upsertDocument(updated)
                auditDao.insertAuditEvent(
                    AuditEventEntity(
                        id = IdGenerator.newId(),
                        matterId = document.matterId,
                        eventType = "OCR_TRANSCRIPTION_SAVED",
                        description = "Indexed practitioner/OCR transcription for '${document.fileName}' (${chunks.size} chunks)",
                        createdAt = now
                    )
                )
            }
            updated
        }
    }

    suspend fun verifyIntegrity(document: DocumentEntity): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val file = File(document.localFilePath)
        if (!file.exists()) {
            return@withContext false to "Local cached file missing; cannot verify SHA-256."
        }
        val actualHash = runCatching {
            if (file.extension.equals("akd1", ignoreCase = true)) {
                encryptedStorage.plaintextSha256(file)
            } else {
                file.inputStream().use { KeystoreCryptoManager.sha256Stream(it) }
            }
        }.getOrElse { error ->
            val msg = "Integrity verification failed: ${error.message ?: "encrypted file could not be authenticated"}"
            auditDao.insertAuditEvent(
                AuditEventEntity(
                    id = IdGenerator.newId(),
                    matterId = document.matterId,
                    eventType = "INTEGRITY_FAILED",
                    description = "${document.fileName}: $msg",
                    createdAt = DateTimeUtils.nowMillis()
                )
            )
            return@withContext false to msg
        }
        val matches = actualHash.equals(document.sha256Hash, ignoreCase = true)
        val msg = if (matches) {
            "SHA-256 verified (${actualHash.take(16)}...)"
        } else {
            "Integrity mismatch! Expected ${document.sha256Hash.take(12)}, found ${actualHash.take(12)}"
        }
        auditDao.insertAuditEvent(
            AuditEventEntity(
                id = IdGenerator.newId(),
                matterId = document.matterId,
                eventType = if (matches) "INTEGRITY_VERIFIED" else "INTEGRITY_FAILED",
                description = "${document.fileName}: $msg",
                createdAt = DateTimeUtils.nowMillis()
            )
        )
        matches to msg
    }

    suspend fun deleteLocalCacheOnly(document: DocumentEntity) = withContext(Dispatchers.IO) {
        val localFile = document.localFilePath.takeIf { it.isNotBlank() }?.let(::File)
        val now = DateTimeUtils.nowMillis()
        database.withTransaction {
            documentDao.deleteChunksForDocument(document.id)
            documentDao.upsertDocument(
                document.copy(
                    localFilePath = "",
                    pinnedOffline = false,
                    chunkCount = 0,
                    state = if (document.providerSource.contains("Drive", true) ||
                        document.providerSource.contains("S3", true) ||
                        document.providerSource.contains("Dropbox", true)
                    ) DocumentState.CLOUD_ONLY.name else DocumentState.STALE.name,
                    updatedAt = now
                )
            )
            auditDao.insertAuditEvent(
                AuditEventEntity(
                    id = IdGenerator.newId(),
                    matterId = document.matterId,
                    eventType = "LOCAL_CACHE_DELETED",
                    description = "Deleted local cached copy and index chunks for ${document.fileName}",
                    createdAt = now
                )
            )
        }
        // Database state is committed first; a failed file deletion leaves only an orphan
        // that the startup unreferenced-vault cleanup can safely identify.
        localFile?.delete()
    }

    data class ExtractionOutcome(
        val text: String,
        val parserName: String,
        val pageCount: Int,
        val warning: String?,
        val ocrDerived: Boolean = false,
        val supportLevel: FormatSupportLevel = FormatSupportLevel.FULL_TEXT,
        val pdfPageTexts: Map<Int, String> = emptyMap(),
        val pdfPagesRequiringOcr: List<Int> = emptyList()
    )

    fun extractFileForTest(file: File, ext: String, mimeType: String): ExtractionOutcome =
        extractTextSafely(file, ext, mimeType)

    private fun extractTextSafely(file: File, ext: String, mimeType: String): ExtractionOutcome {
        return when {
            ext == "rtf" || mimeType == "application/rtf" -> extractRtf(file)
            ext in setOf("txt", "md", "csv", "json", "log", "html", "htm") || mimeType.startsWith("text/") -> {
                val content = file.bufferedReader(Charsets.UTF_8).use { reader ->
                    val sb = StringBuilder()
                    val buf = CharArray(8192)
                    var total = 0
                    val maxChars = 512_000
                    while (total < maxChars) {
                        val read = reader.read(buf)
                        if (read == -1) break
                        sb.append(buf, 0, read)
                        total += read
                    }
                    sb.toString()
                }
                val cleanText = if (ext == "html" || ext == "htm") stripHtmlTags(content) else content
                ExtractionOutcome(
                    text = cleanText.trim(),
                    parserName = "Streaming UTF-8 Parser v2",
                    pageCount = 1,
                    warning = if (file.length() > 512_000) "File truncated at 512 KB text ceiling for 4 GB device safety." else null
                )
            }
            ext == "docx" -> extractDocxXml(file)
            ext == "xlsx" -> extractXlsxXml(file)
            ext == "pptx" -> extractPptxXml(file)
            ext == "pdf" -> inspectPdf(file)
            ext in setOf("doc", "xls", "ppt") -> ExtractionOutcome(
                text = "",
                parserName = "Legacy OLE2 Detector",
                pageCount = 0,
                warning = "Legacy binary '.$ext' (OLE2) is not supported without conversion to .${ext}x or PDF. Original digest preserved.",
                supportLevel = FormatSupportLevel.UNSUPPORTED_LEGACY_BINARY
            )
            isImageExt(ext) || mimeType.startsWith("image/") -> inspectImage(file, ext)
            else -> ExtractionOutcome(
                text = "",
                parserName = "Unsupported Format Handler",
                pageCount = 0,
                warning = "Format '.$ext' has no validated native extractor configured. Original file hash preserved.",
                supportLevel = FormatSupportLevel.UNSUPPORTED_LEGACY_BINARY
            )
        }
    }

    private suspend fun extractTextWithOcr(file: File, ext: String, mimeType: String): ExtractionOutcome {
        val initial = extractTextSafely(file, ext, mimeType)

        if (ext == "pdf") {
            val hasPagesNeedingOcr = initial.pdfPagesRequiringOcr.isNotEmpty()
            val parserFallbackRequiresOcr =
                initial.supportLevel == FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED &&
                    initial.pageCount > 0 &&
                    initial.pdfPageTexts.isEmpty()
            if ((!hasPagesNeedingOcr && !parserFallbackRequiresOcr) || !ocrEngine.isAvailableOffline) {
                return initial
            }
            return extractPdfWithOcr(file, initial)
        }

        if (!ocrEngine.isAvailableOffline || initial.supportLevel != FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED) {
            return initial
        }
        return when {
            isImageExt(ext) || mimeType.startsWith("image/") -> {
                val result = ocrEngine.recogniseImage(file)
                result.fold(
                    onSuccess = { ocr ->
                        if (ocr.text.isBlank()) {
                            initial.copy(warning = "Offline OCR completed but found no readable text. Compare the original image manually.")
                        } else {
                            ExtractionOutcome(
                                text = ocr.text,
                                parserName = ocr.engineName,
                                pageCount = 1,
                                warning = "OCR-derived text. Verify all names, figures, dates and punctuation against the original image.",
                                ocrDerived = true,
                                supportLevel = FormatSupportLevel.FULL_TEXT
                            )
                        }
                    },
                    onFailure = { error ->
                        initial.copy(warning = "${initial.warning} Offline OCR failed: ${error.message ?: "unknown error"}.")
                    }
                )
            }
            else -> initial
        }
    }

    private suspend fun extractPdfWithOcr(file: File, initial: ExtractionOutcome): ExtractionOutcome {
        return runCatching {
            val pageTexts = initial.pdfPageTexts.toMutableMap()
            val pagesWithoutReadableText = mutableListOf<Int>()
            var ocrProcessedPages = 0
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val pageLimit = minOf(renderer.pageCount, MAX_PDF_PAGES_PER_IMPORT)
                    val pagesToOcr = when {
                        initial.pdfPagesRequiringOcr.isNotEmpty() ->
                            initial.pdfPagesRequiringOcr.filter { it in 1..pageLimit }.toSet()
                        initial.pdfPageTexts.isEmpty() &&
                            initial.supportLevel == FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED ->
                            (1..pageLimit).toSet()
                        else -> emptySet()
                    }
                    for (pageNumber in pagesToOcr.sorted()) {
                        val page = renderer.openPage(pageNumber - 1)
                        try {
                            val scale = minOf(2.5f, 2400f / maxOf(page.width, page.height).toFloat())
                            val width = (page.width * scale).toInt().coerceAtLeast(1)
                            val height = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            try {
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val result = ocrEngine.recogniseBitmap(bitmap).getOrThrow()
                                if (result.text.isNotBlank()) {
                                    pageTexts[pageNumber] = result.text.trim()
                                } else {
                                    pagesWithoutReadableText += pageNumber
                                }
                            } finally {
                                bitmap.recycle()
                            }
                        } finally {
                            page.close()
                        }
                        ocrProcessedPages++
                    }
                }
            }

            val text = pageTexts.toSortedMap().entries.joinToString("\n\n") { (pageNumber, pageText) ->
                "[Page $pageNumber]\n$pageText"
            }.trim()
            val reviewedPageCount = (initial.pdfPageTexts.keys + initial.pdfPagesRequiringOcr).distinct().size
            val effectivePageCount = initial.pageCount.takeIf { it > 0 } ?: reviewedPageCount
            val baseSupport = pdfOcrSupportLevel(
                totalPages = effectivePageCount,
                processedPages = reviewedPageCount,
                pagesWithoutReadableText = pagesWithoutReadableText.size
            )
            val finalSupport = if (initial.supportLevel == FormatSupportLevel.PARTIAL_TEXT) {
                FormatSupportLevel.PARTIAL_TEXT
            } else baseSupport
            val warning = buildString {
                if (ocrProcessedPages > 0) {
                    append("Offline OCR was used on $ocrProcessedPages page(s). Verify OCR-derived passages against the original PDF.")
                }
                if (pagesWithoutReadableText.isNotEmpty()) {
                    if (isNotEmpty()) append(" ")
                    append("No readable text was detected on page(s): ")
                    append(pagesWithoutReadableText.joinToString(", "))
                    append(". Review those original pages manually.")
                }
                if (effectivePageCount > reviewedPageCount) {
                    if (isNotEmpty()) append(" ")
                    append("Only $reviewedPageCount of $effectivePageCount pages were processed; remaining pages require separate review.")
                }
                if (initial.warning != null && !initial.warning.contains("page(s) require offline OCR")) {
                    if (isNotEmpty()) append(" ")
                    append(initial.warning)
                }
            }.ifBlank { null }

            ExtractionOutcome(
                text = text,
                parserName = if (ocrProcessedPages > 0) "PDFBox Android + PdfRenderer + ${ocrEngine.engineName}" else initial.parserName,
                pageCount = initial.pageCount,
                warning = warning,
                ocrDerived = initial.ocrDerived || ocrProcessedPages > 0,
                supportLevel = finalSupport,
                pdfPageTexts = pageTexts,
                pdfPagesRequiringOcr = pagesWithoutReadableText
            )
        }.getOrElse { error ->
            initial.copy(
                warning = "Offline PDF OCR failed: ${error.message ?: "unknown error"}. Original PDF retained; manual transcription remains available.",
                ocrDerived = true,
                supportLevel = FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED
            )
        }
    }

    private fun isImageExt(ext: String): Boolean = ext in setOf("jpg", "jpeg", "png", "webp", "bmp")

    private fun inspectImage(file: File, ext: String): ExtractionOutcome {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val dims = if (opts.outWidth > 0 && opts.outHeight > 0) "${opts.outWidth}x${opts.outHeight}px" else "unknown dimensions"
        return ExtractionOutcome(
            text = "",
            parserName = "Image Metadata Inspector ($ext)",
            pageCount = 1,
            warning = "Image ($dims) requires on-device OCR (${ocrEngine.engineName}). Use 'Add OCR / Transcription' in Library to index text.",
            ocrDerived = true,
            supportLevel = FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED
        )
    }

    private fun extractRtf(file: File): ExtractionOutcome {
        return try {
            val raw = file.readText(Charsets.ISO_8859_1).take(512_000)
            val cleaned = stripRtfControls(raw)
            ExtractionOutcome(
                text = cleaned,
                parserName = "RTF Control Stripper v1",
                pageCount = (cleaned.length / 2200).coerceAtLeast(1),
                warning = if (cleaned.isBlank()) "RTF file contained no extractable text." else null
            )
        } catch (t: Throwable) {
            ExtractionOutcome("", "RTF Control Stripper v1", 0, "RTF parsing failed: ${t.message}")
        }
    }

    fun stripRtfControls(rtf: String): String {
        val withoutDestinations = rtf.replace(
            Regex("\\{\\\\\\*\\\\[^}]+\\}|\\{\\\\(fonttbl|colortbl|stylesheet|info)[^}]*\\}"),
            " "
        )
        return withoutDestinations
            .replace(Regex("\\\\par\\b|\\\\line\\b"), "\n")
            .replace(Regex("\\\\tab\\b"), "\t")
            .replace(Regex("\\\\'[0-9a-fA-F]{2}"), "")
            .replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
            .replace("{", "")
            .replace("}", "")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun createSafeXmlParser(stream: InputStream): XmlPullParser {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, "UTF-8")
        return parser
    }

    private fun xmlLocalName(name: String): String = name.substringAfterLast(':')

    private fun appendOfficeText(target: StringBuilder, value: String) {
        require(value.length <= MAX_OFFICE_EXTRACTED_TEXT_CHARS - target.length) {
            "Office document extracted text exceeds the supported safety limit."
        }
        target.append(value)
    }

    private fun extractXlsxXml(file: File): ExtractionOutcome {
        val parserName = "XLSX OpenXML bounded cell extractor v2"
        return try {
            val sharedStrings = mutableListOf<String>()
            var sharedStringsSeen = false
            forEachBoundedZipEntry(file) { name, stream ->
                if (name == "xl/sharedStrings.xml") {
                    check(!sharedStringsSeen) { "XLSX contains duplicate shared-string tables." }
                    sharedStringsSeen = true
                    sharedStrings.addAll(parseSharedStrings(stream))
                }
            }

            val sheets = mutableListOf<Pair<Int, String>>()
            forEachBoundedZipEntry(file) { name, stream ->
                val match = Regex("^xl/worksheets/sheet(\\d+)\\.xml$").matchEntire(name)
                if (match != null) {
                    val sheetNumber = match.groupValues[1].toIntOrNull()
                        ?: error("XLSX worksheet filename has an invalid index.")
                    check(sheets.none { it.first == sheetNumber }) {
                        "XLSX contains duplicate worksheet entries."
                    }
                    sheets += sheetNumber to parseXlsxSheetXml(stream, sharedStrings)
                }
            }

            val output = StringBuilder()
            sheets.sortedBy { it.first }.forEach { (sheetNumber, rows) ->
                appendOfficeText(output, "[Sheet $sheetNumber]\n")
                appendOfficeText(output, rows)
                appendOfficeText(output, "\n")
            }
            val text = output.toString().trim()
            ExtractionOutcome(
                text = text,
                parserName = parserName,
                pageCount = sheets.size,
                warning = when {
                    sheets.isEmpty() -> "XLSX contains no recognised worksheet XML entries."
                    text.isBlank() -> "XLSX workbook contained no readable cell text."
                    else -> null
                },
                supportLevel = FormatSupportLevel.STRUCTURE_AND_TEXT
            )
        } catch (failure: Exception) {
            ExtractionOutcome(
                text = "",
                parserName = parserName,
                pageCount = 0,
                warning = "XLSX extraction failed safely: ${failure.message ?: "invalid or oversized archive"}"
            )
        }
    }

    private fun parseSharedStrings(stream: InputStream): List<String> {
        val result = mutableListOf<String>()
        val parser = createSafeXmlParser(stream)
        var current = StringBuilder()
        var inSharedString = false
        var totalCharacters = 0
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (xmlLocalName(parser.name) == "si") {
                    check(result.size < 100_000) { "XLSX shared-string table contains too many values." }
                    inSharedString = true
                    current = StringBuilder()
                }
                XmlPullParser.TEXT -> if (inSharedString) {
                    val value = parser.text.orEmpty()
                    check(value.length <= MAX_OFFICE_EXTRACTED_TEXT_CHARS - totalCharacters) {
                        "XLSX shared-string table exceeds the extracted-text limit."
                    }
                    current.append(value)
                    totalCharacters += value.length
                }
                XmlPullParser.END_TAG -> if (xmlLocalName(parser.name) == "si") {
                    result += current.toString()
                    inSharedString = false
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseXlsxSheetXml(stream: InputStream, sharedStrings: List<String>): String {
        val output = StringBuilder()
        val parser = createSafeXmlParser(stream)
        var currentRef = ""
        var currentType = ""
        var readingValue = false
        var readingInlineText = false
        var rowEntries = mutableListOf<String>()
        var rowCharacters = 0
        var event = parser.eventType

        fun addCell(value: String) {
            if (value.isBlank()) return
            val cell = "$currentRef:$value"
            check(cell.length <= MAX_OFFICE_EXTRACTED_TEXT_CHARS - output.length - rowCharacters) {
                "XLSX worksheet text exceeds the extracted-text limit."
            }
            rowEntries += cell
            rowCharacters += cell.length
        }

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (xmlLocalName(parser.name)) {
                    "row" -> {
                        rowEntries = mutableListOf()
                        rowCharacters = 0
                    }
                    "c" -> {
                        currentRef = parser.getAttributeValue(null, "r").orEmpty()
                        currentType = parser.getAttributeValue(null, "t").orEmpty()
                    }
                    "v" -> readingValue = true
                    "t" -> if (currentType == "inlineStr") readingInlineText = true
                }
                XmlPullParser.TEXT -> {
                    val value = parser.text.orEmpty()
                    if (readingValue) {
                        val resolved = if (currentType == "s") {
                            sharedStrings.getOrNull(value.toIntOrNull() ?: -1).orEmpty()
                        } else value
                        addCell(resolved)
                    } else if (readingInlineText) {
                        addCell(value)
                    }
                }
                XmlPullParser.END_TAG -> when (xmlLocalName(parser.name)) {
                    "v" -> readingValue = false
                    "t" -> readingInlineText = false
                    "c" -> {
                        currentRef = ""
                        currentType = ""
                    }
                    "row" -> if (rowEntries.isNotEmpty()) {
                        appendOfficeText(output, rowEntries.joinToString(" | "))
                        appendOfficeText(output, "\n")
                        rowEntries = mutableListOf()
                        rowCharacters = 0
                    }
                }
            }
            event = parser.next()
        }
        return output.toString().trim()
    }

    private fun extractPptxXml(file: File): ExtractionOutcome {
        val parserName = "PPTX OpenXML bounded slide extractor v2"
        return try {
            val slides = mutableListOf<Pair<Int, String>>()
            var slideCount = 0
            var totalSlideCharacters = 0

            forEachBoundedZipEntry(file) { name, stream ->
                val match = Regex("^ppt/slides/slide(\\d+)\\.xml$").matchEntire(name)
                if (match != null) {
                    val slideNumber = match.groupValues[1].toIntOrNull()
                        ?: error("PPTX slide filename has an invalid index.")
                    check(slides.none { it.first == slideNumber }) {
                        "PPTX contains duplicate slide entries."
                    }
                    slideCount += 1
                    val text = extractXmlTextNodes(stream)
                    check(text.length <= MAX_OFFICE_EXTRACTED_TEXT_CHARS - totalSlideCharacters) {
                        "PPTX extracted text exceeds the supported safety limit."
                    }
                    totalSlideCharacters += text.length
                    if (text.isNotBlank()) slides += slideNumber to text
                }
            }

            val combined = slides.sortedBy { it.first }
                .joinToString("\n\n") { (number, body) -> "[Slide $number]\n$body" }
                .also {
                    require(it.length <= MAX_OFFICE_EXTRACTED_TEXT_CHARS) {
                        "PPTX extracted text exceeds the supported safety limit."
                    }
                }
                .trim()

            ExtractionOutcome(
                text = combined,
                parserName = parserName,
                pageCount = slideCount,
                warning = when {
                    slideCount == 0 -> "PPTX contains no recognised slide XML entries."
                    combined.isBlank() -> "PPTX contained no extractable slide text."
                    else -> null
                },
                supportLevel = FormatSupportLevel.STRUCTURE_AND_TEXT
            )
        } catch (failure: Exception) {
            ExtractionOutcome(
                text = "",
                parserName = parserName,
                pageCount = 0,
                warning = "PPTX extraction failed safely: ${failure.message ?: "invalid or oversized archive"}"
            )
        }
    }

    private fun extractXmlTextNodes(stream: InputStream): String {
        val output = StringBuilder()
        val parser = createSafeXmlParser(stream)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (xmlLocalName(parser.name) == "p" && output.isNotEmpty()) {
                    appendOfficeText(output, "\n")
                }
                XmlPullParser.TEXT -> if (!parser.text.isNullOrBlank()) {
                    appendOfficeText(output, parser.text)
                    appendOfficeText(output, " ")
                }
            }
            event = parser.next()
        }
        return output.toString().replace(Regex("[ ]+"), " ").trim()
    }

    private fun verifyMagicMime(file: File, ext: String, declaredMime: String): String {
        val header = ByteArray(8)
        val read = file.inputStream().use { it.read(header) }
        if (read < 4) return declaredMime
        return when {
            header[0] == 0x25.toByte() && header[1] == 0x50.toByte() && header[2] == 0x44.toByte() && header[3] == 0x46.toByte() ->
                "application/pdf"
            header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() && header[2] == 0x03.toByte() ->
                inferMime(ext)
            header[0] == 0x7B.toByte() && header[1] == 0x5C.toByte() && header[2] == 0x72.toByte() ->
                "application/rtf"
            else -> declaredMime
        }
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = "document"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    private fun inferMime(ext: String): String = when (ext) {
        "pdf" -> "application/pdf"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "rtf" -> "application/rtf"
        "txt" -> "text/plain"
        "md" -> "text/markdown"
        "csv" -> "text/csv"
        "html", "htm" -> "text/html"
        "json" -> "application/json"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        else -> "application/octet-stream"
    }

    private fun stripHtmlTags(html: String): String {
        return html
            .replace(Regex("<script[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[^>]*>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractDocxXml(file: File): ExtractionOutcome {
        val parserName = "DOCX OpenXML bounded document extractor v3"
        return try {
            val output = StringBuilder()
            var documentXmlSeen = false

            forEachBoundedZipEntry(file) { name, stream ->
                if (name == "word/document.xml") {
                    check(!documentXmlSeen) { "DOCX contains duplicate document.xml entries." }
                    documentXmlSeen = true
                    val parser = createSafeXmlParser(stream)
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        when (event) {
                            XmlPullParser.START_TAG -> if (
                                xmlLocalName(parser.name) == "p" && output.isNotEmpty()
                            ) appendOfficeText(output, "\n")
                            XmlPullParser.TEXT -> appendOfficeText(output, parser.text.orEmpty())
                        }
                        event = parser.next()
                    }
                }
            }

            val text = output.toString().trim()
            ExtractionOutcome(
                text = text,
                parserName = parserName,
                // DOCX physical pagination is renderer-dependent; zero means unknown.
                pageCount = 0,
                warning = when {
                    !documentXmlSeen -> "DOCX is missing word/document.xml."
                    text.isBlank() -> "DOCX contained no extractable body text."
                    else -> null
                },
                supportLevel = FormatSupportLevel.STRUCTURE_AND_TEXT
            )
        } catch (failure: Exception) {
            ExtractionOutcome(
                text = "",
                parserName = parserName,
                pageCount = 0,
                warning = "DOCX extraction failed safely: ${failure.message ?: "invalid or oversized archive"}"
            )
        }
    }

    private fun inspectPdf(file: File): ExtractionOutcome {
        var fallbackPageCount = 0
        return try {
            require(file.length() in 1L..MAX_PDF_INPUT_BYTES) {
                "PDF exceeds the supported ${MAX_PDF_INPUT_BYTES / (1024L * 1024L)} MB input limit."
            }
            val availableScratchBytes = context.cacheDir.usableSpace - PDF_CACHE_RESERVE_BYTES
            val scratchLimit = minOf(MAX_PDF_SCRATCH_BYTES, availableScratchBytes)
            require(scratchLimit >= 8L * 1024L * 1024L) {
                "Not enough app-private cache space for bounded PDF parsing; OCR/manual review is required."
            }

            PdfBoxAndroidRuntime.ensureInitialized(context)
            PDDocument.load(
                file,
                MemoryUsageSetting.setupTempFileOnly(scratchLimit).setTempDir(context.cacheDir)
            ).use { document ->
                val pageCount = document.numberOfPages
                fallbackPageCount = pageCount
                val pageLimit = minOf(pageCount, MAX_PDF_PAGES_PER_IMPORT)
                val pageTexts = linkedMapOf<Int, String>()
                val pagesRequiringOcr = mutableListOf<Int>()
                var totalExtractedCharacters = 0
                var textLimitReached = false

                for (pageNumber in 1..pageLimit) {
                    val remainingChars = MAX_PDF_EXTRACTED_TEXT_CHARS - totalExtractedCharacters
                    if (remainingChars <= 0) {
                        textLimitReached = true
                        break
                    }
                    val writer = BoundedPdfTextWriter(remainingChars)
                    val stripper = PDFTextStripper().apply {
                        setSortByPosition(true)
                        setStartPage(pageNumber)
                        setEndPage(pageNumber)
                    }
                    stripper.writeText(document, writer)
                    val pageText = writer.text().trim()
                    if (pageText.isBlank()) {
                        pagesRequiringOcr += pageNumber
                    } else {
                        pageTexts[pageNumber] = pageText
                        totalExtractedCharacters += pageText.length
                    }
                    if (writer.wasTruncated) {
                        textLimitReached = true
                        break
                    }
                }

                val processedPageCount = pageTexts.size + pagesRequiringOcr.size
                val pageCeilingReached = pageCount > pageLimit
                val incomplete = pageCeilingReached || textLimitReached || processedPageCount < pageCount
                val supportLevel = when {
                    incomplete -> FormatSupportLevel.PARTIAL_TEXT
                    pagesRequiringOcr.isNotEmpty() -> FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED
                    else -> FormatSupportLevel.FULL_TEXT
                }
                val warning = buildString {
                    if (pagesRequiringOcr.isNotEmpty()) {
                        append("Pages without a selectable text layer require offline OCR: ")
                        append(pagesRequiringOcr.joinToString(", "))
                        append(".")
                    }
                    if (pageCeilingReached) {
                        if (isNotEmpty()) append(" ")
                        append("Only the first $pageLimit of $pageCount pages were parsed; remaining pages require separate review.")
                    }
                    if (textLimitReached) {
                        if (isNotEmpty()) append(" ")
                        append("Text extraction stopped at the bounded $MAX_PDF_EXTRACTED_TEXT_CHARS-character limit.")
                    }
                    if (pageCount == 0) append("PDF contains no pages.")
                }.ifBlank { null }

                val pageText = pageTexts.entries.joinToString("\n\n") { (number, content) ->
                    "[Page $number]\n$content"
                }
                ExtractionOutcome(
                    text = pageText,
                    parserName = "PDFBox-Android 2.0.27.0 page-aware text extractor",
                    pageCount = pageCount,
                    warning = warning,
                    supportLevel = supportLevel,
                    pdfPageTexts = pageTexts,
                    pdfPagesRequiringOcr = pagesRequiringOcr
                )
            }
        } catch (failure: Exception) {
            if (fallbackPageCount == 0) {
                fallbackPageCount = runCatching {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { it.pageCount }
                    }
                }.getOrDefault(0)
            }
            val ocrPages = (1..minOf(fallbackPageCount, MAX_PDF_PAGES_PER_IMPORT)).toList()
            ExtractionOutcome(
                text = "",
                parserName = "PDFBox-Android page-aware parser (fallback required)",
                pageCount = fallbackPageCount,
                warning = "Selectable-text PDF parsing could not complete safely (${failure.message ?: failure.javaClass.simpleName}). Offline OCR/manual review is required; no page locator is inferred from raw PDF bytes.",
                supportLevel = FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED,
                pdfPagesRequiringOcr = ocrPages
            )
        }
    }

    internal fun chunkText(
        documentId: String,
        documentTitle: String,
        matterId: String?,
        text: String,
        sha256Hash: String,
        ocrDerived: Boolean,
        createdAt: Long
    ): List<DocumentChunkEntity> {
        data class LocatedParagraph(val text: String, val pageNumber: Int)

        val locatedParagraphs = mutableListOf<LocatedParagraph>()
        var currentSourcePage = 0
        val pageMarker = Regex("^\\[Page\\s+(\\d+)]$")

        text.split(Regex("\\n\\s*\\n|\\r\\n\\r\\n")).forEach { rawBlock ->
            val block = rawBlock.trim()
            if (block.isBlank()) return@forEach

            val lines = block.lines()
            val marker = pageMarker.matchEntire(lines.firstOrNull().orEmpty().trim())
            val paragraphText = if (marker != null) {
                currentSourcePage = marker.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: 0
                lines.drop(1).joinToString("\n").trim()
            } else {
                block
            }

            if (paragraphText.startsWith("[OCR LIMIT]")) return@forEach
            if (paragraphText.isNotBlank()) {
                locatedParagraphs += LocatedParagraph(paragraphText, currentSourcePage)
            }
        }

        val chunks = mutableListOf<DocumentChunkEntity>()
        if (locatedParagraphs.isEmpty()) return chunks

        val buffer = StringBuilder()
        var bufferPageNumber = locatedParagraphs.first().pageNumber
        var paragraphStart = 1
        var nextParagraphNumber = 1
        var chunkIndex = 0

        fun flushChunk() {
            if (buffer.isEmpty()) return
            chunks += DocumentChunkEntity(
                chunkId = IdGenerator.newId(),
                documentId = documentId,
                documentTitle = documentTitle,
                matterId = matterId,
                chunkIndex = chunkIndex,
                pageNumber = bufferPageNumber,
                paragraphStart = paragraphStart,
                paragraphEnd = (nextParagraphNumber - 1).coerceAtLeast(paragraphStart),
                headingPath = "Extracted block ${chunkIndex + 1}",
                content = buffer.toString().trim(),
                sha256Hash = sha256Hash,
                ocrDerived = ocrDerived,
                createdAt = createdAt
            )
            chunkIndex += 1
            buffer.clear()
            paragraphStart = nextParagraphNumber
        }

        for (paragraph in locatedParagraphs) {
            if (
                buffer.isNotEmpty() &&
                (bufferPageNumber != paragraph.pageNumber || buffer.length + paragraph.text.length > 900)
            ) {
                flushChunk()
            }

            if (buffer.isEmpty()) {
                bufferPageNumber = paragraph.pageNumber
                paragraphStart = nextParagraphNumber
            } else {
                buffer.append("\n\n")
            }
            buffer.append(paragraph.text)
            nextParagraphNumber += 1
        }
        flushChunk()
        return chunks
    }

}
