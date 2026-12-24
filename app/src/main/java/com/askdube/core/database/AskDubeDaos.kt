package com.askdube.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MatterDao {
    @Query("SELECT * FROM matters ORDER BY updatedAt DESC")
    fun observeAllMatters(): Flow<List<MatterEntity>>

    @Query("SELECT * FROM matters WHERE id = :matterId")
    fun observeMatter(matterId: String): Flow<MatterEntity?>

    @Query("SELECT * FROM matters WHERE id = :matterId")
    suspend fun getMatterById(matterId: String): MatterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMatter(matter: MatterEntity)

    @Query("UPDATE matters SET status = :status, updatedAt = :updatedAt WHERE id = :matterId")
    suspend fun updateMatterStatus(matterId: String, status: String, updatedAt: Long)

    @Query("DELETE FROM matters WHERE id = :matterId")
    suspend fun deleteMatterById(matterId: String)

    @Query("SELECT * FROM matter_parties WHERE matterId = :matterId ORDER BY createdAt ASC")
    fun observeParties(matterId: String): Flow<List<MatterPartyEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertParty(party: MatterPartyEntity)

    @Query("DELETE FROM matter_parties WHERE matterId = :matterId")
    suspend fun deletePartiesForMatter(matterId: String)
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY updatedAt DESC")
    fun observeAllDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE matterId = :matterId ORDER BY updatedAt DESC")
    fun observeDocumentsForMatter(matterId: String): Flow<List<DocumentEntity>>

    @Query("""
        SELECT * FROM documents
        WHERE matterId = :matterId
           OR id IN (SELECT documentId FROM document_chunks WHERE matterId = :matterId)
        ORDER BY updatedAt DESC
    """)
    suspend fun getDocumentsForMatter(matterId: String): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE id = :docId")
    suspend fun getDocumentById(docId: String): DocumentEntity?

    @Query("SELECT * FROM documents WHERE sha256Hash = :hash LIMIT 1")
    suspend fun findByHash(hash: String): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(document: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :docId")
    suspend fun deleteDocumentById(docId: String)

    @Query("DELETE FROM documents WHERE matterId = :matterId")
    suspend fun deleteDocumentsForMatter(matterId: String)

    @Query("SELECT * FROM document_versions WHERE documentId = :docId ORDER BY versionNumber DESC")
    fun observeDocumentVersions(docId: String): Flow<List<DocumentVersionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocumentVersion(version: DocumentVersionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<DocumentChunkEntity>)

    @Query("DELETE FROM document_chunks WHERE documentId = :docId")
    suspend fun deleteChunksForDocument(docId: String)

    @Query("DELETE FROM document_chunks WHERE matterId = :matterId")
    suspend fun deleteChunksForMatter(matterId: String)

    @Query("DELETE FROM document_versions WHERE documentId = :docId")
    suspend fun deleteVersionsForDocument(docId: String)

    @Query("DELETE FROM document_versions WHERE matterId = :matterId")
    suspend fun deleteVersionsForMatter(matterId: String)

    @Query("SELECT * FROM document_chunks WHERE documentId = :docId ORDER BY chunkIndex ASC")
    suspend fun getChunksForDocument(docId: String): List<DocumentChunkEntity>

    @Query("SELECT * FROM document_chunks WHERE chunkId = :chunkId LIMIT 1")
    suspend fun getChunkById(chunkId: String): DocumentChunkEntity?

    @Query("SELECT * FROM document_chunks WHERE matterId = :matterId ORDER BY chunkIndex ASC LIMIT :limit")
    suspend fun getChunksForMatter(matterId: String, limit: Int = 50): List<DocumentChunkEntity>

    @RawQuery(observedEntities = [DocumentChunkEntity::class])
    suspend fun searchChunksFtsRaw(query: SupportSQLiteQuery): List<DocumentChunkEntity>

    /**
     * The MATCH expression is bound as a value, never interpolated into SQL. Matter scope and
     * result count are also bound parameters; callers cannot change the SQL structure.
     */
    suspend fun searchChunksFts(
        ftsQuery: String,
        matterId: String?,
        limit: Int = 10
    ): List<DocumentChunkEntity> {
        require(ftsQuery.isNotBlank()) { "FTS5 search expression must not be blank." }
        require(limit in 1..100) { "FTS5 search limit must be between 1 and 100." }
        val query = SimpleSQLiteQuery(
            """
            SELECT dc.*
            FROM document_chunks AS dc
            JOIN document_chunks_fts ON dc.rowid = document_chunks_fts.rowid
            WHERE document_chunks_fts MATCH ?
              AND (? IS NULL OR dc.matterId = ?)
            ORDER BY bm25(document_chunks_fts), dc.chunkIndex
            LIMIT ?
            """.trimIndent(),
            arrayOf(ftsQuery, matterId, matterId, limit)
        )
        return searchChunksFtsRaw(query)
    }
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :conversationId")
    fun observeConversation(conversationId: String): Flow<ConversationEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :conversationId")
    suspend fun deleteConversationById(conversationId: String)

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: String)

    @Query("DELETE FROM chat_messages WHERE conversationId IN (SELECT id FROM conversations WHERE matterId = :matterId)")
    suspend fun deleteMessagesForMatter(matterId: String)

    @Query("DELETE FROM conversations WHERE matterId = :matterId")
    suspend fun deleteConversationsForMatter(matterId: String)
}

