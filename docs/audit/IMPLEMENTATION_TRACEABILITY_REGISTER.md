# AskDube implementation traceability and release-gate register

> **Historical-baseline notice (29 December 2026):** This register was written against a 21 December 2026 source baseline. It is retained for traceability and must not be read as the current source status where entries conflict with the later live audit. The authoritative current position is `docs/audit/EXECUTION_STATUS_2026-12-29.md`, section 6, audited on branch head `a10fb5a79ea6ac4781410b7e5d37a560116ed0c9`. In particular, historical rows stating production FTS4/Room v2, no Hilt integration, chunk-limited matter deletion, or raw 256 KiB PDF inspection are superseded by the corrected source review recorded there. Rows that claim a workflow passed remain valid only for their stated historical commit/run, not for the current head.
>
**Latest audited integration head:** `e6b2788c4110ce203c26c3580774bdbee3c9658d`  
**Assessment date:** 2026-12-21 (Africa/Johannesburg)  
**Canonical working branch:** `codex/askdube-integration-2026-12-16`  
**Default branch:** `main` (`ef63ee5d293373b8f8d3511c29ddd9bdf427a33f`)  
**Status:** Active implementation; not release-ready.

This register supplements, and does not replace or weaken, `AGENTS.md`, `AskDube_PRODUCT_BRIEF.md`, or `FRONTEND_UI_UX_PRODUCT_BRIEF.md`. Those documents remain controlling. It records evidence observed against the baseline above. A source file, UI screen, test definition, CI workflow or architecture document is not proof of end-to-end operation.

## Status vocabulary

- **Verified:** the stated behaviour passed a relevant test on the identified commit/environment.
- **Implemented / unverified:** relevant code exists but end-to-end acceptance evidence is missing.
- **Partial:** only part of the requirement is implemented or only a limited path is verified.
- **Blocked:** a known defect, unavailable dependency, credential, external service, target handset or failed gate prevents acceptance.
- **Not implemented:** implementation is absent or explicitly disabled.
- **Decision required:** the product owner must settle a product/security choice; no default is inferred.

## Repository and governance baseline

| Item | Observed state | Evidence / action |
|---|---|---|
| Canonical development branch | `codex/askdube-integration-2026-12-16` | Current head recorded above. Continue changes here pending integration review. |
| Default branch | `main` remains at `ef63ee5d293373b8f8d3511c29ddd9bdf427a33f` | Do not assume development commits have been released to main. |
| Aggregate integration | PR #4 is open and draft, base `main` | Keep draft while P0 gates fail. |
| PR #3 cloud foundation | Its branch is an ancestor of the canonical integration branch | Do not separately merge its older snapshot. |
| PR #1 and PR #2 | Diverged from current integration and have overlapping changes to CI, release, Gradle, inference and tests | Do not blindly merge or cherry-pick; compare individual changes and port only demonstrably missing fixes. |
| Branch protection | Listed branches are unprotected | Release governance remains outstanding. |
| Repository visibility | Public | **Decision required** before client-confidential source/data or proprietary material is placed here. Do not change visibility without explicit approval. |
| Android application ID | Current Gradle value is `com.aistudio.askdube.legalza` | **Decision required** before any change; changing it creates a distinct Android app identity. |
| Release signing identity | Current release workflow requires a persistent PKCS#12 keystore and four GitHub Actions secrets plus a pinned certificate fingerprint | Values cannot be read through the connected GitHub interface. Never generate/overwrite a key without confirmed continuity and owner-controlled backup. |

## Requirement-to-evidence register

