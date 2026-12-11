# Security Controls & Cryptography

## 1. Implemented Security Controls
- **Android Keystore Envelope Encryption (`KeystoreCryptoManager`):** Generates hardware-backed (where supported) 256-bit AES-GCM master key under alias `askdube_master_aes256_gcm`. Payloads are framed with magic header `AKD1` + 12-byte random IV + ciphertext + 128-bit GCM auth tag.
- **Zero-Knowledge Encrypted Cloud Backups (`S3CompatibleStorageProvider`):** Matter files are encrypted locally with `KeystoreCryptoManager` before upload; remote object keys use opaque UUID paths (`askdube-vault/<matter>/<docId>-<uuid>.akd1`) avoiding client names in URLs/headers.
- **App Lock & Auto-Timeout:** `BiometricLockManager` integrates AndroidX `BiometricPrompt` (`BIOMETRIC_STRONG | DEVICE_CREDENTIAL`). `MainActivity` observes `ON_STOP` / `ON_START` and locks the workspace whenever elapsed background time meets `lockTimeoutMinutes` (`0`, `1`, `5`, or `15` minutes).
- **WebAuthn Passkeys (`PasskeyCredentialManager`):** Uses Jetpack `CredentialManager` (`CreatePublicKeyCredentialRequest` / `GetPublicKeyCredentialOption`) against configured Cloudflare Research Gateway WebAuthn challenge endpoints. Displays `BACKEND_NOT_CONFIGURED` cleanly when no gateway is configured.
- **No Embedded Secrets:** Zero API keys, OAuth secrets, or private signing keys in code or assets. S3 credentials entered by users are encrypted at rest via Keystore in `CloudProviderEntity.encryptedConfigJson`.
- **Safe Exports:** HTML exports escape all user-controlled text (`&`, `<`, `>`, `"`, `'`) to eliminate injection risks.
