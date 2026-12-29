# AskDube execution status and corrected forensic register — 29 December 2026

**Repository:** `VuDube/AskDubeAndroid2.0`  
**Branch:** `codex/askdube-integration-2026-12-16`  
**Audited source head:** `a10fb5a79ea6ac4781410b7e5d37a560116ed0c9`  
**Aggregate PR:** #4, open and draft, based on `main`  
**Release decision:** **NO-GO — no production-signed APK published.**

This register supersedes stale implementation descriptions in earlier audit addenda where explicitly noted. It does not weaken `AGENTS.md`, `AskDube_PRODUCT_BRIEF.md` or `FRONTEND_UI_UX_PRODUCT_BRIEF.md`. It distinguishes source implementation, automated evidence, target-device acceptance, external configuration and production release.

## 1. Latest verified automated evidence

The exact source commit immediately preceding this documentation/copy-only update was `9261c95343b2f4d6612e27b4528ff01b89fb532d`.

| Workflow | Run | Result | Verified scope |
|---|---:|---|---|
| AskDube CI | [52384326792](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/52384326792) | **Success** | Secret/private-key scan, gateway tests, JVM/Robolectric task, Android lint and debug APK assembly |
| Android Native Instrumentation | [52384326737](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/52384326737) | **Success** | SQLCipher/Room emulator instrumentation suite |
| CodeQL | [52384326783](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/52384326783) | **Success** | Java/Kotlin and JavaScript/TypeScript analyses |

These are successful automated workflows on the stated source head. They do not prove physical-device performance, production cloud connectivity, legal correctness, provider OAuth, signing continuity or production release readiness. CI produced a **debug APK**, not a production-signed APK. The documentation and UI terminology commits after that source head require fresh CI evidence on the new head before merge/release.

## 2. Corrections to prior audit descriptions

### 2.1 Production database and FTS5

Earlier audit text incorrectly described the current production database as Room v2 / FTS4 and the FTS5 implementation as only an isolated Room 3 proof. The source at the audited head shows:

- Production `AskDubeDatabase` is Room schema version **4**.
- The version catalog pins Room **2.8.5** and SQLCipher Android **4.22.0**.
- Production uses `MIGRATION_3_4` to replace the prior FTS4 table/triggers with an FTS5 external-content index named `document_chunks_fts`, backed by the existing `document_chunks` rows.
- Explicit insert/update/delete triggers synchronize the index.
- A shared `fts5IndexCallback()` creates the same FTS5 structure for new databases.
- DAO search uses a bound `SimpleSQLiteQuery`; the FTS expression, matter ID and limit are bound rather than interpolated into SQL.
- `VaultDatabaseSecurityInstrumentedTest` exercises encrypted fresh database creation, FTS5 indexing, insert/update/delete synchronization and encrypted close/reopen.
- `Room3SqlCipherFts5CompatibilityTest` also contains a production-style FTS migration fixture and a separate Room 3 compatibility probe.

**Current status:** production FTS5 implementation exists and the associated emulator suite passed on commit `9261c953`. It is no longer accurate to call production search FTS4 or to say production has no FTS5 migration. Remaining acceptance: prove every shipped schema path with realistic preserved data, interrupted migration/recovery, inspect committed Room schema history, and measure production query correctness/latency on the Redmi 15C. The separate Room 3 probe is not the production database.

### 2.2 Nine-format export

The exporter now declares and renders all nine required formats: PDF, DOCX, PPTX, XLSX, CSV, Markdown, TXT, HTML and RTF. Tests inspect OOXML package parts, parse XML/rels securely, verify relationship targets, check escaping and hashes, verify PPTX pagination, and reject oversized export input.

**Current status:** implementation and automated structural tests are present. Not yet accepted as fully interoperable with Microsoft Office/LibreOffice or as feature-complete legal document exports. DOCX/PPTX/XLSX currently use a custom minimal OOXML package writer; complex styles, tables, footnotes, formulas, multiple worksheets, notes, images and full fidelity remain unproven. Independent office-suite open/render tests and format-specific content comparisons remain required.

### 2.3 Hilt dependency injection

Hilt is now present in the version catalog and app Gradle plugin/dependencies. `AskDubeApplication` uses `@HiltAndroidApp`, `MainActivity` uses `@AndroidEntryPoint`, `AskDubeViewModel` uses `@HiltViewModel`/constructor injection, and `AppModule` provides application-scoped services.

**Current status:** Hilt is integrated into the application graph; earlier statements that the app has no Hilt dependency or uses only manual wiring are stale. Remaining acceptance: exercise startup/process recreation and verify every production service has one intended scope; review WorkManager worker injection if/when workers require constructor-injected dependencies.

### 2.4 Matter deletion

