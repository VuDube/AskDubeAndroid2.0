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

        val scoped = if (selectedDocumentIds.isNotEmpty()) {
            val filtered = candidates.filter { it.documentId in selectedDocumentIds }
            if (filtered.isNotEmpty()) filtered
            else {
                // Fallback to direct chunks of selected documents if query terms didn't match FTS
                selectedDocumentIds.flatMap { docId ->
                    documentDao.getChunksForDocument(docId).take(2)
                }
            }
        } else if (candidates.isNotEmpty()) {
            candidates
        } else if (matterId != null) {
            documentDao.getChunksForMatter(matterId, limit = maxPassages)
        } else {
            emptyList()
        }

        return scoped.distinctBy { it.chunkId }.take(maxPassages)
    }

    fun toVerifiedCitations(chunks: List<DocumentChunkEntity>): List<VerifiedCitation> {
        return chunks.map { chunk ->
            VerifiedCitation(
                chunkId = chunk.chunkId,
                documentId = chunk.documentId,
                documentTitle = chunk.documentTitle,
                pageNumber = chunk.pageNumber,
                paragraphRange = if (chunk.paragraphStart == chunk.paragraphEnd) {
                    "para ${chunk.paragraphStart}"
                } else {
                    "paras ${chunk.paragraphStart}-${chunk.paragraphEnd}"
                },
                quoteExcerpt = chunk.content.take(280),
                sha256Prefix = chunk.sha256Hash.take(12),
                ocrDerived = chunk.ocrDerived,
                verifiedInLocalStore = true
            )
        }
    }
}