| ID | Requirement | Implementation evidence at baseline | Gate / status |
|---|---|---|---|
| GOV-01 | Preserve all controlling specifications | `AGENTS.md`, `AskDube_PRODUCT_BRIEF.md`, `FRONTEND_UI_UX_PRODUCT_BRIEF.md` are present | **Verified** for file presence only; retain unmodified as controlling specs. |
| GOV-02 | Single authoritative integration line | Aggregate PR #4 branch selected; PR #1/#2 diverged; PR #3 ancestor | **Partial**; review/merge to protected main still outstanding. |
| GOV-03 | Repository governance and visibility | Public repo; no listed protected branches | **Blocked / decision required**; owner must confirm visibility and protection policy. |
| BUILD-01 | Reproducible JVM/Robolectric test suite | CI #50851307244: :app:testDebugUnitTest completed BUILD SUCCESSFUL on PR merge ref e8149e845f6c1a2094634a9427d0e60d7d0c8f5c | **Verified for this tested merge ref**; 25 declared JUnit methods exist across the suite, but full requirement coverage remains incomplete. |
| BUILD-02 | Android native instrumentation executes SQLCipher tests | Run #50851307242 passed; emulator booted, Gradle BUILD SUCCESSFUL, six tests started/finished; artifact ID 17459707449 | **Verified for the six current emulator scenarios only**; Room 3/FTS5 proof is isolated and does not migrate production Room 2. |
| BUILD-03 | Lint and debug APK build | CI #50851307244: lintDebug and assembleDebug completed BUILD SUCCESSFUL | **Verified for debug build/lint on tested merge ref**; this is not a signed production APK. |
| BUILD-04 | Immutable GitHub Actions dependencies | Current workflows pin third-party actions to full commit SHAs; latest logs warn some pinned action versions use deprecated Node 20/setup-java v4 | **Partial**; preserve SHA pinning and update to supported action releases after validating replacement SHAs. |
| BUILD-05 | Deterministic gateway dependency installation | package-lock.json is committed; CI/deploy workflows use npm ci | **Implemented / verified by passing gateway job**; deployment itself remains unverified. |
| BUILD-06 | Static analysis, dependency and secret scanning | CodeQL workflow exists and passed both languages in #50851307259; Gitleaks full-history and actionlint passed in #50851307244; Dependabot config present | **Verified for scan execution**; review any existing CodeQL alert separately and retain secret-scan monitoring. |
| DB-01 | SQLCipher encrypted Room database | Encrypted database/security abstractions and migration code exist | **Implemented / unverified**; must pass Android instrumentation and migration recovery tests. |
| DB-02 | Crash-safe plaintext-to-encrypted migration | Migration path and tests exist; earlier migration tests failed to open encrypted temporary destination | **Blocked** until Android instrumentation passes including process interruption, corruption and preserved-source recovery cases. |
| DB-03 | Required FTS5 index | `AskDubeEntities.kt` imports `androidx.room.Fts4` and annotates the chunk entity with `@Fts4` | **Not implemented**; migrate to FTS5 with a versioned schema migration and SQLCipher instrumentation. |
| SEC-01 | Local encrypted-object key/path safety | Opaque-key validation and canonical-path checks exist; read/delete traversal regression test added | **Implemented / unverified** until current CI and regression tests pass. |
| SEC-02 | Secure key lifecycle/recovery | Android Keystore and envelope encryption foundations exist | **Partial**; portable recovery, rotation, revocation and second-device recovery need a threat-modelled, tested design. |
| SEC-03 | Temporary plaintext lifecycle | Temporary decrypted files are used for parse/OCR/preview | **Partial**; prove cleanup on cancellation, crash, process death and low storage; inspect backup/cache/screenshot surfaces. |
| AI-01 | Actual Cactus + Qwen3-0.6B on-device inference | `LocalInferenceEngine.kt` explicitly sets `isInferenceAdapterIntegrated = false`; model revision is unresolved; quantisation and artifact digest are unverified; model download refuses to proceed | **Not implemented / P0 blocker**. No neural generation may be represented as available. |
| AI-02 | Runtime/model supply-chain validation | No pinned compatible model/runtime binary, revision, digest and licence verification recorded in app descriptor | **Blocked**; establish exact supported artifact and verify ARM64 ABI, licence, model format and hashes. |
| AI-03 | Bounded 4 GB-device inference | Lifecycle, telemetry and one-model policy foundations exist | **Unverified**; measure PSS/native heap/latency/thermal/process death on the actual Redmi 15C. |
| RAG-01 | Full-text search uses FTS5 | FTS4 currently used | **Not implemented / P0**. |
| RAG-02 | Grounded citations and source provenance | Citation validator and chunk metadata exist | **Partial**; exact source/page/paragraph, version history, legal-source provenance and adversarial benchmark not yet accepted. |
| RAG-03 | Skills execute under validated tool contract | Skill descriptors and prompt assets exist | **Partial**; registry presence does not prove executable workflows, permission enforcement, cancellation or schema enforcement. |
| DOC-01 | Reliable PDF text extraction | PDF inspector uses bounded inspection and regex for simple text literal patterns; PDF page rendering/OCR fallback exists | **Partial / P1**; implement validated PDF parser, detect partial extraction and run malformed/compressed/encoded/mixed-content corpus. |
| DOC-02 | OCR for supported scans/images | Bundled ML Kit Latin recognition and PDF OCR path exist, with limits/provenance | **Implemented / unverified** on target phone and representative languages/documents. |
| DOC-03 | All specified exports: PDF, DOCX, PPTX, XLSX, CSV, Markdown, TXT, HTML, RTF | Export enum/dispatch currently implements PDF, Markdown, TXT, HTML, RTF, CSV | **Partial / P1**; DOCX, PPTX and XLSX exports are absent. |
| DOC-04 | Spreadsheet-safe CSV | CSV quoting exists | **Unverified / P1**; neutralise formula-leading cells and test formula injection, delimiters, quotes and multiline values. |
| STOR-01 | Local encrypted vault and Android SAF | Local vault and SAF encrypted-object foundations exist | **Partial** until instrumentation/provider tests verify persistable grants, cancellation, permission revocation and recovery. |
| STOR-02 | S3-compatible storage | SigV4 and transfer code exist | **Partial / unverified** against AWS-compatible test vectors and actual supported test endpoint. |
| STOR-03 | Google Drive, OneDrive/SharePoint and Dropbox live operations | OAuth PKCE URL/config foundation exists; list/upload/download/delete methods currently return authentication-required failures | **Not implemented** for operations. |
| STOR-04 | Large-file streaming/resumable sync | Storage contract passes byte arrays for transfer | **Not implemented** for the specified bounded-memory streaming/resumable architecture. |
| STOR-05 | Conflict history and cross-device restore | Design and data model foundations exist | **Not accepted**; requires tested key recovery, pagination, revision preservation, checksum and restore. |
| AUTH-01 | Android local biometric lock | BiometricPrompt wrapper exists | **Implemented / unverified** on Redmi device and failure/lockout/device credential matrix. |
| AUTH-02 | Server-verified passkeys | Gateway verification explicitly returns HTTP 501 until real relying-party verification exists | **Not implemented / P0 if account passkeys are in first release**. Keep UI disabled/fail-closed. |
| GW-01 | Gateway tests | Gateway unit/safety test job passed in #50851307244 | **Verified** for test suite only, not deployment or production operation. |
| GW-02 | Authenticated online research deployment | Worker code/tests exist; production remote research is default-deny; Cloudflare deployment credentials and live deployment not verified | **Blocked** pending authenticated identity, deployment, provider contracts, quotas and end-to-end tests. |
| GW-03 | Durable/global rate limiting and privacy | In-memory rate limiting and PII minimisation foundations | **Partial**; no proof of globally coordinated quotas or zero confidential-content egress. |
| LEGAL-01 | South African primary-source currency and pinpoint authority | Source catalogue and legal workflow scaffolding exist | **Not accepted**; require current official source snapshots, amendments/status checks, pinpoint matching and practitioner-reviewed benchmarks. |
| LEGAL-02 | Nine-stage forensic workflow | Deterministic 9-stage engine exists | **Partial**; test outputs for completeness/precision and practitioner review. A rule-based result is not proof of legal correctness. |
| UI-01 | Complete native screen inventory and workflows | Compose screens/navigation exist | **Partial**; spec-to-screen interaction, persistence, errors, loading, empty, offline and approval acceptance matrix outstanding. |
| UI-02 | Accessibility and visual QA | No complete automated accessibility or screenshot regression evidence found | **Outstanding**; TalkBack, font scaling, contrast, switch/keyboard, touch targets and screen-size testing. |
| OBS-01 | Privacy-preserving operations monitoring | Local telemetry and gateway logs exist | **Partial**; production crash/ANR/sync/research/release monitoring and alerting not verified; no client content may be collected. |
| REL-01 | Signed production APK with continuity | Release workflow fails closed and verifies certificate fingerprint | **Blocked**; signing secrets/variables, persistent key continuity and release workflow execution unavailable/unverified. |
| REL-02 | Release artifact, checksum and handset install | No published GitHub release or verified signed APK at baseline | **Not delivered**. |
| DEVICE-01 | Physical Redmi 15C 4G 4 GB acceptance | Emulator/host checks only; no target-device measurements | **Blocked** until actual handset tests are performed. |
| DEL-01 | Complete matter/document deletion and orphan prevention | deleteMatterCompletely() discovers files through getChunksForMatter(..., 1000), then deletes document rows; zero-chunk and beyond-limit originals can be orphaned; deletion is not a durable atomic workflow | **P0 blocker**; implement authoritative document enumeration, deletion intent/checkpoints, full derivative cleanup and orphan-scan tests. |
| NET-01 | Global offline-only egress barrier and research privacy | Direct network clients include model download, update manifest/APK, passkey and S3 verification; no single policy gates all. PII filters cover only limited patterns | **P0 blocker**; centralize egress policy and implement reviewed de-identification/consent tests. |
| SEC-04 | Android device-to-device backup key safety | allowBackup=false; device-transfer excludes database/files but does not explicitly exclude shared preferences | **Partial / P0 validation**; verify D2D behaviour on supported OEMs and prevent transfer of nonportable Keystore-wrapped secrets. |
| ARCH-01 | Hilt dependency injection | Product brief explicitly selects Hilt; current app manually wires dependencies and has no Hilt dependencies/modules | **Not implemented / required architecture gap**; integrate and test Hilt without duplicate singleton services. |