`MatterDeletionService` now enumerates documents from the authoritative `getDocumentsForMatter(matterId)` query rather than a chunk-limited list. It validates local paths against the private vault, removes matter-linked Room records in a transaction, then deletes unreferenced encrypted originals. Cleanup failure is returned as incomplete; startup vault reconciliation is intended to retry orphan cleanup. SAF exports and remote-provider copies are explicitly outside this local operation.

**Current status:** the previous specific defect involving zero-chunk documents and a 1,000-chunk cap is corrected. Remaining acceptance: durable deletion intent/checkpoint and crash/restart reconciliation tests; comprehensive dependency/retention review; verify all derivatives and provider copies are covered by a separate explicit deletion workflow; prove no orphaned object remains after restart. Do not describe this local deletion as remote or universal deletion.

### 2.5 Document ingestion and provenance

The importer now encrypts the original into the private AKD1 vault, decrypts only into private staging for parsing, verifies SHA-256, deletes staging after processing, and records extraction warnings. PDF uses PDFBox-Android page-aware extraction with bounded temporary-file parsing, per-page text, actual page numbers, configured page and text limits, and explicit OCR-required/partial status. DOCX/XLSX/PPTX use bounded ZIP entry streams and hardened XML parsing. Chunk records preserve page and extracted-block locators.

**Current status:** the old claim that PDF text is only inspected as a 256 KiB raw stream is stale. Remaining acceptance: OCR execution and OCR confidence/locators, parser feature coverage for complex Office documents, legacy OLE2 formats (unsupported unless a tested parser is added), large-file streaming/chunk persistence without full extracted-text retention, crash/cancellation cleanup, and physical 4 GB memory tests. Do not label partial extraction as complete.

### 2.6 Offline network policy and S3 hardening

The persisted offline-only policy is passed into known research, S3, OAuth verification, passkey, model-download and update operations. The latest S3 code rejects non-HTTPS or malformed endpoint configuration, disables automatic HTTP redirects on signed requests, and validates opaque object keys before remote download/delete.

**Current status:** individual known paths have fail-closed policy checks; this is not yet proof of a global egress boundary. Packet-level tests must verify all application/background paths, redirects, DNS/endpoint changes and update downloads while offline-only mode is active. Privacy redaction remains a limited pattern-based de-identification aid, not comprehensive anonymisation.

## 3. Remaining release blockers

### P0 — must close before production APK

1. **Real Cactus/Qwen3 inference:** `CactusNativeBridge.isInferenceAdapterIntegrated` remains explicitly false. No validated native runtime binary, JNI binding, exact runtime-compatible model bundle, pinned revision/digest or working generation lifecycle is shipped. The app must continue to fail closed and clearly identify retrieval-only mode.
2. **Model/runtime compatibility:** current official Cactus documentation describes building the Android native library from source and a JNI API, but the public model formats and Android runtime compatibility require exact pinning. The upstream issue about published AAR/model weight incompatibility remains an important compatibility warning. Do not download or bundle a candidate until a reproducible ARM64 build and model load/generation test pass.
3. **Legal source provenance:** PDF page locators are now page-aware, but full source locator support for DOCX/XLSX/PPTX, web sources, versioned originals, quote-to-original revalidation, authority currentness/binding status and South African practitioner-reviewed golden corpus remain incomplete.
4. **Forensic workflow acceptance:** matter preflight, deterministic identifiers, invalid-date handling and evidence fingerprinting have been improved. Full resumable stage transactions, exhaustive evidence-to-issue mapping, source coverage, financial reconciliation correctness, candidate-versus-proven contradiction labelling, criminal/civil workflow corpus and practitioner sign-off remain outstanding.
5. **Document ingestion:** bounded page-aware PDF extraction and hardened OOXML parsing are present, but full declared-format coverage, OCR, legacy format handling, streaming/bounded-memory persistence and target-device acceptance are not.
6. **Authentication and recovery:** local biometrics/Keystore are not server passkeys. Gateway passkey verification still returns HTTP 501/fails closed because durable single-use challenge storage, credential persistence, origin/RP-ID verification and signature verification are not implemented. Portable vault-key recovery is not implemented.
7. **Global offline/privacy boundary:** known clients have policy checks, but a complete egress inventory and packet-level proof are outstanding. Pattern-based redaction does not establish anonymisation of names, addresses, matter identifiers or confidential context.
8. **Production signing and APK release:** no GitHub Release exists. The release workflow requires a protected `main`, exact successful push-event CI/instrumentation/CodeQL runs on the release commit, valid owner-configured signing secrets and certificate fingerprint, and a deployed HTTPS update manifest. Main was observed unprotected and must not be altered without owner approval. Preserve the existing signing identity; do not generate/rotate secrets.

