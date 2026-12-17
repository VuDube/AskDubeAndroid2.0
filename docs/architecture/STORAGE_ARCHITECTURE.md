# Storage Architecture

Room stores matters, metadata, extracted chunks, audit/workflow records and related entities. SQLCipher is configured behind Room with a random database passphrase wrapped by Android Keystore; migration and instrumentation acceptance remain pending.

New imported originals and pasted text are AKD1 AES-256-GCM encrypted objects in app-private internal storage. Parsing/OCR/PDF preview use temporary decrypted cache files. Cleanup is implemented but does not guarantee forensic erasure from flash storage.

The key hierarchy is device-bound. Portable recovery, rotation, revocation and second-device restore are not implemented. SAF and S3-compatible provider foundations exist; OAuth drive operations are incomplete. Cloud sync fails closed and no production cloud upload/restore is enabled.

See [cloud storage](CLOUD_STORAGE_HYBRID_IMPLEMENTATION.md) and [key management](../security/KEY_MANAGEMENT.md).