## Immediate controlled work sequence

1. **Phase 0:** keep the integration branch canonical; retain all controlling specs; maintain this register; reconcile PRs by file-level evidence; do not merge draft branches blindly. Resolve repository visibility, final application ID and permanent signing-key ownership with the product owner before changes affecting identity or data exposure.
2. **Phase 1:** make JVM CI pass; stabilise Android instrumentation; then run lint and debug build; pin Actions to immutable SHAs; add the gateway lockfile and `npm ci`; add CodeQL/dependency scanning and secret-history scan; establish branch rules once repository visibility/governance decision is settled.
3. **Phase 2:** make SQLCipher migration and FTS5 instrumentation pass, including interruption/recovery and no plaintext-loss proof. Audit the entire key and temporary-file lifecycle.
4. **Phase 3:** independently revalidate the present-day Cactus Android runtime and Qwen3 artifact before selecting an integration route. Do not integrate an archived SDK or incompatible model just to satisfy the architecture name. Implement one runtime only after its Android ARM64 and model compatibility are demonstrable.
5. **Phases 4–9:** complete grounded RAG/skills, document parsers/exports, actual provider APIs and streaming, real WebAuthn and authenticated research, complete frontend/legal practitioner acceptance, and privacy-preserving operations/security hardening.
6. **Phase 10:** perform physical Redmi 15C 4 GB tests, verify the permanent signing certificate, build/sign/verify APK and checksum, publish a GitHub Release only after all prior gates pass.

