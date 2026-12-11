# AskDube — Native Android Legal Intelligence & Litigation Workspace

AskDube is a privacy-first, offline-first native Android application built with Kotlin, Jetpack Compose, Material 3 (`NavigationSuiteScaffold` & `WindowSizeClass`), Room/SQLite FTS4, WorkManager, Android Keystore AES-256-GCM, AndroidX `BiometricPrompt`, and Jetpack `CredentialManager` for South African criminal and civil litigation practice.

## Key Capabilities
- **Adaptive Compact & Expanded Shell:** Single-pane mobile layout and dual-pane tablet/foldable layouts across Home, Chat, Matters (`13` tabs/sections + Chronology Timeline toggle), Document Library (`9` state/format filters + page-by-page `PdfRenderer` + manual OCR transcription + version history), and More.
- **Versioned Prompt, Policy & Skill Runtime:** Dynamic asset loader (`SkillRegistry`) with SHA-256 verification across system prompts, 5 safety policies, 5 JSON schemas, and 17 legal skills (`assets/prompts/manifest.json`).
- **On-Device AI Governor & Local RAG:** Explicit `Qwen3-0.6B` / Cactus JNI lifecycle (`LocalInferenceManager`) with `4 GB` RAM governance, resumable HTTP `Range` downloads, matter-scoped FTS4 passage retrieval, and `PromptInjectionSanitizer`.
- **9-Stage Deterministic Forensic Audit:** Persists step ledger (`WorkflowStepEntity`), chronologies, SHA-256 evidence register, obligations, `BigDecimal` ZAR financial ledger, admissions/denials with `withoutPrejudiceFlag`, South African statutory/case citations, and cross-document contradiction candidates.
- **Drafting Studio & Multi-Format Export:** 19 South African templates across 12 categories (with unverified seed warnings), Find/Replace, QA placeholder & court checks, explicit practitioner approval, and SAF export to **PDF, Markdown, TXT, safe escaped HTML, RTF, and CSV** with SHA-256 `ExportArtifactEntity` logging.
- **Cloudflare Research & WebAuthn Gateway (`backend/research-gateway/`):** De-identified legal research across Brave, Exa, and SA official sources (`saflii.org`, `gov.za`, `judiciary.org.za`) plus WebAuthn passkey registration/login verification.
- **Zero-Knowledge Encrypted Cloud Sync:** Client-side `AKD1` AES-256-GCM encryption before WorkManager uploads to S3/R2/B2/MinIO (AWS SigV4) and OAuth PKCE client placeholders, with persistent sync job tracking and conflict resolution (`KEEP_BOTH`, `KEEP_LOCAL`, `KEEP_REMOTE`).
- **Automated CI/CD & Signing:** GitHub Actions workflows (`.github/workflows/ci.yml`, `release.yml`, `provision-signing-secrets.yml`) and `scripts/generate-release-keystore.sh`.

## Documentation
- Architecture: `docs/architecture/`
- Security & Key Management: `docs/security/`
- POPIA & Data Minimisation: `docs/privacy/`
- Release CI/CD & Cloudflare Gateway: `docs/operations/`
- Test Plan & Redmi 15C Validation: `docs/testing/`
- Decisions: `docs/decisions/`
