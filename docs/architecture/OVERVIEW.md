# AskDube Architecture Overview

## 1. Platform & Stack
- **Application ID:** `com.aistudio.askdube.legalza`
- **Namespace:** `com.askdube`
- **Minimum SDK / Target SDK:** API 26 (Android 8.0) / API 36 (Android 16)
- **Language & UI:** 100% Kotlin + Jetpack Compose + Material 3 (`NavigationSuiteScaffold`, `WindowSizeClass` Compact/Medium/Expanded)
- **Concurrency:** Kotlin Coroutines, `StateFlow`/`SharedFlow`, Room reactive queries, WorkManager (`DocumentIngestionWorker`, `CloudSyncWorker`)
- **Backend Research & Auth Gateway:** Cloudflare Workers (`backend/research-gateway/`) using Brave Search, Exa, SA official domain allowlist, and WebAuthn passkey verification.

## 2. Package Boundaries
- `com.askdube.core.common` — AppError taxonomy, DateTime formatting (ZAR via `BigDecimal`), DeviceTelemetry, ID generation.
- `com.askdube.core.database` — Room schema v4 (`AskDubeDatabase`), 25 entities + an external-content FTS5 index, 5 DAOs, explicit `MIGRATION_1_2`.
- `com.askdube.core.datastore` — DataStore `UserPreferencesRepository` (lock timeout, offline flags, gateway URL, font scale, export format).
- `com.askdube.core.security` — `KeystoreCryptoManager` (`AKD1` AES-256-GCM envelope), `BiometricLockManager`, `PasskeyCredentialManager`.
- `com.askdube.core.prompts` — `SkillRegistry` loading versioned `assets/prompts/manifest.json`, system prompts, policies, JSON schemas, and 17 legal skills.
- `com.askdube.core.documents` — SAF streaming ingestion, SHA-256 hashing, PDF/DOCX/XLSX/PPTX/RTF/CSV/HTML/TXT/Image extractors, manual OCR transcription.
- `com.askdube.core.rag` — Matter-scoped SQLite FTS5 retrieval, verified citation resolver, prompt-injection sanitizer.
- `com.askdube.core.ai` — `LocalInferenceManager` lifecycle for `Qwen3-0.6B` / Cactus Compute JNI, explicit truthfulness guard when `libcactus_engine.so` or artifact is absent.
- `com.askdube.core.forensics` — 9-stage deterministic audit engine (`ForensicAuditEngine`).
- `com.askdube.core.research` — PII redactor + Cloudflare Gateway / SAFLII fallback (`LegalResearchService`).
- `com.askdube.core.drafting` — 19 South African legal templates across 12 categories, `DraftQaAnalyzer`, multi-format SAF exporter (PDF, DOCX, PPTX, XLSX, CSV, Markdown, TXT, HTML, RTF).
- `com.askdube.core.storage` — Provider abstractions for SAF, Local Encrypted Vault, AWS SigV4 S3/R2/B2/MinIO, and public OAuth 2.0 PKCE clients.
- `com.askdube.core.work` — WorkManager workers for background ingestion & zero-knowledge encrypted cloud sync.
- `com.askdube.ui.*` — Material 3 theme, adaptive Compact/Expanded screens, navigation routes (`AskDubeRoute`).
