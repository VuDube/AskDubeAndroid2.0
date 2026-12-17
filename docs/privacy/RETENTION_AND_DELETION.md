# Retention and Deletion

Local document records/chunks are managed through Room deletion workflows. New originals are AKD1 encrypted objects. Temporary parser/OCR/PDF preview files are cleaned after use and abandoned staging files are cleaned at startup; deletion is not a guarantee of flash-level forensic erasure.

Audit and workflow records have separate database entities; their retention and legal-hold policy requires practice approval. Android application backup is disabled. Cloud sync is not active, so no provider-side deletion or remote-retention guarantee exists.

The practice must define retention periods by matter/document class, legal holds, audit retention, draft/version retention, export handling, device disposal and user departure. Do not promise immediate erasure from flash, backups or future cloud providers until tested.
