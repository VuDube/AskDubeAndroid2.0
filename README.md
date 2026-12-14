# AskDube — Native Android Legal Intelligence & Litigation Workspace

AskDube is a privacy-first, offline-first native Android application built with Kotlin, Jetpack Compose, Material 3 (`NavigationSuiteScaffold` & `WindowSizeClass`), Room/SQLite FTS4, WorkManager, Android Keystore AES-256-GCM, AndroidX `BiometricPrompt`, and Jetpack `CredentialManager` for South African criminal and civil litigation practice.

## Key Capabilities
- **Adaptive Compact & Expanded Shell:** Single-pane mobile layout and dual-pane tablet/foldable layouts across Home, Chat, Matters (`13` tabs/sections + Chronology Timeline toggle), Document Library (`9` state/format filters + page-by-page `PdfRenderer` + manual OCR transcription + version history), and More.
- **Versioned Prompt, Policy & Skill Runtime:** Dynamic asset loader (`SkillRegistry`) with SHA-256 verification across system prompts, 5 safety policies, 5 JSON schemas, and 17 legal skills (`assets/prompts/manifest.json`).
- **Local Retrieval & AI Runtime (development status):** Matter-scoped FTS4 passage retrieval and prompt-injection sanitisation are present. The Qwen/Cactus runtime is scaffolding only; a bundled compatible native runtime, real inference execution, and Redmi 15C performance acceptance are still required before describing neural inference as available.
- **9-Stage Deterministic Forensic Audit:** Persists step ledger (`WorkflowStepEntity`), chronologies, SHA-256 evidence register, obligations, `BigDecimal` ZAR financial ledger, admissions/denials with `withoutPrejudiceFlag`, South African statutory/case citations, and cross-document contradiction candidates.
- **Drafting Studio & Multi-Format Export:** 19 South African templates across 12 categories (with unverified seed warnings), Find/Replace, QA placeholder & court checks, explicit practitioner approval, and SAF export to **PDF, Markdown, TXT, safe escaped HTML, RTF, and CSV** with SHA-256 `ExportArtifactEntity` logging.
- **Cloudflare Research Gateway (`backend/research-gateway/`):** De-identified research routes for Brave, Exa, and South African official sources. Passkey endpoints are not production WebAuthn verification; do not rely on them for authentication until challenge persistence, signature/COSE validation, origin/RP binding, and replay protection are implemented and tested.
- **Cloud Storage (not enabled for confidential documents):** Provider-neutral encrypted-object contracts, an Android SAF adapter, and cloud-vault recovery design are present. Existing ingestion still has plaintext originals and derived Room text; portable vault-key recovery and provider integrations are incomplete. Cloud backup/restore must remain disabled for confidential legal material until the local encryption migration and recovery acceptance tests pass.
- **CI and release pipeline:** GitHub Actions tests, lint and debug builds run on pull requests. A fail-closed signed-APK GitHub Release workflow and a Cloudflare update-gateway deployment workflow are being prepared; production release requires a persistent signing key, Cloudflare credentials, a private-repository read token, and a deployed HTTPS update endpoint. The app's update prompt is inactive until that endpoint is configured.

## Delivery status\n\nThis repository is under active development. The feature descriptions above distinguish implemented foundations from incomplete or disabled capabilities. A successful CI run does not by itself establish production readiness. See [Release and OTA Operations](docs/operations/RELEASE_AND_OTA.md) and the security/architecture documents for activation gates.\n\n## Documentation
- Architecture: `docs/architecture/`
- Security & Key Management: `docs/security/`
- POPIA & Data Minimisation: `docs/privacy/`
- Release CI/CD & Cloudflare Gateway: `docs/operations/`
- Test Plan & Redmi 15C Validation: `docs/testing/`
- Decisions: `docs/decisions/`