## Current workflow snapshot (baseline history)

| Run | Commit | Result | Interpretation |
|---|---|---|---|
| CI 50073315019 | `57f2fe44…` | Failed | Gateway passed; JVM failed because the new test method returned Boolean; lint/build skipped. |
| Instrumentation 50073314787 | `57f2fe44…` | Failed | ADB/emulator startup failure; did not establish SQLCipher test result. |
| CI 50099350556 | `23ca91c6…` | In progress at assessment | Contains JUnit-compatible correction; must await result. |
| Instrumentation 50099350662 | `23ca91c6…` | In progress at assessment | Must await actual Android test results; emulator infra failure remains possible. |

## Completion rule

Do not mark a row **Verified** solely because a source file, screen, workflow, descriptor, artifact or test exists. Record the exact commit, workflow/run or device, test result and evidence. A failed or infrastructure-blocked run is not a pass. Do not release or claim product completion while any P0 gate is open. Legal accuracy and client acceptance require qualified South African practitioner review; this engineering register cannot substitute for it.


---

## Execution evidence update — 19 December 2026

This addendum records changes made during the controlled implementation session. It does not change the acceptance criteria above and does not mark any product capability as accepted.

### Canonical branch changes

| Commit | Change | Evidence status |
|---|---|---|
| `56d806cfad23defd649adb4526c1d9a9cfc47981` | Separate secret-pattern scanning from Android tests; add token boundaries to prevent base64 substring false positives | Committed |
| `2039de414dff0de3b279f8216b399409cf29997b` | Explicitly disable unavailable Linux KVM acceleration in Android emulator workflow; increase boot/job timeouts and preserve logcat | Committed; rerun pending |
| `2670b271461bedcf53c78ac12d77aa732a08b94c` | Correct Cactus runtime research baseline; document archived Kotlin wrapper and maintained native Engine route | Committed; research record only |
| `d92062617696c6ef82e6b6a34f162f89555cda14` | Add Room 3.0.3 runtime/compiler version-catalog entries for isolated compatibility testing | Committed; not production migration |
| `d79f815e86505f0fef6395e76999f0e2c0bdee01` | Wire Room 3 KSP instrumentation-test dependencies without replacing Room 2 production database | Committed; compile validation pending |
| `743e3e26c2550664884e9690289c6059024d1743` | Add Room 3 + SQLCipherDriver + FTS5 encryption/reopen instrumentation proof | Committed; test execution pending |
| `97cf42bb0b4d5eefc12bd6db80f2c6797094748e` | Add immutable Gitleaks v3 full-history scan with full Git checkout | Committed |

