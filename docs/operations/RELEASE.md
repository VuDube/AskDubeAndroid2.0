# Release Engineering & Automated GitHub Actions Pipeline

## 1. Workflows
- **CI (`.github/workflows/ci.yml`):** Runs on every push/PR to `main`/`master`. Executes secret-leak scan, JDK 21 `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, Cloudflare Gateway `node --test`, and uploads the debug APK + test reports.
- **Release (`.github/workflows/release.yml`):** Triggered by pushing a tag (`v1.0.0`, `v1.1.0`, ...) or manually via `workflow_dispatch`. Derives monotonic `ASKDUBE_VERSION_CODE` (`1000 + GITHUB_RUN_NUMBER`) and `ASKDUBE_VERSION_NAME`, runs tests, builds R8-minified `:app:assembleRelease` and `:app:bundleRelease`, computes `SHA256SUMS.txt`, uploads workflow artifacts, and publishes a GitHub Release.
- **One-Time Key Provisioning (`scripts/generate-release-keystore.sh` / `.github/workflows/provision-signing-secrets.yml`):** Generates a 4096-bit RSA PKCS12 keystore once and stores it in GitHub Secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`) so all future updates keep the exact same signing key and `applicationId = com.aistudio.askdube.legalza`.

## 2. Conflict Resolution Note (Signing Keys vs Repo Storage)
Per `AGENTS.md §2.5` (never commit private signing keys or passwords to git) and system build constraints (do not alter `debug.keystore` / `debugConfig`), release signing keys are **never committed in plaintext**. Storing the generated keystore in GitHub Repository Secrets guarantees 100% automated CI signing and key continuity across updates without exposing key material in git history.
