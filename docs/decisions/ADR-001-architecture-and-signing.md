# Architecture Decision Records (Summary ADR-001 .. ADR-005)

## ADR-001: Native Kotlin + Jetpack Compose Local-First Architecture
- **Decision:** Replace legacy React/Vite/Transformers.js browser PWA with native Kotlin + Jetpack Compose + Room FTS5 + WorkManager + Android Keystore.
- **Rationale:** Required by `AGENTS.md §2.2`; ensures deterministic offline performance on 4 GB Android handsets and eliminates browser API key exposure.

## ADR-002: Explicit Truthfulness Gate for On-Device Cactus / Qwen3-0.6B Runtime
- **Decision:** Gate neural inference behind `CactusNativeBridge.isNativeLibraryBundled()` (`libcactus_engine.so`) + verified on-disk Q4 artifact + `1.2 GB` free RAM check (`ModelLifecycleState`).
- **Rationale:** Never simulate neural generation when native libraries or model weights are absent (`AGENTS.md §2.3`); keep FTS5 retrieval, prompt-injection defense, and deterministic 9-stage forensics fully functional offline.

## ADR-003: Room schema v4 with Explicit `MIGRATION_1_2` and Strict Matter Isolation
- **Decision:** Persist all litigation registers, document versions, sync jobs/conflicts, workflow steps, export artifacts, and passkey references in Room schema v4 with `matterId` filtering across all RAG and forensic DAOs.
- **Rationale:** Prevents cross-client contamination under POPIA and attorney-client privilege.

## ADR-004: Zero-Secret Client & Cloudflare Research / Passkey Gateway
- **Decision:** Offload Brave/Exa search API keys and WebAuthn Relying Party verification to `backend/research-gateway/` (Cloudflare Workers) while enforcing client-side PII redaction + privacy preview before any network lookup.
- **Rationale:** Complies with `AGENTS.md §2.5` (no embedded API secrets in APK) while supporting real online primary-source research and Credential Manager passkeys.

## ADR-005: Automated CI/CD & Persistent Release Signing via GitHub Secrets
- **Decision:** Build and publish signed APK + AAB + `SHA256SUMS.txt` via `.github/workflows/release.yml`, provisioning a single 4096-bit PKCS12 keystore once via `scripts/generate-release-keystore.sh` into GitHub Secrets (`RELEASE_KEYSTORE_*`), while preserving `signingConfigs.debugConfig` untouched.
- **Rationale:** Guarantees identical signing identity across updates for `com.aistudio.askdube.legalza` without committing private key material or passwords into git.
