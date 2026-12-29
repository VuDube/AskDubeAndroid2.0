# Architecture Decision Records — ADR-001 to ADR-005

These records describe implemented architectural decisions and explicitly distinguish them from features that remain blocked or require acceptance testing.

## ADR-001: Native Kotlin + Jetpack Compose Local-First Architecture

- **Decision:** The primary client is a native Kotlin/Jetpack Compose Android application using Room/SQLite, Coroutines/Flow, WorkManager, Android Keystore, Android BiometricPrompt, Android Credential Manager and the Storage Access Framework.
- **Database:** Production Room schema version 4 uses 25 Room entities and a separate external-content SQLite FTS5 virtual table, `document_chunks_fts`, synchronized with `document_chunks` by insert/update/delete triggers.
- **Migrations:** Explicit Room migrations `MIGRATION_1_2`, `MIGRATION_2_3` and `MIGRATION_3_4` are registered. Migration 3→4 replaces the previous FTS4 search index and rebuilds FTS5 from existing chunk rows.
- **Rationale:** Keep confidential matter data and supported document workflows local by default, enforce matter-scoped retrieval, and avoid browser exposure of service credentials.
- **Acceptance boundary:** Passing automated tests does not replace physical Redmi 15C performance, migration recovery or legal practitioner acceptance.

## ADR-002: Truthful On-Device Cactus / Qwen3-0.6B Runtime Gate

- **Decision:** Neural inference remains disabled until the exact Cactus Engine ARM64 native build, compatible Qwen3-0.6B model bundle, JNI adapter, model integrity checks and real local generation lifecycle are implemented and validated.
- **Current source state:** `CactusNativeBridge.isInferenceAdapterIntegrated` is deliberately `false`. The code probes `System.loadLibrary("cactus_engine")`; library presence alone does not mean model initialisation or inference is available.
- **Rationale:** Never simulate neural generation or imply that deterministic FTS5 retrieval is neural output. No cloud handoff or remote LLM fallback is permitted for confidential matter content.
- **Acceptance boundary:** Do not change the adapter flag or display a ready state until real model loading and successful generation are demonstrated with networking disabled and measured on the target handset.

## ADR-003: Room Schema v4 and Strict Matter Isolation

- **Decision:** Persist matters, documents, versions, chunks, conversations, forensic registers, drafting records, provider metadata, sync jobs/conflicts, export artifacts and passkey credential references in Room schema v4.
- **Retrieval:** FTS5 query text, matter scope and result limit are bound parameters in the DAO. Matter filtering is applied to retrieved rows.
- **Rationale:** Reduce cross-matter contamination and retain local source provenance.
- **Acceptance boundary:** Matter isolation must continue to be tested across every DAO, workflow, export and restore path. Database migrations require preserved-data and interrupted-migration recovery evidence.

## ADR-004: Zero-Secret Client and Cloudflare Research / Passkey Gateway

- **Decision:** External research provider credentials and relying-party WebAuthn verification belong on a separately configured gateway, not in the Android APK.
- **Current status:** Gateway tests exist and production authorisation remains fail-closed pending owner configuration and live verification. Server-side passkey registration/assertion verification is not yet accepted as implemented.
- **Rationale:** Avoid embedding provider secrets in the client and prevent unverified passkey claims.
- **Acceptance boundary:** A live gateway deployment, secure credential configuration, WebAuthn challenge lifecycle and cryptographic verification are required before production use.

## ADR-005: Automated CI/CD and Persistent Release Signing

- **Decision:** Release automation may build and publish a signed APK/AAB and checksums only using the existing owner-controlled signing identity and protected GitHub secrets.
- **Security constraint:** Never generate, replace, rotate, expose or print existing signing material. Verify signing-certificate continuity without reading secret values.
- **Current status:** CI, Android instrumentation and CodeQL have passed on commit `4e729f786ab4574c96ecbb0ffb6d26a58f890363`. Later source/documentation commits require their own completed checks. No production GitHub Release has been published.
- **Release gate:** Do not merge PR #4 or change `main` without owner approval. Do not publish until the production build is signed with the preserved identity and the artifact is verified.

## Current release posture

**NO-GO for production release.** The native application, local encrypted data architecture, FTS5 retrieval, structured offline workflows and multiple security controls are implemented. Cactus neural inference, complete provider OAuth/file operations, full WebAuthn verification, portable vault-key recovery, comprehensive offline egress proof, complete legal provenance acceptance, physical Redmi 15C testing and practitioner review remain release blockers or acceptance requirements.