### P1 — required integrations and acceptance

1. **Cloud drive operations:** Drive, OneDrive, SharePoint and Dropbox adapters can construct PKCE authorisation URLs and perform limited token checks, but actual list/upload/download/delete operations still fail with authentication-required results. No complete token exchange/refresh/revocation, provider folder/versions API, account consent, real-account tests or resumable transfer exists.
2. **S3 scale:** S3-compatible operations exist but use byte-array transfer APIs and lack tested multipart/resumable large-file sync, bounded-memory streaming, conflict history and real-provider acceptance.
3. **Biometric gate for provider operations:** verify every credential retrieval and sensitive provider action is gated by biometric reauthentication, separately from OAuth authorisation.
4. **Cloudflare legal research gateway:** gateway unit/safety tests pass, but production authorisation defaults to denial. Cloudflare credentials and production provider configuration remain owner-controlled; no deployment/live end-to-end proof exists.
5. **UI and accessibility:** the Compose shell and workflows exist, but every visible action, persistence state, error/cancellation, TalkBack, large text, keyboard, landscape/adaptive layout and visual regression path needs full acceptance.
6. **Performance:** no Redmi 15C 4G 4 GB physical-device benchmark exists. Cold/warm launch, PSS/native heap, import/search/export, inference, thermal, battery, memory pressure and offline egress must be measured on the actual handset.
7. **Legal practitioner review:** South African practitioner validation remains deferred until the complete review package is ready.

## 4. Release governance and owner-controlled dependencies

- Keep PR #4 open/draft and `main` unchanged until all gates are closed and the owner explicitly approves merge.
- Do not inspect, overwrite or rotate existing GitHub signing secrets. Verify certificate continuity only through the release workflow's comparison against the owner-pinned fingerprint.
- Do not claim Cloudflare deployment until the owner configures credentials and a live health/auth/provider test succeeds.
- Do not enable cross-device restore until portable key recovery and provider restore tests pass.
- Physical Redmi 15C validation and practitioner review remain explicit later acceptance gates.

## 5. Current decision

**NO-GO for production release.** The last fully verified commit remains `9261c95343b2f4d6612e27b4528ff01b89fb532d` (CI, emulator instrumentation and both CodeQL analyses passed). The newer current branch head `a10fb5a79ea6ac4781410b7e5d37a560116ed0c9` has only partial workflow evidence so far; do not describe it as fully verified. No production-signed, side-install-ready APK has been published to GitHub Releases. A debug APK is not a substitute.

No process can guarantee zero defects, legal correctness or “best possible” performance without measured target-device and practitioner evidence. Completion must be established by repeatable tests and explicit acceptance records, not by source presence or green CI alone.


## 6. Live verification addendum — 29 December 2026

This section is the authoritative live update for the source state checked on 29 December 2026. It supersedes the older head/status labels and any conflicting 21 December traceability rows. Source files and run links were read directly from the public GitHub repository; status labels below reflect the API state at the time of this update.

### 6.1 Current branch, PR and workflow evidence

- Latest app-code commit reviewed: `a10fb5a79ea6ac4781410b7e5d37a560116ed0c9`. The later PR head `4f3f717c35d26af73a4d96512e3e4bf30bfdb7f5` is an audit-documentation-only commit; the app source is unchanged from `a10fb5a`.
- Parent source head: `e65518b883615508a0d777aca26f55ad26f71723`.
- PR #4 remains open, draft, mergeable and unmerged; base is `main` at `ef63ee5d293373b8f8d3511c29ddd9bdf427a33f`.
- Latest CI run: [52580836976](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/52580836976). Secret/private-key scan and Gitleaks/actionlint job: **passed**. Cloudflare gateway tests: **passed**. JVM/Robolectric, lint and debug APK job: **in progress** when checked.
- Latest Android instrumentation run: [52580837136](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/52580837136), attempt 2. Emulator instrumentation was **in progress** when checked. Attempt 1 was cancelled; neither cancellation nor an unfinished rerun is a pass.
- Latest CodeQL run: [52580836969](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/52580836969), attempt 2. Java/Kotlin analysis was **in progress**; JavaScript/TypeScript leg was **cancelled** when checked. Full CodeQL acceptance on this head is therefore not established.
- The most recent fully verified source head remains `9261c95343b2f4d6612e27b4528ff01b89fb532d`, with CI [52384326792](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/52384326792), instrumentation [52384326737](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/52384326737), and CodeQL [52384326783](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/52384326783) all recorded successful. The earlier `4e729f7…` head likewise has successful CI, instrumentation and CodeQL records.

### 6.2 Source change committed after the supplied update

