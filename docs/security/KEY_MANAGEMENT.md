# Key Management & Automated Release Signing

## 1. Runtime Data Encryption Key
- **Keystore Provider:** `AndroidKeyStore`
- **Alias:** `askdube_master_aes256_gcm`
- **Cipher:** `AES/GCM/NoPadding` (256-bit key, 96-bit random IV per encryption call)
- **Usage:** Encrypts S3 credentials, OAuth configuration JSON, and cloud vault backup blobs prior to upload.

## 2. Android APK / AAB Signing Keys
To preserve update compatibility across all releases of `com.aistudio.askdube.legalza` **without violating `AGENTS.md §2.5`** (never commit private signing keys or passwords to git):

1. **Debug builds:** Use the repository's `debug.keystore` / `debug.keystore.base64` via `signingConfigs.debugConfig` (untouched).
2. **Release builds:** `app/build.gradle.kts` reads `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` from environment variables.
3. **Automated Provisioning:** Run `./scripts/generate-release-keystore.sh` once (or trigger `.github/workflows/provision-signing-secrets.yml`) to create a 4096-bit RSA PKCS12 keystore (`askdube-release.p12`) valid for 25 years and register the 4 `RELEASE_KEYSTORE_*` secrets in GitHub Repository Secrets.
4. **Update Continuity:** Every `v*` tag push or manual release workflow run decodes the exact same `RELEASE_KEYSTORE_BASE64` secret in an ephemeral runner directory, signs both `.apk` and `.aab`, publishes SHA-256 checksums, and deletes the temporary keystore file in `if: always()`.
