# Key Management & Automated Release Signing

## 1. Android Keystore data-encryption helper

- Provider: Android Keystore.
- Actual key alias: `askdube_vault_master_aes256`.
- Cipher: AES-256-GCM.
- Current usage: selected configuration values and AKD1 cloud-object envelope encryption.

**Important:** Imported local document originals and Room/FTS4 content are not currently encrypted at the application layer. Do not interpret the existence of this key as proof that the local vault or database is encrypted.

## 2. Android debug signing

- The CI workflow creates a temporary debug keystore for the debug verification APK only.
- The generated debug key is ephemeral and is not committed or reused for production releases.
- `.gitignore` excludes all keystore formats, including `debug.keystore`.

## 3. Android release signing

The release build reads these GitHub repository secrets:
- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

A single persistent PKCS12 keystore must be generated once and retained in an encrypted offline backup. The same key must sign every subsequent update to application ID `com.aistudio.askdube.legalza`.

Preferred setup is to run `scripts/generate-release-keystore.sh` on a trusted machine with GitHub CLI authenticated for repository Actions-secret administration. This keeps the generated keystore and password summary locally available for secure backup while the script uploads the required secrets.

The guarded GitHub Actions provisioning workflow requires two repository secrets before it will generate a key:

- `ACTIONS_ADMIN_TOKEN`: a fine-grained PAT with permission to write repository Actions secrets.
- `RELEASE_KEYSTORE_BACKUP_PASSWORD`: a strong passphrase of at least 24 characters, stored separately in a password manager.

The workflow refuses to generate or overwrite a key if any of the four release-signing secrets already exists. After generation, it encrypts a PKCS12 backup with AES-256-CBC/PBKDF2 and uploads that encrypted backup as a private Actions artifact (90-day retention). Download it promptly and store it in a separate secure backup location. Keep the backup passphrase separately. The connected GitHub integration cannot access or write repository secrets, so the bootstrap fails safely when either required secret is absent.

Never commit release keys, passwords, tokens or unencrypted signing backups. Never overwrite an existing release key; doing so breaks update compatibility for already-installed APKs.
