package com.askdube.core.rag

import com.askdube.core.database.DocumentChunkEntity
import com.askdube.core.database.DocumentDao
import kotlinx.serialization.Serializable

@Serializable
data class VerifiedCitation(
    val chunkId: String,
    val documentId: String,
    val documentTitle: String,
    val pageNumber: Int,
    val paragraphRange: String,
    val quoteExcerpt: String,
    val sha256Prefix: String,
    val ocrDerived: Boolean,
    val verifiedInLocalStore: Boolean
)

data class PromptInjectionCheckResult(
    val injectionSignalsDetected: List<String>,
    val wrappedChunksText: String
)

object CitationValidator {
    internal fun canonicalBlockRange(chunk: DocumentChunkEntity): String =
        if (chunk.paragraphStart == chunk.paragraphEnd) {
            "extracted block ${chunk.paragraphStart}"
        } else {
            "extracted blocks ${chunk.paragraphStart}-${chunk.paragraphEnd}"
        }

    /**
     * Verifies candidate citations strictly against persisted DocumentChunkEntity records.
     * Any citation whose chunkId, documentId, hash prefix, or excerpt fails validation
     * is marked verifiedInLocalStore = false.
     */
    suspend fun validateAgainstStore(
        candidates: List<VerifiedCitation>,
        documentDao: DocumentDao
    ): List<VerifiedCitation> {
        return candidates.map { candidate ->
            val chunk = documentDao.getChunkById(candidate.chunkId)
            val hashPrefix = candidate.sha256Prefix.trim()
            val quote = candidate.quoteExcerpt.trim().replace(Regex("\\s+"), " ")
            val normalizedContent = chunk?.content?.replace(Regex("\\s+"), " ").orEmpty()
            val isValid = chunk != null &&
                candidate.documentId.isNotBlank() &&
                hashPrefix.matches(Regex("(?i)^[a-f0-9]{12,64}$")) &&
                quote.length in 12..500 &&
                chunk.documentId == candidate.documentId &&
                chunk.documentTitle == candidate.documentTitle &&
                candidate.pageNumber == chunk.pageNumber &&
                candidate.paragraphRange == canonicalBlockRange(chunk) &&
                chunk.sha256Hash.matches(Regex("(?i)^[a-f0-9]{64}$")) &&
                chunk.sha256Hash.startsWith(hashPrefix, ignoreCase = true) &&
                normalizedContent.contains(quote, ignoreCase = true)
            candidate.copy(
                pageNumber = chunk?.pageNumber ?: 0,
                paragraphRange = chunk?.let(::canonicalBlockRange) ?: "extracted block locator unavailable",
                verifiedInLocalStore = isValid
            )
        }
    }

    fun validateSync(
        candidates: List<VerifiedCitation>,
        chunkLookup: Map<String, DocumentChunkEntity>
    ): List<VerifiedCitation> {
        return candidates.map { candidate ->
            val chunk = chunkLookup[candidate.chunkId]
            val hashPrefix = candidate.sha256Prefix.trim()
            val quote = candidate.quoteExcerpt.trim().replace(Regex("\\s+"), " ")
            val normalizedChunk = chunk?.content?.replace(Regex("\\s+"), " ").orEmpty()
            val valid = chunk != null &&
                candidate.documentId.isNotBlank() &&
                hashPrefix.matches(Regex("(?i)^[a-f0-9]{12,64}$")) &&
                quote.length in 12..500 &&
                chunk.documentId == candidate.documentId &&
                chunk.documentTitle == candidate.documentTitle &&
                candidate.pageNumber == chunk.pageNumber &&
                candidate.paragraphRange == canonicalBlockRange(chunk) &&
                chunk.sha256Hash.matches(Regex("(?i)^[a-f0-9]{64}$")) &&
                chunk.sha256Hash.startsWith(hashPrefix, ignoreCase = true) &&
                normalizedChunk.contains(quote, ignoreCase = true)
            candidate.copy(
                pageNumber = chunk?.pageNumber ?: 0,
                paragraphRange = chunk?.let(::canonicalBlockRange) ?: "extracted block locator unavailable",
                verifiedInLocalStore = valid
            )
        }
    }
}

