package com.askdube.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MatterType { CRIMINAL, CIVIL, OTHER }
enum class MatterStatus { ACTIVE, PENDING, ARCHIVED }
enum class ConfidentialityClass { PUBLIC, INTERNAL, CONFIDENTIAL, HIGHLY_CONFIDENTIAL, PRIVILEGED }

enum class DocumentState {
    IMPORTED, EXTRACTING, OCR_REQUIRED, INDEXING, INDEXED, CACHED, PINNED_OFFLINE, CLOUD_ONLY, STALE, CONFLICT, FAILED, ARCHIVED
}

enum class OperatingMode {
    LEGAL_RESEARCH, FORENSIC_INVESTIGATION, LEGAL_DRAFTING, GENERAL_MATTER_ANALYSIS
}

enum class DraftApprovalStatus {
    DRAFT, IN_REVIEW, CHANGES_REQUESTED, APPROVED, SUPERSEDED
}

enum class ReviewDecisionStatus {
    UNREVIEWED, REVIEWED, FLAGGED, REJECTED
}

enum class SyncJobStatus {
    PENDING, IN_PROGRESS, SUCCEEDED, FAILED, RETRY_SCHEDULED, CONFLICT, REQUIRES_AUTH, REQUIRES_USER_ACTION
}

@Entity(tableName = "matters")
data class MatterEntity(
    @PrimaryKey val id: String,
    val name: String,
    val reference: String,
    val type: String,
    val jurisdiction: String = "Republic of South Africa",
    val courtOrForum: String = "",
    val caseNumber: String = "",
    val proceduralStage: String = "",
    val description: String = "",
    val instructions: String = "",
    val confidentiality: String = ConfidentialityClass.CONFIDENTIAL.name,
    val responsiblePractitioner: String = "",
    val status: String = MatterStatus.ACTIVE.name,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "matter_parties",
    indices = [Index("matterId")]
)
data class MatterPartyEntity(
    @PrimaryKey val id: String,
    val matterId: String,
    val name: String,
    val partyType: String,
    val role: String,
    val relationshipNote: String = "",
    val sourceRef: String = "",
    val createdAt: Long
)

@Entity(
    tableName = "documents",
    indices = [Index("matterId")]
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    val matterId: String?,
    val title: String,
    val fileName: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long,
    val sha256Hash: String,
    val versionNumber: Int = 1,
    val providerSource: String = "Device Local",
    val localFilePath: String = "",
    val sourceUri: String = "",
    val confidentiality: String = ConfidentialityClass.CONFIDENTIAL.name,
    val state: String = DocumentState.IMPORTED.name,
    val pinnedOffline: Boolean = false,
    val parserUsed: String = "",
    val pageCount: Int = 0,
    val chunkCount: Int = 0,
    val extractedPreview: String = "",
    val extractionWarning: String? = null,
    val ocrDerived: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "document_versions",
    indices = [Index("documentId"), Index("matterId")]
)
data class DocumentVersionEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val matterId: String?,
    val versionNumber: Int,
    val sha256Hash: String,
    val sizeBytes: Long,
    val providerSource: String,
    val providerRevisionId: String = "",
    val note: String = "",
    val createdAt: Long
)

@Entity(
    tableName = "document_chunks",
    indices = [Index("documentId"), Index("matterId")]
)
data class DocumentChunkEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "rowid")
    val rowId: Long = 0L,
    val chunkId: String,
    val documentId: String,
    val documentTitle: String,
    val matterId: String?,
    val chunkIndex: Int,
    val pageNumber: Int,
    val paragraphStart: Int,
    val paragraphEnd: Int,
    val headingPath: String,
    val content: String,
    val sha256Hash: String,
    val ocrDerived: Boolean,
    val createdAt: Long
)

@Fts4(contentEntity = DocumentChunkEntity::class)
@Entity(tableName = "document_chunks_fts")
data class DocumentChunkFtsEntity(
    val headingPath: String,
    val content: String
)

