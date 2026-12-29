# Retention and Deletion

Local document records/chunks are managed through Room deletion workflows. New originals are AKD1 encrypted objects. Temporary parser/OCR/PDF preview files are private cache files and are cleaned after use; abandoned staging files are cleaned at startup. Deletion is not a guarantee of flash-level forensic erasure.

Android cloud-backup and device-transfer rules explicitly exclude the complete app-private database, files directory (including the encrypted `vault/` and DataStore files), and shared preferences. The legacy full-backup rules apply the same exclusions. The application also sets `android:allowBackup="false"`. These controls prevent a Keystore-wrapped database key or private local legal data from being transferred independently of the approved recovery design; OEM/device-transfer behaviour still requires physical-device validation.

Audit and workflow records have separate database entities; their retention and legal-hold policy requires practice approval. Cloud sync is not active, so no provider-side deletion or remote-retention guarantee exists. Files exported through the Storage Access Framework are user-selected external destinations and are not automatically removed by deleting a local matter.

The practice must define retention periods by matter/document class, legal holds, audit retention, draft/version retention, export handling, device disposal and user departure. Do not promise immediate erasure from flash, backups or future cloud providers until tested.
