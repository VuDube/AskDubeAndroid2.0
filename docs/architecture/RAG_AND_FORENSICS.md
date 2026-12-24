# Local RAG, Citation Verification & 9-Stage Forensics

## 1. Document Ingestion & FTS4 Indexing (known FTS5 specification gap)
`DocumentIngestionService` supports SAF streaming imports and pasted text for `.pdf`, `.docx`, `.xlsx`, `.pptx`, `.rtf`, `.csv`, `.html`, `.txt`, `.md`, and images. Bundled ML Kit Latin-script OCR is used for image imports and scanned PDF pages (PDF OCR is bounded to 100 pages per import); parser/OCR failures remain explicit and may require practitioner transcription. Format-specific extraction and OCR acceptance still require corpus testing.
Chunks store `pageNumber`, `paragraphStart`, `paragraphEnd`, `headingPath`, `sha256Hash`, and `ocrDerived`. Production schema version 4 replaces the previous external-content FTS4 table with an FTS5 external-content index over the existing `document_chunks` rows, synchronized through insert/update/delete triggers. The Room 2 DAO binds FTS query, matter scope and result limit through `SimpleSQLiteQuery`; the FTS expression is never interpolated into SQL. New databases create the same FTS5 structure during Room's onCreate callback. The migration rebuilds only the search index from the original chunk table; it does not rewrite document originals or chunk records.

## PDF extraction and page provenance

Selectable-text PDFs are parsed with the Apache-2.0 PDFBox-Android port, version 2.0.27.0. The parser reads one page at a time with PDFTextStripper, retains the actual 1-based PDF page number, and uses the library's temporary-file-backed MemoryUsageSetting under the app-private cache directory. It enforces a 200 MiB source-file ceiling, 256 MiB maximum scratch-file budget, 100-page per-import ceiling and 4,000,000-character extracted-text cap. PDFBox resource initialization is performed once and each document is closed in a bounded use scope.

Pages with no selectable text are explicitly identified and rendered individually through the existing offline ML Kit OCR engine. Digital text is retained alongside OCR-derived pages; the whole document is conservatively marked OCR-derived when any page required OCR. The chunker receives explicit page markers generated from PDFBox's page iteration or PdfRenderer's page index. If the parser cannot safely open the PDF, or a page/file/text ceiling is reached, extraction remains OCR-required or partial and never promotes a guessed locator to verified provenance. Password-protected files that cannot be opened with an empty password remain review-required.

PDFBox's text order can vary for multi-column layouts and complex encodings; extracted passages must still be checked against the original by the practitioner. Automated tests prove selectable-text extraction and page-locator propagation plus blank-page OCR routing, but do not replace corpus validation, very-large-file testing or physical Redmi 15C memory/thermal profiling.

## Office export formats

AskDube provides dependency-light Office Open XML export generation for DOCX, XLSX and PPTX in addition to PDF, Markdown, TXT, HTML, RTF and CSV. DOCX includes a WordprocessingML main document part, XLSX includes a workbook and inline-string worksheet, and PPTX includes a presentation, slide, master, blank layout and theme. All user-derived text is XML-escaped; spreadsheet cells use inline strings rather than formulas. Exports carry the practitioner-review notice and a SHA-256 digest through the common export result.

Office export generation rejects input above 1.5 million combined characters before package assembly to bound transient heap use on low-memory devices. The current automated tests parse every generated XML/relationship part, verify internal relationship targets resolve, check required package parts, safe text escaping and output checksums, and exercise multi-slide output. These tests still do not replace application-level opening/rendering validation.

The current automated tests assert required package parts, safe text escaping and output checksums. They do not replace validation in Microsoft Office/LibreOffice on physical target devices, complex-document layout testing, or large-export memory profiling. Exports remain review drafts and do not imply legal approval.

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