### Verified workflow evidence

- Run `50518113545`: working-tree credential-pattern scan passed; full-history Gitleaks scan passed; Cloudflare Research Gateway tests passed.
- The Android JVM/Robolectric job initially failed before tests ran because Gradle could not resolve the Kotlin Compose plugin marker. The failed job was retried on the same commit; the retry is in progress. This is currently classified as a dependency-resolution/infrastructure failure, not a Kotlin source-test failure.
- Run `50518113468`: JavaScript/TypeScript CodeQL job passed; Kotlin/Java CodeQL job was still running at the time of this update.
- Run `50518113483`: Android instrumentation workflow was queued; no successful test result had been established at the time of this update.

### Outstanding acceptance status

- The Room 3 proof has not yet passed compilation or Android instrumentation. It is not a production Room migration.
- The emulator software-acceleration correction has not yet produced a completed instrumentation result.
- No Android debug or release APK has been verified by the current revision.
- No production signing identity, OAuth account, WebAuthn relying party, cloud provider account, Cloudflare deployment, or physical Redmi 15C acceptance has been verified in this session.
- No requirement in the 16-item product acceptance register is promoted to accepted by this addendum.

All subsequent status changes must be supported by the corresponding commit and completed test/device evidence.

## Execution evidence update — 21 December 2026

- Canonical integration head e6b2788c4110ce203c26c3580774bdbee3c9658d; PR merge ref tested by GitHub is e8149e845f6c1a2094634a9427d0e60d7d0c8f5c.
- AskDube CI #50851307244 passed secret scan/Gitleaks/actionlint, gateway tests, JVM/Robolectric, Android Lint and debug APK assembly.
- Android instrumentation #50851307242 passed; six emulator tests completed; artifact ID 17459707449 uploaded.
- CodeQL #50851307259 passed Java/Kotlin and JavaScript/TypeScript analyses.
- The emulator script wrapper was corrected and the corrected workflow now passes. This does not close production database migration or any feature acceptance gate.
- Repository remains public, PR #4 remains open/draft/unmerged, main is unprotected, no rulesets are configured, and no GitHub Release exists.
- New P0 deletion/orphan, global offline-egress/privacy and D2D backup/key-transfer findings are recorded above. Hilt is confirmed as a direct product-brief requirement.
- No signed production APK, production Cactus inference, deployed authenticated research gateway, live cloud sync, portable key recovery or physical Redmi 15C acceptance is established.