@Entity(
    tableName = "conversations",
    indices = [Index("matterId")]
)
data class ConversationEntity(
    @PrimaryKey val id: String,
    val matterId: String?,
    val title: String,
    val operatingMode: String = OperatingMode.GENERAL_MATTER_ANALYSIS.name,
    val selectedDocumentIdsJson: String = "[]",
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "chat_messages",
    indices = [Index("conversationId")]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val isUser: Boolean,
    val content: String,
    val executionLabel: String,
    val citationsJson: String = "[]",
    val incomplete: Boolean = false,
    val createdAt: Long
)

@Entity(
    tableName = "chronology_events",
    indices = [Index("matterId")]
)
data class ChronologyEventEntity(
    @PrimaryKey val id: String,
    val matterId: String,
    val dateLabel: String,
    val isApproximateDate: Boolean = false,
    val sortTimestamp: Long,
    val eventDescription: String,
    val partyInvolved: String = "",
    val sourceDocumentId: String? = null,
    val sourceDocumentTitle: String = "",
    val sourceLocator: String = "",
    val supportingPassage: String = "",
    val reviewStatus: String = ReviewDecisionStatus.UNREVIEWED.name,
    val notes: String = "",
    val createdAt: Long
)

@Entity(
    tableName = "evidence_items",
    indices = [Index("matterId")]
)
data class EvidenceItemEntity(
    @PrimaryKey val id: String,
    val matterId: String,
    val evidenceCode: String,
    val description: String,
    val issueOrElement: String = "",
    val sourceDocumentId: String? = null,
    val sourceDocumentTitle: String = "",
    val sourceLocator: String = "",
    val extractedPassage: String = "",
    val sha256Hash: String = "",
    val verificationStatus: String = "Unverified",
    val reviewStatus: String = ReviewDecisionStatus.UNREVIEWED.name,
    val notes: String = "",
    val createdAt: Long
)

@Entity(
    tableName = "obligations",
    indices = [Index("matterId")]
)
data class ObligationEntity(
    @PrimaryKey val id: String,
    val matterId: String,
    val title: String,
    val obligor: String,
    val beneficiary: String,
    val dueDateLabel: String,
    val status: String = "Unverified",
    val sourceRef: String = "",
    val disputeNote: String = "",
    val createdAt: Long
)

@Entity(
    tableName = "financial_entries",
    indices = [Index("matterId")]
)
data class FinancialEntryEntity(
    @PrimaryKey val id: String,
    val matterId: String,
    val dateLabel: String,
    val description: String,
    val amountCents: Long,
    val currency: String = "ZAR",
    val isDebit: Boolean = true,
    val vatIncluded: Boolean = false,
    val reconciliationStatus: String = "Unmatched",
    val sourceDocumentTitle: String = "",
    val discrepancyNote: String = "",
    val createdAt: Long
)

@Entity(
    tableName = "contradictions",
    indices = [Index("matterId")]
)
data class ContradictionEntity(
    @PrimaryKey val id: String,
    val matterId: String,
    val issueCode: String,
    val propositionA: String,
    val sourceA: String,
    val propositionB: String,
    val sourceB: String,
    val natureOfInconsistency: String,
    val alternativeExplanation: String = "",
    val reviewStatus: String = ReviewDecisionStatus.UNREVIEWED.name,
    val createdAt: Long
)

@Entity(
    tableName = "legal_authorities",
    indices = [Index("matterId")]
)
data class LegalAuthorityEntity(
    @PrimaryKey val id: String,
    val matterId: String?,
    val citationTitle: String,
    val authorityType: String,
    val jurisdiction: String = "Republic of South Africa",
    val neutralCitationOrActNo: String = "",
    val courtOrIssuer: String = "",
    val pinpointSectionOrPara: String = "",
    val ratioOrRuleSummary: String = "",
    val bindingStatus: String = "Unverified",
    val currencyStatus: String = "Currency/status not independently verified.",
    val checkedAt: Long,
    val sourceUrl: String = ""
)

@Entity(
    tableName = "issue_elements",
    indices = [Index("matterId")]
)
data class IssueElementEntity(
    @PrimaryKey val id: String,
    val matterId: String,
    val issueTitle: String,
    val legalStandard: String,
    val onusParty: String = "",
    val status: String = "Open",
    val supportingRefs: String = "",
    val evidentialGapNote: String = "",
    val createdAt: Long
)

