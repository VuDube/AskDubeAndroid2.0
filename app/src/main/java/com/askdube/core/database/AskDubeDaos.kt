package com.askdube.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<DocumentChunkEntity>)

    @Query("DELETE FROM document_chunks WHERE documentId = :docId")
    suspend fun deleteChunksForDocument(docId: String)

    @Query("SELECT * FROM document_chunks WHERE documentId = :docId ORDER BY chunkIndex ASC")
    suspend fun getChunksForDocument(docId: String): List<DocumentChunkEntity>

    @Query("SELECT * FROM document_chunks WHERE matterId = :matterId ORDER BY chunkIndex ASC LIMIT :limit")
    suspend fun getChunksForMatter(matterId: String, limit: Int = 50): List<DocumentChunkEntity>

    @Query(
        """
        SELECT dc.* FROM document_chunks dc
        JOIN document_chunks_fts fts ON dc.rowid = fts.rowid
        WHERE document_chunks_fts MATCH :ftsQuery
        AND (:matterId IS NULL OR dc.matterId = :matterId)
        LIMIT :limit
        """
    )
    suspend fun searchChunksFts(ftsQuery: String, matterId: String?, limit: Int = 10): List<DocumentChunkEntity>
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

    @Query("SELECT * FROM research_records ORDER BY retrievedAt DESC")
    fun observeAllResearch(): Flow<List<ResearchRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResearch(record: ResearchRecordEntity)

    @Query("DELETE FROM research_records WHERE id = :id")
    suspend fun deleteResearchById(id: String)

    @Query("SELECT * FROM workflow_runs ORDER BY updatedAt DESC")
    fun observeWorkflowRuns(): Flow<List<WorkflowRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkflowRun(run: WorkflowRunEntity)

    @Query("SELECT * FROM audit_events ORDER BY createdAt DESC LIMIT 200")
    fun observeAuditEvents(): Flow<List<AuditEventEntity>>

    @Query("SELECT * FROM audit_events WHERE matterId = :matterId ORDER BY createdAt DESC")
    fun observeAuditEventsForMatter(matterId: String): Flow<List<AuditEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditEvent(event: AuditEventEntity)

    @Query("SELECT * FROM cloud_providers ORDER BY displayName ASC")
    fun observeCloudProviders(): Flow<List<CloudProviderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCloudProvider(provider: CloudProviderEntity)

    @Update
    suspend fun updateCloudProvider(provider: CloudProviderEntity)
}
