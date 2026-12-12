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

The optional GitHub Actions provisioning workflow requires a repository secret named `ACTIONS_ADMIN_TOKEN` with permission to write repository Actions secrets. The connected GitHub integration cannot access or write repository secrets. The provisioning workflow therefore fails safely when this token is absent.

Never commit release keys, passwords, tokens or unencrypted signing backups. Never overwrite an existing release key; doing so breaks update compatibility for already-installed APKs.