Commit [`a10fb5a79ea6ac4781410b7e5d37a560116ed0c9`](https://github.com/VuDube/AskDubeAndroid2.0/commit/a10fb5a79ea6ac4781410b7e5d37a560116ed0c9) changes:

- `ForensicAuditEngine.kt`: both legislation and judgment extraction now call a common source-locator formatter rather than interpolating `p.${chunk.pageNumber}`.
- An unavailable page is rendered as `page locator unavailable`, never `p.0`.
- An unavailable extracted-block range is rendered as `extracted block locator unavailable`, never `block 0`.
- `ForensicsAndCryptoTest.kt`: adds regression assertions for unknown page/block values and for a valid page/block range.

This is a targeted provenance correction, not proof of full legal citation provenance. The new commit still requires all relevant current-head CI, emulator and CodeQL checks to complete successfully.

### 6.3 Additional verified corrections and remaining evidence gaps

The current source confirms these corrections relative to older audit rows:

- Production Room database is schema v4 with Room 2.8.5 / SQLCipher Android 4.22.0 and a production FTS4-to-FTS5 migration path. This supersedes historical traceability rows that describe production as Room v2/FTS4.
- Hilt is in the Gradle plugin/dependency set; `AskDubeApplication`, `MainActivity`, `AskDubeViewModel` and `AppModule` use Hilt annotations/bindings. This supersedes the historical row claiming Hilt is absent.
- Matter deletion uses the authoritative matter-document query and a Room transaction for metadata removal; the earlier specific chunk-limit/zero-chunk enumeration defect is corrected. Durable crash/restart deletion-intent and external-copy cleanup acceptance remain open.
- Forensic preflight validates matter existence, selected document existence, matter ownership and chunk ownership before writing the workflow. Stable run/finding IDs and invalid-date rejection are present. Full resumability, cryptographic original revalidation, financial accuracy and legal-practitioner review remain open.
- PDFBox page-aware extraction and bounded OOXML ZIP/XML handling are present. OCR, complex Office fidelity, streaming extraction/index persistence and target-device memory validation remain open.
- Cloud-drive list/upload/download/delete methods still return failure for the OAuth adapter. S3 still uses byte-array transfer contracts and lacks accepted multipart/resumable streaming. CloudSyncWorker deliberately fails closed pending portable key recovery and data-protection acceptance.
- The exported Room schema setting is enabled, but no tracked `app/schemas` directory/schema JSON files were present in the inspected recursive repository tree. Committed schema history and reproducible migration fixtures remain an acceptance gap.

### 6.4 Cactus runtime compatibility research

The current app source still explicitly sets `CactusNativeBridge.isInferenceAdapterIntegrated = false`; the exact model descriptor revision, quantisation, URL, expected SHA-256 and size remain unresolved. No neural generation lifecycle is enabled.

Upstream findings checked on 29 December 2026:

- Cactus documentation describes building `libcactus_engine.so` for Android ARM64 and integrating the JNI declarations directly; see [Android Build](https://docs.cactuscompute.com/v2.2.1/android/) and [Kotlin bindings](https://docs.cactuscompute.com/v2.2.0/kotlin/).
- The earlier official `cactus-kotlin` repository is archived/read-only; see [repository status](https://github.com/cactus-compute/cactus-kotlin).
- Upstream issue [#795](https://github.com/cactus-compute/engine/issues/795) remains open and reports a model-weight tensor-format mismatch with the published `cactus-android:1.4.3-beta` AAR.
- Cactus publishes explicit [runtime/weight compatibility guidance](https://github.com/cactus-compute/engine/blob/main/docs/compatibility.md): weight revisions must be paired with compatible engine versions.

**Engineering decision:** do not add the older AAR or claim Qwen3 readiness based only on library presence. The remaining work is to select and pin a maintained engine source revision, build its Android ARM64 native library reproducibly, choose the matching Qwen3-0.6B weight revision/quantisation, verify the exact artifact and licence/hash, and demonstrate load/generate/stream/cancel/unload on the physical Redmi target.

### 6.5 Live repository release posture

- GitHub Releases endpoint returned **zero releases**.
- `main` remains unprotected; its branch metadata reported `protected: false`. Repository rulesets endpoint returned an empty list.
- PR #4 remains open/draft/unmerged; no merge or main-branch mutation was performed.
- The release workflow requires protected `main`, successful push-event CI/instrumentation/CodeQL on the exact release commit, persistent owner-controlled signing identity, certificate fingerprint and a deployed HTTPS update manifest. No release signing secrets were inspected or changed.

**Current release decision remains NO-GO.** A successful debug build is not a production-signed APK. Physical Redmi 15C testing, legal practitioner approval, owner-controlled credentials/configuration and completed release gates are still required.