@Entity(
    tableName = "admissions_denials",
    indices = [Index("matterId")]
)
data class AdmissionsDenialsEntity(
    @PrimaryKey val id: String,
    val matterId: String,
    val classification: String,
    val partyName: String,
    val statementText: String,
    val sourceDocumentTitle: String,
    val sourceLocator: String,
    val withoutPrejudiceFlag: Boolean = false,
    val reviewStatus: String = ReviewDecisionStatus.UNREVIEWED.name,
    val createdAt: Long
)

@Entity(
    tableName = "drafts",
    indices = [Index("matterId")]
)
data class DraftEntity(
    @PrimaryKey val id: String,
    val matterId: String?,
    val title: String,
    val documentType: String,
    val forumOrCourt: String = "",
    val caseNumber: String = "",
    val bodyMarkdown: String,
    val missingFieldsSummary: String = "",
    val approvalStatus: String = DraftApprovalStatus.DRAFT.name,
    val approvedBy: String? = null,
    val approvedAt: Long? = null,
    val versionNumber: Int = 1,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "research_records")
data class ResearchRecordEntity(
    @PrimaryKey val id: String,
    val matterId: String?,
    val query: String,
    val deidentifiedQuery: String,
    val jurisdiction: String = "South Africa",
    val sourceProfile: String = "Official Primary Sources",
    val title: String,
    val publisher: String,
    val sourceType: String,
    val sourceUrl: String,
    val passageExcerpt: String,
    val authorityStatus: String = "Unverified",
    val currentnessStatus: String = "Currentness Unknown",
    val retrievedAt: Long,
    val savedOffline: Boolean = true
)

@Entity(tableName = "workflow_runs")
data class WorkflowRunEntity(
    @PrimaryKey val id: String,
    val matterId: String?,
    val workflowName: String,
    val skillId: String,
    val status: String,
    val currentStage: String,
    val completedStagesCount: Int,
    val totalStagesCount: Int,
    val summaryOutput: String = "",
    val startedAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "workflow_steps",
    indices = [Index("workflowRunId")]
)
data class WorkflowStepEntity(
    @PrimaryKey val id: String,
    val workflowRunId: String,
    val stepIndex: Int,
    val stepName: String,
    val status: String,
    val detailNote: String = "",
    val completedAt: Long
)

@Entity(tableName = "audit_events")
data class AuditEventEntity(
    @PrimaryKey val id: String,
    val matterId: String?,
    val eventType: String,
    val description: String,
    val actor: String = "Practitioner",
    val createdAt: Long
)

@Entity(tableName = "cloud_providers")
data class CloudProviderEntity(
    @PrimaryKey val providerId: String,
    val displayName: String,
    val category: String,
    val connectionStatus: String = "Not configured",
    val accountLabel: String = "",
    val endpointOrBucket: String = "",
    val encryptedConfigJson: String = "",
    val wifiOnlySync: Boolean = true,
    val chargingOnlySync: Boolean = false,
    val lastSyncedAt: Long? = null,
    val limitationNote: String = ""
)

@Entity(
    tableName = "sync_jobs",
    indices = [Index("documentId"), Index("providerId")]
)
data class SyncJobEntity(
    @PrimaryKey val id: String,
    val documentId: String?,
    val matterId: String?,
    val providerId: String,
    val operationType: String,
    val status: String = SyncJobStatus.PENDING.name,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val attemptCount: Int = 0,
    val opaqueObjectKey: String = "",
    val errorDetail: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "sync_conflicts",
    indices = [Index("documentId")]
)
data class SyncConflictEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val matterId: String?,
    val providerId: String,
    val fileName: String,
    val localSha256: String,
    val localVersion: Int,
    val remoteHashOrEtag: String,
    val remoteModifiedLabel: String,
    val resolutionStatus: String = "UNRESOLVED",
    val createdAt: Long
)

@Entity(
    tableName = "export_artifacts",
    indices = [Index("matterId")]
)
data class ExportArtifactEntity(
    @PrimaryKey val id: String,
    val matterId: String?,
    val title: String,
    val format: String,
    val sha256Hash: String,
    val destinationLabel: String,
    val createdAt: Long
)

@Entity(tableName = "passkey_credential_refs")
data class PasskeyCredentialRefEntity(
    @PrimaryKey val credentialId: String,
    val rpId: String,
    val displayName: String,
    val registeredAt: Long
)