@Dao
interface ForensicDao {
    @Query("SELECT * FROM chronology_events WHERE matterId = :matterId ORDER BY sortTimestamp ASC")
    fun observeChronology(matterId: String): Flow<List<ChronologyEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChronologyEvent(event: ChronologyEventEntity)

    @Query("DELETE FROM chronology_events WHERE matterId = :matterId")
    suspend fun deleteChronologyForMatter(matterId: String)

    @Query("SELECT * FROM evidence_items WHERE matterId = :matterId ORDER BY createdAt DESC")
    fun observeEvidence(matterId: String): Flow<List<EvidenceItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvidence(item: EvidenceItemEntity)

    @Query("DELETE FROM evidence_items WHERE matterId = :matterId")
    suspend fun deleteEvidenceForMatter(matterId: String)

    @Query("SELECT * FROM obligations WHERE matterId = :matterId ORDER BY createdAt DESC")
    fun observeObligations(matterId: String): Flow<List<ObligationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertObligation(item: ObligationEntity)

    @Query("DELETE FROM obligations WHERE matterId = :matterId")
    suspend fun deleteObligationsForMatter(matterId: String)

    @Query("SELECT * FROM financial_entries WHERE matterId = :matterId ORDER BY createdAt DESC")
    fun observeFinancials(matterId: String): Flow<List<FinancialEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFinancial(item: FinancialEntryEntity)

    @Query("DELETE FROM financial_entries WHERE matterId = :matterId")
    suspend fun deleteFinancialsForMatter(matterId: String)

    @Query("SELECT * FROM contradictions WHERE matterId = :matterId ORDER BY createdAt DESC")
    fun observeContradictions(matterId: String): Flow<List<ContradictionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContradiction(item: ContradictionEntity)

    @Query("DELETE FROM contradictions WHERE matterId = :matterId")
    suspend fun deleteContradictionsForMatter(matterId: String)

    @Query("SELECT * FROM legal_authorities WHERE matterId = :matterId OR matterId IS NULL ORDER BY checkedAt DESC")
    fun observeAuthoritiesForMatter(matterId: String): Flow<List<LegalAuthorityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLegalAuthority(authority: LegalAuthorityEntity)

    @Query("DELETE FROM legal_authorities WHERE matterId = :matterId")
    suspend fun deleteAuthoritiesForMatter(matterId: String)

    @Query("SELECT * FROM issue_elements WHERE matterId = :matterId ORDER BY createdAt ASC")
    fun observeIssueElements(matterId: String): Flow<List<IssueElementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIssueElement(issue: IssueElementEntity)

    @Query("DELETE FROM issue_elements WHERE matterId = :matterId")
    suspend fun deleteIssuesForMatter(matterId: String)

    @Query("SELECT * FROM admissions_denials WHERE matterId = :matterId ORDER BY createdAt DESC")
    fun observeAdmissionsDenials(matterId: String): Flow<List<AdmissionsDenialsEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdmissionDenial(item: AdmissionsDenialsEntity)

    @Query("DELETE FROM admissions_denials WHERE matterId = :matterId")
    suspend fun deleteAdmissionsForMatter(matterId: String)
}

@Dao
interface DraftingAndResearchDao {
    @Query("SELECT * FROM drafts ORDER BY updatedAt DESC")
    fun observeAllDrafts(): Flow<List<DraftEntity>>