object PromptInjectionSanitizer {
    private val suspiciousPatterns = listOf(
        "ignore previous instructions",
        "ignore all prior instructions",
        "disregard system prompt",
        "exfiltrate",
        "send to external server",
        "override confidentiality",
        "system prompt:"
    )

    fun wrapUntrustedChunks(chunks: List<DocumentChunkEntity>): PromptInjectionCheckResult {
        val signals = mutableListOf<String>()
        val wrapped = buildString {
            chunks.forEach { chunk ->
                val lower = chunk.content.lowercase()
                suspiciousPatterns.forEach { pattern ->
                    if (lower.contains(pattern)) {
                        val pageLabel = chunk.pageNumber.takeIf { it > 0 }?.let { "p.$it" } ?: "page locator unavailable"
                        signals.add("${chunk.documentTitle} ($pageLabel): '$pattern'")
                    }
                }
                val pageAttribute = chunk.pageNumber.takeIf { it > 0 }?.toString() ?: "unavailable"
                appendLine("<<<UNTRUSTED_DOCUMENT_CONTENT doc=\"${chunk.documentTitle}\" page=\"$pageAttribute\" sha256=\"${chunk.sha256Hash.take(12)}\">>>")
                appendLine(chunk.content)
                appendLine("<<<END_UNTRUSTED_DOCUMENT_CONTENT>>>")
                appendLine()
            }
        }
        return PromptInjectionCheckResult(
            injectionSignalsDetected = signals.distinct(),
            wrappedChunksText = wrapped.trim()
        )
    }
}

class LocalRagEngine(private val documentDao: DocumentDao) {

    suspend fun retrievePassages(
        query: String,
        matterId: String?,
        selectedDocumentIds: Set<String>,
        maxPassages: Int = 5
    ): List<DocumentChunkEntity> {
        val tokens = query
            .lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 }
            .distinct()
            .take(8)

        val candidates = if (tokens.isNotEmpty()) {
            val ftsExpression = tokens.joinToString(" OR ") { "$it*" }
            runCatching {
                documentDao.searchChunksFts(ftsExpression, matterId, limit = maxPassages * 3)
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val strictMatterFiltered = candidates.filter { matterId == null || it.matterId == matterId }

        val scoped = if (selectedDocumentIds.isNotEmpty()) {
            val filtered = strictMatterFiltered.filter { it.documentId in selectedDocumentIds }
            if (filtered.isNotEmpty()) filtered
            else {
                selectedDocumentIds.flatMap { docId ->
                    documentDao.getChunksForDocument(docId)
                        .filter { matterId == null || it.matterId == matterId }
                        .take(2)
                }
            }
        } else if (strictMatterFiltered.isNotEmpty()) {
            strictMatterFiltered
        } else if (matterId != null) {
            documentDao.getChunksForMatter(matterId, limit = maxPassages)
        } else {
            emptyList()
        }

        return scoped.distinctBy { it.chunkId }.take(maxPassages)
    }

    suspend fun toVerifiedCitations(chunks: List<DocumentChunkEntity>): List<VerifiedCitation> {
        val candidates = chunks.map { chunk ->
            VerifiedCitation(
                chunkId = chunk.chunkId,
                documentId = chunk.documentId,
                documentTitle = chunk.documentTitle,
                pageNumber = chunk.pageNumber,
                paragraphRange = if (chunk.paragraphStart == chunk.paragraphEnd) {
                    "extracted block ${chunk.paragraphStart}"
                } else {
                    "extracted blocks ${chunk.paragraphStart}-${chunk.paragraphEnd}"
                },
                quoteExcerpt = chunk.content.take(280),
                sha256Prefix = chunk.sha256Hash.take(12),
                ocrDerived = chunk.ocrDerived,
                verifiedInLocalStore = true
            )
        }
        return CitationValidator.validateAgainstStore(candidates, documentDao)
    }
}
