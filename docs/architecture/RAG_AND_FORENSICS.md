# Local RAG, Citation Verification & 9-Stage Forensics

## 1. Document Ingestion & FTS4 Indexing (known FTS5 specification gap)
`DocumentIngestionService` supports SAF streaming imports and pasted text for `.pdf`, `.docx`, `.xlsx`, `.pptx`, `.rtf`, `.csv`, `.html`, `.txt`, `.md`, and images. Bundled ML Kit Latin-script OCR is used for image imports and scanned PDF pages (PDF OCR is bounded to 100 pages per import); parser/OCR failures remain explicit and may require practitioner transcription. Format-specific extraction and OCR acceptance still require corpus testing.
Chunks store `pageNumber`, `paragraphStart`, `paragraphEnd`, `headingPath`, `sha256Hash`, and `ocrDerived`, indexed into `document_chunks_fts` using Room `@Fts4`. The controlling product brief specifies SQLite FTS5; FTS4 is the current implementation and is a documented specification deviation pending a tested FTS5 migration or an explicitly approved compatibility decision.

## PDF extraction safety boundary

The Android `PdfRenderer` API renders PDF pages but does not provide a reliable text layer or text-to-page mapping. The ingestion service therefore does not scrape raw PDF byte samples for PDF string operators and does not promote such samples to fully extracted text. PDF ingestion records the page count and routes rendered pages through offline OCR, retaining explicit page markers for processed pages. OCR-derived passages remain marked as OCR-derived and require comparison with the original. Documents beyond the configured OCR page ceiling are explicitly reported as partially processed; unprocessed pages are not silently treated as reviewed.

A production-quality selectable-text PDF parser with source-page mapping remains a separate acceptance requirement. Until integrated and validated, the safe OCR/manual-review path takes precedence over guessed text or page citations.

## 2. Prompt-Injection Guard & Verified Citations
`PromptInjectionSanitizer` scans retrieved chunks for imperative override phrases (`ignore previous instructions`, `reveal system prompt`, etc.) and tags untrusted passages cleanly before synthesis.
`CitationValidator` marks a citation verified only when the persisted chunk/document IDs match, the stored SHA-256 is a valid 64-character digest, the 12–64-character hexadecimal prefix matches, and the complete normalised 12–500-character excerpt is present in the stored chunk. Regression tests cover blank excerpts and weak prefixes; CI acceptance remains pending.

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
