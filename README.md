# AskDube — Native Android Legal Intelligence & Litigation Workspace

AskDube is a native Android application built with Kotlin, Jetpack Compose, Material 3, Room/SQLite FTS4, WorkManager, Android Keystore, AndroidX BiometricPrompt, and Jetpack Credential Manager. It is intended as a South African criminal and civil litigation workspace.

## Implemented application areas

- **Native workspace shell:** Home, Chat, Matters, Library, More, Research, Forensics, Drafting, Reports, Workflows, Cloud Connections, Model Management, Settings and Diagnostics.
- **Local persistence:** Room entities and DAOs for matters, documents, conversations, drafts, workflow records, research records, evidence, chronology, obligations, financial entries, sync jobs and audit events.
- **Document handling:** SAF import, file-type checks, extraction for selected text/document formats, PDF page rendering, local FTS4 indexing, source metadata, version records and manual transcription assistance.
- **Legal workflow scaffolding:** Deterministic forensic checks, chronology/evidence/obligation/financial registers, draft templates, draft QA warnings, explicit approval state and multiple export formats.
- **Research gateway:** Cloudflare Worker endpoints for minimised legal search, allow-listed South African legal-source retrieval, provider abstraction, request limits and basic PII pattern detection.
- **Local security primitives:** Android Keystore AES-GCM helpers, encrypted S3 credentials, encrypted cloud-object envelopes, local BiometricPrompt reauthentication and app backup disabled in the manifest.
- **CI/CD:** GitHub Actions workflows for Android tests, lint, debug APK assembly, gateway tests and a separately gated signed-release process.

## Important limitations — do not treat as production-ready

The following requirements remain incomplete and are deliberately disclosed:

1. **Local AI inference is not integrated.** The repository does not contain a verified Cactus Android runtime binding or a pinned compatible Cactus model artifact. The current Qwen-labelled download URL points to a GGUF artifact while the local filename uses a `.cactus` extension. The current legal response path is deterministic application logic plus local retrieval, not neural model output. Do not rely on it as an AI legal analyst.
2. **Local matter content is not encrypted at rest by the application.** Imported originals are copied as ordinary files under app-private storage; extracted previews and FTS4 chunks are stored in Room. Keystore encryption is currently used for selected configuration and cloud-object operations, not the complete local document/database store.
3. **Passkeys are not available.** The gateway issues challenge-shaped responses but does not validate WebAuthn signatures, bind durable challenges, prevent replay or persist verified credentials. The app disables registration/sign-in until that server-side work exists.
4. **Cloud-drive OAuth adapters are incomplete.** Google Drive, OneDrive/SharePoint and Dropbox authorization/data operations are not fully implemented. Do not treat those providers as connected or usable.
5. **Offline OCR is unavailable.** Scanned-document OCR is not bundled; the app must report this and may offer manual transcription only.
6. **Target-device acceptance has not been performed.** Redmi 15C 4G cold/warm launch, memory, thermal, OCR, inference and workflow measurements remain untested.
7. **A signed release requires persistent repository signing secrets.** The release workflow now refuses to publish an unsigned APK. No signing key is committed to the repository.

These limitations mean this repository is an engineering build, not a production-ready legal-data system. Do not place privileged or highly confidential client material into it until the local-storage encryption, security, and target-device acceptance gates are completed.

## Documentation

- Product and engineering requirements: `AskDube_PRODUCT_BRIEF.md`, `AGENTS.md`
- Frontend specification: `FRONTEND_UI_UX_PRODUCT_BRIEF.md`
- Architecture: `docs/architecture/`
- Security and privacy: `docs/security/`, `docs/privacy/`
- Release and operations: `docs/operations/`
- Tests and target-device validation: `docs/testing/`
