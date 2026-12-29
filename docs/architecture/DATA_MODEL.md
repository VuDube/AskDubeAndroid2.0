# AskDube Data Model (Room schema v4)

Database file: `askdube_workspace.db` (`AskDubeDatabase`, `version = 4`, `exportSchema = true`).
Upgrades from v1 via explicit `MIGRATION_1_2` preserving all existing v1 records.

## Core Entities (25 total)
1. **Matters & Parties:** `MatterEntity`, `MatterPartyEntity`
2. **Documents & Provenance:** `DocumentEntity`, `DocumentVersionEntity`, `DocumentChunkEntity`, a separate external-content FTS5 virtual table synchronized with `document_chunks` by insert/update/delete triggers
3. **Conversations:** `ConversationEntity`, `ChatMessageEntity`
4. **Forensic Registers (Matter-Scoped):**
   - `ChronologyEventEntity`
   - `EvidenceItemEntity`
   - `ObligationEntity`
   - `FinancialEntryEntity` (decimal-safe `amountCents: Long`, `currency = "ZAR"`)
   - `ContradictionEntity`
   - `LegalAuthorityEntity`
   - `IssueElementEntity`
   - `AdmissionsDenialsEntity` (`withoutPrejudiceFlag`)
5. **Drafting & Research:** `DraftEntity`, `ResearchRecordEntity`, `ExportArtifactEntity`
6. **Workflows & Security Audit:** `WorkflowRunEntity`, `WorkflowStepEntity`, `AuditEventEntity`, `PasskeyCredentialRefEntity`
7. **Cloud & Sync Queue:** `CloudProviderEntity`, `SyncJobEntity`, `SyncConflictEntity`

## Strict Matter Isolation
Every document chunk query filters by `matterId` when a matter is active (`WHERE matterId = :matterId`). Cross-matter contamination in RAG retrieval or forensic audits is prohibited by DAO query predicates and enforced by automated unit tests.
