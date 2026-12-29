# Security Controls — Verified Implementation and Outstanding Risks

This document records observed repository behaviour. It is not a security certification, a penetration-test report, or a claim of POPIA compliance.

## Implemented controls in the development branch

- **Android Keystore:** AES-256-GCM master key under the actual alias `askdube_vault_master_aes256`. Hardware backing depends on device support.
- **Encrypted document originals:** New SAF imports and pasted text are written as authenticated AKD1 encrypted objects before persistent storage.
- **Temporary plaintext staging:** Parsing/OCR and PDF preview use short-lived decrypted files in app-private cache. Cleanup is implemented but does not guarantee forensic erasure from flash storage.
- **SQLCipher foundation:** Room is configured with SQLCipher and a Keystore-wrapped random database passphrase. Migration and Android instrumentation have not yet passed acceptance.
- **Local biometric lock:** AndroidX BiometricPrompt with strong biometric/device-credential fallback controls UI access. It is not a remote identity system and does not require the Keystore key to authenticate every decrypt.
- **Export encoding:** HTML export escapes user-controlled text before constructing HTML output.
- **Release signing guard:** Gradle release tasks refuse to build without the persistent signing inputs; the release workflow checks the certificate fingerprint before publishing.

## Explicitly disabled or incomplete capabilities

1. **Cloud sync:** `CloudSyncWorker` records `REQUIRES_USER_ACTION` and returns failure. Confidential cloud upload/download/restore is disabled pending database/file encryption acceptance and portable key recovery.
2. **OAuth cloud drives:** The provider adapter exposes connection scaffolding, but list/upload/download/delete return authentication-required failures. Google Drive, Microsoft Graph/OneDrive/SharePoint and Dropbox are not production integrations.
3. **Passkeys:** Gateway verification routes return HTTP 501 with `verified:false`; the Android UI disables passkey registration/sign-in. Durable challenge storage, credential persistence, origin/RP-ID validation, cryptographic signature verification and replay protection remain outstanding.
4. **Remote legal research:** Research endpoints return HTTP 503 while `RESEARCH_GATEWAY_ENABLED` is unset and HTTP 401 for all production requests even if the flag is set; the production authorizer is default-deny until authenticated client identity is implemented. Distributed rate limiting is also not implemented. The in-memory rate limiter is isolate-local and not a security boundary. The PII guard covers only limited patterns and is not comprehensive de-identification.
5. **Neural inference:** Cactus JNI/Kotlin integration and a validated Qwen model artifact are absent. The model download UI is disabled until artifact format, revision, licence and SHA-256 are pinned. Current local responses are deterministic workflows over FTS4 retrieval, not neural generation.
6. **Database/file acceptance:** SQLCipher migration, encrypted import round-trip, interruption recovery, cache lifecycle and reference-device tests remain unverified.
7. **Secret scanning:** CI runs a heuristic pattern scan. It is not a full Git history scan or substitute for GitHub secret-scanning alerts. The connected GitHub interface did not expose secret-scanning alert state.

## Repository and release posture observed on 2026-12-16

- GitHub reports the repository as public.
- No repository rulesets are configured; branch metadata reports `protected=false` for `main` and all listed branches.
- Four pull requests are open and marked draft; none is merged.
- No GitHub Releases are present.
- CI and Android instrumentation have reported failures on earlier commits. Latest runs must pass before merge/release.
- No physical Redmi 15C 4G acceptance, production Cloudflare deployment, signing-secret verification or signed release is established.

## Required security acceptance before production

- Confirm intended repository visibility and restrict source access accordingly.
- Enable branch protection/rulesets and require passing CI, instrumentation, review and signed-release controls.
- Complete SQLCipher and AKD1 migration/instrumentation on a reference device.
- Complete portable recovery, rotation and device revocation before cloud sync.
- Implement authenticated gateway access, distributed quotas, comprehensive privacy controls and a real WebAuthn relying party.
- Complete provider-specific OAuth, storage, conflict and recovery acceptance.
- Complete a full secret/history scan, dependency/SAST review and independent security review.
