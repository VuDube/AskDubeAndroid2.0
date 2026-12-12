# Release Engineering & GitHub Actions Pipeline

## 1. Continuous integration

`.github/workflows/ci.yml` runs the Android unit/Robolectric tests, Android lint, debug APK assembly and Cloudflare gateway tests. The gateway test workflow uses Node.js 24 because the tests import TypeScript source directly and Node 24 supports native TypeScript type stripping.

The debug APK is a CI verification artifact only. It is not the production release artifact and must not be substituted for a persistent-key-signed release APK.

## 2. Signed release workflow

`.github/workflows/release.yml` supports:
- a version tag such as `v1.0.0`;
- a dedicated branch named `release/1.0.0`; or
- manual `workflow_dispatch` with a semantic version.

The workflow:
1. Requires all four repository signing secrets before starting a release build.
2. Decodes the existing persistent PKCS12 keystore into the ephemeral runner directory.
3. Verifies the keystore and alias.
4. Runs the Android and gateway test gates.
5. Builds the minified release APK and AAB.
6. Verifies the APK with `apksigner`.
7. Confirms application ID `com.aistudio.askdube.legalza`.
8. Records source commit, workflow run, version and certificate fingerprint in `BUILD-PROVENANCE.txt`.
9. Generates `SHA256SUMS.txt`.
10. Uploads the verified artifacts and publishes them to the private GitHub Release.

The workflow intentionally **fails closed** when signing secrets are missing. It does not publish an unsigned APK and does not rotate a signing key automatically.

## 3. One-time persistent signing-key setup

Generate one persistent key using `scripts/generate-release-keystore.sh` on a trusted machine with Java `keytool`, OpenSSL and GitHub CLI installed. Keep the PKCS12 file and generated passwords in a secure password manager. Never commit them.

From the repository directory, authenticate GitHub CLI with permission to manage repository Actions secrets, then run the script once. It creates the four secrets:
- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

The guarded workflow `.github/workflows/provision-signing-secrets.yml` requires two repository secrets: `ACTIONS_ADMIN_TOKEN` (a fine-grained PAT with Actions-secret write permission) and `RELEASE_KEYSTORE_BACKUP_PASSWORD` (at least 24 characters). It refuses to overwrite any existing signing secret, stores the four release-signing secrets, and uploads a password-encrypted PKCS12 backup as a private Actions artifact. Download the backup within 90 days and store it outside GitHub; retain the backup passphrase separately. The GitHub connection used by this assistant cannot write repository secrets, so the repository owner must add those two bootstrap secrets before the one-time workflow can succeed.

**Do not overwrite an existing release keystore.** Every subsequent update must use the exact same key. Keep an encrypted offline backup of the PKCS12 file and passwords.

## 4. Release validation status

A release is complete only after the GitHub Release exists and its APK:
- is signed with the persistent release certificate;
- passes `apksigner verify`;
- has the expected package ID;
- has a recorded SHA-256 checksum;
- is attached to the private repository's Release page.

The application is not production-ready merely because an APK is buildable. Review `README.md`, `docs/security/SECURITY_CONTROLS.md`, `docs/privacy/POPIA_SAFEGUARDS.md` and `AGENTS.md` acceptance gates before distributing it.
