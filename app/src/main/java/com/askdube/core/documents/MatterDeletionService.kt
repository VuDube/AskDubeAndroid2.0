package com.askdube.core.documents

import androidx.room.withTransaction
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.database.AuditEventEntity
import kotlinx.coroutines.CancellationException

data class MatterDeletionOutcome(
    val documentsRemoved: Int,
    val encryptedObjectsRemoved: Int,
    val encryptedFileCleanupComplete: Boolean
)

/**
 * Deletes matter-scoped local metadata atomically, then removes unreferenced encrypted originals.
 * If file cleanup is interrupted after the metadata commit, startup vault reconciliation retries.
 * SAF exports and remote-provider copies are outside this local operation.
 */
class MatterDeletionService(
    private val database: AskDubeDatabase,
    private val documentStorage: EncryptedDocumentStorage
) {
    suspend fun deleteMatter(matterId: String, actor: String): MatterDeletionOutcome {
        require(matterId.isNotBlank()) { "Matter identifier must not be blank." }

        val documents = database.withTransaction {
            val documentDao = database.documentDao()
            val matterDocuments = documentDao.getDocumentsForMatter(matterId)
            documentStorage.validateMatterDocumentPaths(matterDocuments)
            val draftingDao = database.draftingAndResearchDao()
            val workflowRuns = draftingDao.getWorkflowRunsForMatter(matterId)

            matterDocuments.forEach { document ->
                documentDao.deleteChunksForDocument(document.id)
                documentDao.deleteVersionsForDocument(document.id)
                draftingDao.deleteSyncJobsForDocument(document.id)
                draftingDao.deleteSyncConflictsForDocument(document.id)
                documentDao.deleteDocumentById(document.id)
            }

            documentDao.deleteChunksForMatter(matterId)
            documentDao.deleteVersionsForMatter(matterId)
            draftingDao.deleteSyncJobsForMatter(matterId)
            draftingDao.deleteSyncConflictsForMatter(matterId)

            database.chatDao().deleteMessagesForMatter(matterId)
            database.chatDao().deleteConversationsForMatter(matterId)

            val forensicDao = database.forensicDao()
            forensicDao.deleteChronologyForMatter(matterId)
            forensicDao.deleteEvidenceForMatter(matterId)
            forensicDao.deleteObligationsForMatter(matterId)
            forensicDao.deleteFinancialsForMatter(matterId)
            forensicDao.deleteContradictionsForMatter(matterId)
            forensicDao.deleteAuthoritiesForMatter(matterId)
            forensicDao.deleteIssuesForMatter(matterId)
            forensicDao.deleteAdmissionsForMatter(matterId)

            draftingDao.deleteDraftsForMatter(matterId)
            draftingDao.deleteResearchForMatter(matterId)
            workflowRuns.forEach { draftingDao.deleteWorkflowStepsForRun(it.id) }
            draftingDao.deleteWorkflowRunsForMatter(matterId)
            draftingDao.deleteExportArtifactsForMatter(matterId)
            draftingDao.deleteAuditEventsForMatter(matterId)

            database.matterDao().deletePartiesForMatter(matterId)
            database.matterDao().deleteMatterById(matterId)

            draftingDao.insertAuditEvent(
                AuditEventEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    matterId = null,
                    eventType = "MATTER_DELETION_METADATA_REMOVED",
                    description = "Matter-scoped local metadata was removed; identifiers and content intentionally omitted.",
                    actor = actor.ifBlank { "Practitioner" },
                    createdAt = System.currentTimeMillis()
                )
            )
            matterDocuments
        }

        val cleanupCount = try {
            documentStorage.deleteUnreferencedMatterObjects(database, documents)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val cleanupComplete = cleanupCount != null
        if (cleanupComplete) {
            database.draftingAndResearchDao().insertAuditEvent(
                AuditEventEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    matterId = null,
                    eventType = "MATTER_DELETION_LOCAL_COMPLETE",
                    description = "Matter-scoped local records and unreferenced encrypted originals were removed; identifiers and content intentionally omitted. External SAF exports and remote copies are not covered.",
                    actor = actor.ifBlank { "Practitioner" },
                    createdAt = System.currentTimeMillis()
                )
            )
        }

        return MatterDeletionOutcome(
            documentsRemoved = documents.size,
            encryptedObjectsRemoved = cleanupCount ?: 0,
            encryptedFileCleanupComplete = cleanupComplete
        )
    }
}
