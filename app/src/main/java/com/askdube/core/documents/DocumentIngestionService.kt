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
import java.util.zip.ZipInputStream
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
    STRUCTURE_AND_TEXT,
    METADATA_ONLY_OCR_REQUIRED,
    UNSUPPORTED_LEGACY_BINARY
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
                    extraction.supportLevel == FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED ||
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
        val supportLevel: FormatSupportLevel = FormatSupportLevel.FULL_TEXT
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
            ext == "pdf" -> extractPdfWithOcr(file, initial)
            else -> initial
        }
    }

    private suspend fun extractPdfWithOcr(file: File, initial: ExtractionOutcome): ExtractionOutcome {
        return runCatching {
            val pageTexts = mutableListOf<String>()
            var processedPages = 0
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val pageLimit = minOf(renderer.pageCount, 100)
                    for (pageIndex in 0 until pageLimit) {
                        val page = renderer.openPage(pageIndex)
                        try {
                            val scale = minOf(2.5f, 2400f / maxOf(page.width, page.height).toFloat())
                            val width = (page.width * scale).toInt().coerceAtLeast(1)
                            val height = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            try {
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val result = ocrEngine.recogniseBitmap(bitmap).getOrThrow()
                                if (result.text.isNotBlank()) {
                                    pageTexts += "[Page ${pageIndex + 1}]\n${result.text.trim()}"
                                }
                            } finally {
                                bitmap.recycle()
                            }
                        } finally {
                            page.close()
                        }
                        processedPages += 1
                    }
                    if (renderer.pageCount > pageLimit) {
                        pageTexts += "[OCR LIMIT]\nOnly the first $pageLimit of ${renderer.pageCount} pages were OCR-processed. Remaining pages require separate review."
                    }
                }
            }
            val text = pageTexts.joinToString("\n\n").trim()
            if (text.isBlank()) {
                initial.copy(
                    warning = "Offline OCR processed $processedPages page(s) but found no readable text. Verify the original scan manually.",
                    ocrDerived = true
                )
            } else {
                ExtractionOutcome(
                    text = text,
                    parserName = "Android PdfRenderer + ${ocrEngine.engineName}",
                    pageCount = initial.pageCount,
                    warning = "OCR-derived text from $processedPages page(s). Verify every extracted passage against the original PDF.",
                    ocrDerived = true,
                    supportLevel = FormatSupportLevel.FULL_TEXT
                )
            }
        }.getOrElse { error ->
            initial.copy(
                warning = "Offline PDF OCR failed: ${error.message ?: "unknown error"}. Original PDF retained; manual transcription remains available.",
                ocrDerived = true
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

    private fun extractXlsxXml(file: File): ExtractionOutcome {
        return try {
            val sharedStrings = mutableListOf<String>()
            val sheetEntries = mutableListOf<Pair<String, String>>()

            ZipInputStream(file.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (name == "xl/sharedStrings.xml") {
                        sharedStrings.addAll(parseSharedStrings(zis))
                    } else if (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
                        val xml = zis.bufferedReader(Charsets.UTF_8).readText()
                        sheetEntries.add(name.substringAfterLast('/').removeSuffix(".xml") to xml)
                    }
                    entry = zis.nextEntry
                }
            }

            val sb = StringBuilder()
            sheetEntries.sortedBy { it.first }.forEach { (sheetName, xml) ->
                sb.appendLine("[$sheetName]")
                val parsedRows = parseXlsxSheetXml(xml, sharedStrings)
                sb.appendLine(parsedRows)
                sb.appendLine()
            }
            val text = sb.toString().trim()
            ExtractionOutcome(
                text = text,
                parserName = "XLSX OpenXML Cell Extractor v1",
                pageCount = sheetEntries.size.coerceAtLeast(1),
                warning = if (text.isBlank()) "XLSX workbook contained no readable cell text." else null,
                supportLevel = FormatSupportLevel.STRUCTURE_AND_TEXT
            )
        } catch (t: Throwable) {
            ExtractionOutcome("", "XLSX OpenXML Cell Extractor v1", 0, "XLSX extraction failed: ${t.message}")
        }
    }

    private fun parseSharedStrings(stream: InputStream): List<String> {
        val result = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(stream, "UTF-8")
        var current = StringBuilder()
        var inSi = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "si") {
                    inSi = true
                    current = StringBuilder()
                }
                XmlPullParser.TEXT -> if (inSi) current.append(parser.text)
                XmlPullParser.END_TAG -> if (parser.name == "si") {
                    result.add(current.toString())
                    inSi = false
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseXlsxSheetXml(xml: String, sharedStrings: List<String>): String {
        val sb = StringBuilder()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(xml.reader())
        var currentRef = ""
        var currentType = ""
        var readingVal = false
        var readingInline = false
        var rowEntries = mutableListOf<String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> rowEntries = mutableListOf()
                    "c" -> {
                        currentRef = parser.getAttributeValue(null, "r").orEmpty()
                        currentType = parser.getAttributeValue(null, "t").orEmpty()
                    }
                    "v" -> readingVal = true
                    "t" -> if (currentType == "inlineStr") readingInline = true
                }
                XmlPullParser.TEXT -> {
                    val txt = parser.text.orEmpty()
                    if (readingVal) {
                        val resolved = if (currentType == "s") {
                            sharedStrings.getOrNull(txt.toIntOrNull() ?: -1).orEmpty()
                        } else txt
                        if (resolved.isNotBlank()) rowEntries.add("$currentRef:$resolved")
                    } else if (readingInline && txt.isNotBlank()) {
                        rowEntries.add("$currentRef:$txt")
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> readingVal = false
                    "t" -> readingInline = false
                    "row" -> if (rowEntries.isNotEmpty()) sb.appendLine(rowEntries.joinToString(" | "))
                }
            }
            event = parser.next()
        }
        return sb.toString().trim()
    }

    private fun extractPptxXml(file: File): ExtractionOutcome {
        return try {
            val slides = mutableListOf<Pair<Int, String>>()
            ZipInputStream(file.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (name.startsWith("ppt/slides/slide") && name.endsWith(".xml")) {
                        val slideNum = Regex("slide(\\d+)\\.xml").find(name)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                        val text = extractXmlTextNodes(zis.bufferedReader(Charsets.UTF_8).readText())
                        if (text.isNotBlank()) slides.add(slideNum to text)
                    }
                    entry = zis.nextEntry
                }
            }
            val combined = slides.sortedBy { it.first }
                .joinToString("\n\n") { (num, body) -> "[Slide $num]\n$body" }
                .trim()
            ExtractionOutcome(
                text = combined,
                parserName = "PPTX OpenXML Slide Extractor v1",
                pageCount = slides.size.coerceAtLeast(1),
                warning = if (combined.isBlank()) "PPTX contained no extractable slide text." else null,
                supportLevel = FormatSupportLevel.STRUCTURE_AND_TEXT
            )
        } catch (t: Throwable) {
            ExtractionOutcome("", "PPTX OpenXML Slide Extractor v1", 0, "PPTX extraction failed: ${t.message}")
        }
    }

    private fun extractXmlTextNodes(xml: String): String {
        val sb = StringBuilder()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(xml.reader())
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "p" && sb.isNotEmpty()) sb.append("\n")
                XmlPullParser.TEXT -> if (!parser.text.isNullOrBlank()) sb.append(parser.text).append(" ")
            }
            event = parser.next()
        }
        return sb.toString().replace(Regex("[ ]+"), " ").trim()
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
        return try {
            val sb = StringBuilder()
            ZipInputStream(file.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        val factory = XmlPullParserFactory.newInstance()
                        val parser = factory.newPullParser()
                        parser.setInput(zis, "UTF-8")
                        var eventType = parser.eventType
                        while (eventType != XmlPullParser.END_DOCUMENT) {
                            when (eventType) {
                                XmlPullParser.START_TAG -> {
                                    if (parser.name == "p" && sb.isNotEmpty()) sb.append("\n")
                                }
                                XmlPullParser.TEXT -> {
                                    sb.append(parser.text)
                                }
                            }
                            eventType = parser.next()
                        }
                        break
                    }
                    entry = zis.nextEntry
                }
            }
            val text = sb.toString().trim()
            ExtractionOutcome(
                text = text,
                parserName = "DOCX OpenXML PullParser v2",
                pageCount = (text.length / 2200).coerceAtLeast(1),
                warning = if (text.isBlank()) "DOCX contained no extractable body text." else null,
                supportLevel = FormatSupportLevel.STRUCTURE_AND_TEXT
            )
        } catch (t: Throwable) {
            ExtractionOutcome(
                text = "",
                parserName = "DOCX OpenXML PullParser v2",
                pageCount = 0,
                warning = "DOCX extraction failed: ${t.message}"
            )
        }
    }

    private fun inspectPdf(file: File): ExtractionOutcome {
        var pageCount = 0
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageCount = renderer.pageCount
                }
            }
        } catch (t: Throwable) {
            return ExtractionOutcome(
                text = "",
                parserName = "Android PdfRenderer Inspector",
                pageCount = 0,
                warning = "PDF could not be opened (possibly password-protected or corrupted): ${t.message}",
                supportLevel = FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED
            )
        }

        val rawSample = file.inputStream().use { input ->
            val buf = ByteArray(minOf(file.length(), 262_144L).toInt())
            val read = input.read(buf)
            if (read > 0) String(buf, 0, read, Charsets.ISO_8859_1) else ""
        }
        val extractedLiterals = Regex("\\(([^()]{3,180})\\)\\s*Tj")
            .findAll(rawSample)
            .map { it.groupValues[1].replace("\\(", "(").replace("\\)", ")") }
            .joinToString(" ")
            .trim()

        val needsOcr = extractedLiterals.length < 40
        val warning = if (needsOcr) {
            "PDF has $pageCount page(s). Compressed/scanned PDF streams require on-device OCR (${ocrEngine.engineName}) or manual transcription."
        } else null

        return ExtractionOutcome(
            text = extractedLiterals,
            parserName = "Android PdfRenderer + Stream Inspector",
            pageCount = pageCount,
            warning = warning,
            supportLevel = if (needsOcr) FormatSupportLevel.METADATA_ONLY_OCR_REQUIRED else FormatSupportLevel.FULL_TEXT
        )
    }

    private fun chunkText(
        documentId: String,
        documentTitle: String,
        matterId: String?,
        text: String,
        sha256Hash: String,
        ocrDerived: Boolean,
        createdAt: Long
    ): List<DocumentChunkEntity> {
        val paragraphs = text.split(Regex("\\n\\s*\\n|\\r\\n\\r\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(text) }

        val chunks = mutableListOf<DocumentChunkEntity>()
        val buffer = StringBuilder()
        var paraStart = 1
        var currentPara = 1
        var chunkIdx = 0

        for (para in paragraphs) {
            if (buffer.length + para.length > 900 && buffer.isNotEmpty()) {
                chunks.add(
                    DocumentChunkEntity(
                        chunkId = IdGenerator.newId(),
                        documentId = documentId,
                        documentTitle = documentTitle,
                        matterId = matterId,
                        chunkIndex = chunkIdx,
                        pageNumber = (chunkIdx / 3) + 1,
                        paragraphStart = paraStart,
                        paragraphEnd = (currentPara - 1).coerceAtLeast(paraStart),
                        headingPath = "Section ${chunkIdx + 1}",
                        content = buffer.toString().trim(),
                        sha256Hash = sha256Hash,
                        ocrDerived = ocrDerived,
                        createdAt = createdAt
                    )
                )
                chunkIdx++
                buffer.clear()
                paraStart = currentPara
            }
            if (buffer.isNotEmpty()) buffer.append("\n\n")
            buffer.append(para)
            currentPara++
        }

        if (buffer.isNotEmpty()) {
            chunks.add(
                DocumentChunkEntity(
                    chunkId = IdGenerator.newId(),
                    documentId = documentId,
                    documentTitle = documentTitle,
                    matterId = matterId,
                    chunkIndex = chunkIdx,
                    pageNumber = (chunkIdx / 3) + 1,
                    paragraphStart = paraStart,
                    paragraphEnd = (currentPara - 1).coerceAtLeast(paraStart),
                    headingPath = "Section ${chunkIdx + 1}",
                    content = buffer.toString().trim(),
                    sha256Hash = sha256Hash,
                    ocrDerived = ocrDerived,
                    createdAt = createdAt
                )
            )
        }
        return chunks
    }
}