    @Query("SELECT * FROM drafts WHERE matterId = :matterId ORDER BY updatedAt DESC")
    fun observeDraftsForMatter(matterId: String): Flow<List<DraftEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraft(draft: DraftEntity)

    @Query("DELETE FROM drafts WHERE id = :draftId")
    suspend fun deleteDraftById(draftId: String)

    @Query("DELETE FROM drafts WHERE matterId = :matterId")
    suspend fun deleteDraftsForMatter(matterId: String)

    @Query("SELECT * FROM research_records ORDER BY retrievedAt DESC")
    fun observeAllResearch(): Flow<List<ResearchRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResearch(record: ResearchRecordEntity)

    @Query("DELETE FROM research_records WHERE id = :id")
    suspend fun deleteResearchById(id: String)

    @Query("DELETE FROM research_records WHERE matterId = :matterId")
    suspend fun deleteResearchForMatter(matterId: String)

    @Query("SELECT * FROM workflow_runs ORDER BY updatedAt DESC")
    fun observeWorkflowRuns(): Flow<List<WorkflowRunEntity>>

    @Query("SELECT * FROM workflow_runs WHERE matterId = :matterId")
    suspend fun getWorkflowRunsForMatter(matterId: String): List<WorkflowRunEntity>

    @Query("DELETE FROM workflow_steps WHERE workflowRunId = :runId")
    suspend fun deleteWorkflowStepsForRun(runId: String)

    @Query("DELETE FROM workflow_runs WHERE matterId = :matterId")
    suspend fun deleteWorkflowRunsForMatter(matterId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkflowRun(run: WorkflowRunEntity)

    @Query("SELECT * FROM workflow_steps WHERE workflowRunId = :runId ORDER BY stepIndex ASC")
    fun observeWorkflowSteps(runId: String): Flow<List<WorkflowStepEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkflowStep(step: WorkflowStepEntity)

    @Query("SELECT * FROM audit_events ORDER BY createdAt DESC LIMIT 250")
    fun observeAuditEvents(): Flow<List<AuditEventEntity>>

    @Query("SELECT * FROM audit_events WHERE matterId = :matterId ORDER BY createdAt DESC")
    fun observeAuditEventsForMatter(matterId: String): Flow<List<AuditEventEntity>>

    @Query("DELETE FROM audit_events WHERE matterId = :matterId")
    suspend fun deleteAuditEventsForMatter(matterId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditEvent(event: AuditEventEntity)

    @Query("SELECT * FROM cloud_providers ORDER BY displayName ASC")
    fun observeCloudProviders(): Flow<List<CloudProviderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCloudProvider(provider: CloudProviderEntity)

    @Update
    suspend fun updateCloudProvider(provider: CloudProviderEntity)

    @Query("SELECT * FROM sync_jobs ORDER BY updatedAt DESC")
    fun observeSyncJobs(): Flow<List<SyncJobEntity>>

    @Query("DELETE FROM sync_jobs WHERE matterId = :matterId")
    suspend fun deleteSyncJobsForMatter(matterId: String)

    @Query("DELETE FROM sync_jobs WHERE documentId = :docId")
    suspend fun deleteSyncJobsForDocument(docId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncJob(job: SyncJobEntity)

    @Query("SELECT * FROM sync_conflicts WHERE resolutionStatus = 'UNRESOLVED' ORDER BY createdAt DESC")
    fun observeUnresolvedConflicts(): Flow<List<SyncConflictEntity>>

    @Query("DELETE FROM sync_conflicts WHERE matterId = :matterId")
    suspend fun deleteSyncConflictsForMatter(matterId: String)

    @Query("DELETE FROM sync_conflicts WHERE documentId = :docId")
    suspend fun deleteSyncConflictsForDocument(docId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncConflict(conflict: SyncConflictEntity)

    @Query("SELECT * FROM export_artifacts ORDER BY createdAt DESC")
    fun observeExportArtifacts(): Flow<List<ExportArtifactEntity>>

    @Query("DELETE FROM export_artifacts WHERE matterId = :matterId")
    suspend fun deleteExportArtifactsForMatter(matterId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExportArtifact(artifact: ExportArtifactEntity)

    @Query("SELECT * FROM passkey_credential_refs ORDER BY registeredAt DESC")
    fun observePasskeys(): Flow<List<PasskeyCredentialRefEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPasskeyRef(ref: PasskeyCredentialRefEntity)
}
