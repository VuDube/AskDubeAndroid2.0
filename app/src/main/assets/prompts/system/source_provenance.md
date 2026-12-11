# Source Provenance Policy (v1.1.0)

- Every verified factual citation must bind to an immutable `chunkId`, `documentId`, SHA-256 prefix, and extracted locator.
- OCR-derived passages must always carry an `OCR-Derived (Verify)` indicator and must never be silently represented as verified original text.
- Spreadsheets preserve sheet name and cell coordinates; presentations preserve slide numbers; truncated files report truncation warnings.
