# Security Controls — Implemented Controls and Outstanding Gaps

This document records observed implementation behaviour. It is not a certification or a claim of POPIA compliance.

## Implemented controls

- **Android Keystore helpers:** `KeystoreCryptoManager` creates an AES-256-GCM key in Android Keystore and provides string encryption plus an AKD1 envelope format for encrypted payloads. The actual key alias is `askdube_vault_master_aes256`.
- **Cloud object encryption:** The S3-compatible provider encrypts bytes with an AKD1 envelope before upload. This protects the uploaded object payload when the configured provider and transfer succeed; it does not mean local source files are encrypted.
- **Encrypted S3 configuration:** S3 provider configuration JSON is encrypted before persistence in the cloud-provider entity.
- **Local reauthentication:** `BiometricLockManager` uses AndroidX BiometricPrompt with device-credential fallback. This is a local workspace lock, not remote account authentication.
- **Backup configuration:** The Android manifest disables application backup and declares backup/data-extraction rules.
- **Export encoding:** The HTML exporter escapes user-controlled text before constructing HTML output.
- **Secret separation:** The Android app does not embed production API keys or release signing private keys.

## Critical outstanding gaps

1. **Local document files are plaintext.** `DocumentIngestionService.importFromUri` copies source bytes directly into app-private `filesDir/vault`. It does not encrypt the original before writing it.
2. **Room content is plaintext at the application layer.** Document previews, extracted chunks and the FTS4 index are stored in Room without database-level encryption or field-level encryption. App-private storage and Android device encryption are not substitutes for an application-controlled encrypted database.
3. **The local lock is not a cryptographic gate.** The current biometric prompt controls UI access; the Keystore key is not configured to require biometric/device authentication for each decrypt operation.
4. **Passkeys are not implemented.** The Worker currently returns `verified: false` and does not validate signatures, durable challenges, RP/origin binding, replay protection or credential persistence. The Android client now rejects unverified responses and disables the UI flow.
5. **OAuth cloud-drive operations are incomplete.** The adapter's list, upload, download and delete operations return failure pending provider-specific implementations.
6. **S3 security still requires independent review.** Validate canonical request handling, URL/path encoding, endpoint policy, credential lifecycle, retry/idempotency behaviour and provider interoperability before enabling production sync.
7. **OCR is not available offline.** Do not silently transmit confidential scans to a third-party OCR provider.

## Required release gate

Do not use the app for privileged or highly confidential client material until encrypted local document storage and database/index protection are implemented and tested, key recovery is documented, passkey claims remain disabled, and the threat-model test suite is complete.
