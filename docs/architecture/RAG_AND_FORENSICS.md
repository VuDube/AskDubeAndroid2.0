# Local RAG, Citation Verification & 9-Stage Forensics

## 1. Document Ingestion & FTS4 Indexing
`DocumentIngestionService` supports SAF streaming imports and pasted text for `.pdf` (via Android `PdfRenderer` + raw PDF stream fallback + manual transcription workflow), `.docx`, `.xlsx`, `.pptx`, `.rtf`, `.csv`, `.html`, `.txt`, `.md`, and images (`.png`/`.jpg`/`.webp` flagged `OCR_REQUIRED` for practitioner transcription).
Chunks store `pageNumber`, `paragraphStart`, `paragraphEnd`, `headingPath`, `sha256Hash`, and `ocrDerived`, indexed into `document_chunks_fts`.

## 2. Prompt-Injection Guard & Verified Citations
`PromptInjectionSanitizer` scans retrieved chunks for imperative override phrases (`ignore previous instructions`, `reveal system prompt`, etc.) and tags untrusted passages cleanly before synthesis.
`LocalRagEngine.toVerifiedCitations()` only marks citations `verifiedInLocalStore = true` when backed by an actual `DocumentChunkEntity` row and SHA-256 prefix.

## 3. 9-Stage Deterministic Forensic Audit (`ForensicAuditEngine`)
Each audit creates a persistent `WorkflowRunEntity` and 9 `WorkflowStepEntity` records:
1. Source Inventory
2. Chronology Extraction (ISO & month-name South African dates)
3. Financial Reconciliation (ZAR `BigDecimal` -> cents)
4. Obligations & Deadlines
5. Evidence Register (`EV-001+` with SHA-256)
6. Admissions, Denials & Settlement Privilege (`withoutPrejudiceFlag`)
7. Cross-Document Contradiction & Date/Monetary Gap Detection
8. Parties & South African Primary Authority Extraction (Acts & `[YYYY] ZA*` neutral citations)
9. QA & Practitioner Review Completion
