package com.askdube.core.documents

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.askdube.core.common.DateTimeUtils
import com.askdube.core.common.IdGenerator
import com.askdube.core.database.AuditEventEntity
import com.askdube.core.database.ConfidentialityClass
import com.askdube.core.database.DocumentChunkEntity
import com.askdube.core.database.DocumentDao
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DocumentState
import com.askdube.core.database.DraftingAndResearchDao
import com.askdube.core.security.KeystoreCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class IngestionResult(
    val document: DocumentEntity,
    val isDuplicate: Boolean,
    val chunkCount: Int
)

class DocumentIngestionService(
    private val context: Context,
    private val documentDao: DocumentDao,
    private val auditDao: DraftingAndResearchDao
) {
    private val vaultDir: File by lazy {
        File(context.filesDir, "vault").apply { mkdirs() }
    }

    suspend fun importFromUri(
        uri: Uri,
        matterId: String?,
        confidentiality: ConfidentialityClass,
        pinOffline: Boolean,
        providerSource: String = "Android SAF"
    ): Result<IngestionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val (fileName, reportedSize) = queryDisplayNameAndSize(uri)
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val mimeType = context.contentResolver.getType(uri) ?: inferMime(ext)
            val docId = IdGenerator.newId()
            val destFile = File(vaultDir, "${docId}_${fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")}")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            } ?: error("Unable to open selected document stream.")

            val actualSize = destFile.length().takeIf { it > 0L } ?: reportedSize
            val sha256 = destFile.inputStream().use { KeystoreCryptoManager.sha256Stream(it) }
            val duplicate = documentDao.findByHash(sha256)

            val extraction = extractTextSafely(destFile, ext, mimeType)
            val now = DateTimeUtils.nowMillis()

            val state = when {
                extraction.warning != null && extraction.text.isBlank() && ext == "pdf" ->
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
                    ocrDerived = false,
                    createdAt = now
                )
            } else emptyList()

            val entity = DocumentEntity(
                id = docId,
                matterId = matterId,
                title = fileName.substringBeforeLast('.').ifBlank { fileName },
                fileName = fileName,
                mimeType = mimeType,
                extension = ext,
                sizeBytes = actualSize,
                sha256Hash = sha256,
                versionNumber = if (duplicate != null && duplicate.matterId == matterId) duplicate.versionNumber + 1 else 1,
                providerSource = providerSource,
                localFilePath = destFile.absolutePath,
                sourceUri = uri.toString(),
                confidentiality = confidentiality.name,
                state = state,
                pinnedOffline = pinOffline,
                parserUsed = extraction.parserName,
                pageCount = extraction.pageCount,
                chunkCount = chunks.size,
                extractedPreview = extraction.text.take(600),
                extractionWarning = extraction.warning,
                ocrDerived = false,
                createdAt = now,
                updatedAt = now
            )

            documentDao.upsertDocument(entity)
            if (chunks.isNotEmpty()) {
                documentDao.insertChunks(chunks)
            }
            auditDao.insertAuditEvent(
                AuditEventEntity(
                    id = IdGenerator.newId(),
                    matterId = matterId,
                    eventType = "DOCUMENT_IMPORTED",
                    description = "Imported $fileName (${chunks.size} indexed chunks, SHA-256 ${sha256.take(12)})",
                    createdAt = now
                )
            )
            IngestionResult(
                document = entity,
                isDuplicate = duplicate != null,
                chunkCount = chunks.size
            )
        }
    }

    suspend fun importPastedText(
        title: String,
        rawText: String,
        matterId: String?,
        confidentiality: ConfidentialityClass,
        pinOffline: Boolean
    ): Result<IngestionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = title.trim().ifEmpty { "Pasted Legal Text" }
            val cleanBody = rawText.trim()
            require(cleanBody.isNotEmpty()) { "Pasted text cannot be empty." }

            val docId = IdGenerator.newId()
            val fileName = "${cleanTitle.replace(Regex("[^A-Za-z0-9._-]"), "_")}.txt"
            val destFile = File(vaultDir, "${docId}_$fileName")
            destFile.writeText(cleanBody, Charsets.UTF_8)

            val sha256 = KeystoreCryptoManager.sha256(cleanBody.toByteArray(Charsets.UTF_8))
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
                sizeBytes = destFile.length(),
                sha256Hash = sha256,
                versionNumber = 1,
                providerSource = "Direct Text Entry",
                localFilePath = destFile.absolutePath,
                sourceUri = "",
                confidentiality = confidentiality.name,
                state = if (pinOffline) DocumentState.PINNED_OFFLINE.name else DocumentState.INDEXED.name,
                pinnedOffline = pinOffline,
                parserUsed = "UTF-8 Text Parser v1",
                pageCount = 1,
                chunkCount = chunks.size,
                extractedPreview = cleanBody.take(600),
                extractionWarning = null,
                ocrDerived = false,
                createdAt = now,
                updatedAt = now
            )

            documentDao.upsertDocument(entity)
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
            IngestionResult(document = entity, isDuplicate = false, chunkCount = chunks.size)
        }
    }

    suspend fun verifyIntegrity(document: DocumentEntity): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val file = File(document.localFilePath)
        if (!file.exists()) {
            return@withContext false to "Local cached file missing; cannot verify SHA-256."
        }
        val actualHash = file.inputStream().use { KeystoreCryptoManager.sha256Stream(it) }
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
        if (document.localFilePath.isNotBlank()) {
            File(document.localFilePath).delete()
        }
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
                updatedAt = DateTimeUtils.nowMillis()
            )
        )
        auditDao.insertAuditEvent(
            AuditEventEntity(
                id = IdGenerator.newId(),
                matterId = document.matterId,
                eventType = "LOCAL_CACHE_DELETED",
                description = "Deleted local cached copy and index chunks for ${document.fileName}",
                createdAt = DateTimeUtils.nowMillis()
            )
        )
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
        "txt" -> "text/plain"
        "md" -> "text/markdown"
        "csv" -> "text/csv"
        "html", "htm" -> "text/html"
        "json" -> "application/json"
        else -> "application/octet-stream"
    }

    private data class ExtractionOutcome(
        val text: String,
        val parserName: String,
        val pageCount: Int,
        val warning: String?
    )

    private fun extractTextSafely(file: File, ext: String, mimeType: String): ExtractionOutcome {
        return when {
            ext in setOf("txt", "md", "csv", "json", "rtf", "log") || mimeType.startsWith("text/") -> {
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
                    parserName = "Streaming UTF-8 Parser v1",
                    pageCount = 1,
                    warning = if (file.length() > 512_000) "File truncated at 512 KB text ceiling for 4 GB device safety." else null
                )
            }
            ext == "docx" -> extractDocxXml(file)
            ext == "pdf" -> inspectPdf(file)
            else -> ExtractionOutcome(
                text = "",
                parserName = "Unsupported Format Handler",
                pageCount = 0,
                warning = "Format '.$ext' has no validated native extractor configured. Original file hash preserved."
            )
        }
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
                parserName = "DOCX OpenXML PullParser v1",
                pageCount = (text.length / 2200).coerceAtLeast(1),
                warning = if (text.isBlank()) "DOCX contained no extractable body text." else null
            )
        } catch (t: Throwable) {
            ExtractionOutcome(
                text = "",
                parserName = "DOCX OpenXML PullParser v1",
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
                warning = "PDF could not be opened (possibly password-protected or corrupted): ${t.message}"
            )
        }

        // Best-effort lightweight ASCII stream literal extraction for uncompressed text PDFs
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

        val warning = if (extractedLiterals.length < 40) {
            "PDF has $pageCount page(s). Compressed/scanned PDF streams require on-device OCR or PDF text plugin before full text indexing."
        } else null

        return ExtractionOutcome(
            text = extractedLiterals,
            parserName = "Android PdfRenderer + Stream Inspector",
            pageCount = pageCount,
            warning = warning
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
