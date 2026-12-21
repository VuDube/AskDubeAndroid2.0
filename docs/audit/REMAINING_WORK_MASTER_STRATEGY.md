# AskDube — Remaining Work Forensic Audit and Master Completion Strategy

**Audit date:** 2026-12-21 (Africa/Johannesburg)  
**Audited repository:** `VuDube/AskDubeAndroid2.0`  
**Canonical implementation branch:** `codex/askdube-integration-2026-12-16`  
**Audited head before this document:** `2cf04fb9bd4313cc96f2d2ed1381abbfe6598b93`  
**Default branch baseline:** `main` at `ef63ee5d293373b8f8d3511c29ddd9bdf427a33f` (last confirmed)  
**Aggregate PR:** #4, open and draft, based on `main`  
**Status:** Incomplete; no production APK or published release.

## 1. Purpose, authority and evidence standard

This audit is an implementation and release-gate supplement. It does not replace or weaken `AGENTS.md`, `AskDube_PRODUCT_BRIEF.md` or `FRONTEND_UI_UX_PRODUCT_BRIEF.md`. Those documents remain controlling. The audit distinguishes source presence, successful compilation, automated test execution, integration acceptance, physical-device acceptance and production deployment. These are different evidence levels.

A feature is not accepted because a screen, class, interface, workflow, test fixture or architecture document exists. It is accepted only when its real implementation is exercised by a relevant test and the required target environment, security, recovery and user-acceptance gates pass. Test fixtures are permitted in tests only and must not become production legal content or simulated provider responses.

No engineering process can guarantee legal correctness or zero defects. The objective is to meet the written requirements and demonstrate them with reproducible evidence, not to claim certainty unsupported by tests.

## 2. Repository and CI state

### 2.1 Integration state

- PR #4 is still open and draft; it has not been merged to `main`.
- At the audited head, PR #4 contained 231 commits and changed 85 files (GitHub PR metadata).
- The default branch remains separate from the integration work.
- The repository has no published GitHub Release at the time of this audit.
- The app's current Gradle identity is `com.aistudio.askdube.legalza`, `minSdk = 26`, `targetSdk = 36`. These are observed settings, not an instruction to change them.
- Do not merge PR #4 or publish an APK while any P0 release gate below is open.

### 2.2 Latest automated evidence

On commit `e68b534b9ede83ba3371e1a0f2e13f0eefc31d75`:

- AskDube CI run #50646145555 completed successfully (gateway tests, security scan, JVM/Robolectric, lint and debug build).
- CodeQL run #50646145565 completed successfully.
- Android instrumentation run #50646145560 executed Gradle `:app:connectedDebugAndroidTest`; Gradle reported `BUILD SUCCESSFUL`, with 6/6 instrumentation test cases completed, zero skipped and zero failed. The workflow job nevertheless ended failed because the action's script was run by `/bin/sh` while using Bash-only `${PIPESTATUS[0]}`, producing `Bad substitution` after Gradle had succeeded.
- The shell wrapper was corrected in commit `2cf04fb9bd4313cc96f2d2ed1381abbfe6598b93`: Gradle output is redirected to a log, the exit code is captured with POSIX `$?`, the log is printed, and logcat is captured. This avoids the non-POSIX Bash variable.
- On `2cf04fb9bd4313cc96f2d2ed1381abbfe6598b93`, new CI run #50824389662, instrumentation run #50824389668 and CodeQL run #50824389628 were started. Gateway tests and secret/Gitleaks/actionlint checks had passed in #50824389662; Android JVM/Robolectric and Java/Kotlin CodeQL were still running when this audit note was written. Instrumentation #50824389668 was still running. These runs must be checked again before accepting the workflow correction.
- The Room 3/SQLCipher/FTS5 probe is an isolated test database, not the production AskDube database. It does not itself migrate the production Room 2 schema.

### 2.3 Verified versus unverified

| Area | Current evidence | Acceptance status |
|---|---|---|
| Kotlin/Compose application shell | Native source and debug build exist | Partial; full screen/interaction/device acceptance outstanding |
| JVM/Robolectric, lint, debug APK | Passed on prior integration head; latest corrected head reruns pending | Verified on prior head; latest rerun pending |
| CodeQL | Passed on prior integration head; latest corrected head rerun pending | Verified on prior head; latest rerun pending |
| Gateway tests and secret scan | Passed on corrected head #50824389662 | Verified for test/security-scan scope only |
| Room 3 + SQLCipher + FTS5 isolated probe | Included in successful Gradle instrumentation execution on e68b534; wrapper falsely failed after Gradle | Test execution passed; corrected workflow rerun pending |
| Production Room 3/FTS5 migration | Production app still uses Room 2.7.1 / FTS4 | Not implemented / release blocker |
| Cactus/Qwen neural inference | Adapter flag is explicitly false; model revision and quantisation unresolved | Not implemented / release blocker |
| Production WebAuthn | Verification endpoint returns HTTP 501 | Not implemented; fail-closed |
| Research gateway | Production authorizer defaults to denial; Cloudflare deployment not verified | Not operational / release blocker if online research is required |
| Cloud-drive providers | OAuth adapter can verify some bearer tokens but list/upload/download/delete return failure | Not implemented |
| S3 provider | Basic operations exist, but byte-array handling and lack of resumable multipart transfer do not meet large-file acceptance | Partial / unaccepted |
| Target handset | Redmi validation report marks launch, memory, model, thermal and workflow tests not executed | Not tested |
| Signed production APK | No release, no confirmed signing setup or live update endpoint | Not delivered |

## 3. Confirmed outstanding implementation and acceptance work

### P0 — Release-blocking correctness, security and core functionality

#### P0.1 Production database and FTS5 migration

**Observed:** Production `AskDubeDatabase` is Room 2 with schema version 2 and a SQLCipher open-helper factory. The production full-text entity remains Room 2 `@Fts4`. Room 3.0.3 and its compiler/runtime are present only for Android instrumentation proof. The separate Room 3 test uses SQLCipher Android 4.21.0's `SQLCipherDriver`, creates an FTS5 table, inserts/searches, checks that the database header is not plaintext SQLite, closes and reopens.

**Required work:**
1. Preserve a tested backup/rollback path for existing encrypted and legacy databases.
2. Design the Room 2 → Room 3 production schema migration, including FTS4 → FTS5 rebuild, triggers/indexes, row counts, foreign keys and metadata preservation.
3. Prove migrations from every shipped schema version using realistic deterministic test fixtures.
4. Test wrong key, interrupted migration, process death, disk-full, schema mismatch, rollback and reopen.
5. Only switch production DAO/database wiring after instrumentation and data-preservation tests pass.
6. Keep encryption enabled throughout; never use plaintext SQLite as a fallback.
7. Verify production query plans, FTS ranking and performance on the target device.

**Exit gate:** all migration/integrity/encryption tests pass and the old data is preserved or a documented, tested recovery path exists.

#### P0.2 Real Cactus + Qwen3-0.6B on-device inference

**Observed:** `LocalInferenceEngine.kt` explicitly declares `isInferenceAdapterIntegrated = false`; model revision and quantisation remain unresolved. Model initialisation fails closed until the adapter is integrated. A detected native library is not proof of model loading or generation. The product brief selects Cactus Android/Kotlin + Qwen3-0.6B quantised, ARM64, one generator resident at a time, no cloud inference fallback.

**Required work:**
1. Select the exact maintained Cactus Engine source/release and Kotlin/JNI binding revision; record immutable commit/tag and licence.
2. Select the exact Cactus-compatible Qwen3-0.6B artifact. Verify its format, quantisation, model/runtime compatibility, licence, size and SHA-256 from the authoritative artifact publisher. Do not infer quantisation from an L1–L4 filename or assume a GGUF is Cactus-compatible.
3. Pin the native ARM64 library and model artifact in a compatibility manifest; verify ABI and checksum before install/load.
4. Implement actual native create/load/complete/stream/cancel/destroy lifecycle, safe JNI error mapping and handle ownership.
5. Make download resumability validate HTTP Range/Content-Range and server byte ranges; use atomic install, checksum verification and cleanup.
6. Implement deterministic unload on memory pressure, process lifecycle and mode transitions. Do not rely on virtual RAM.
7. Keep one generator resident; serialize OCR/indexing/generation; enforce bounded prompt/context/output and memory governors.
8. Prove no document content is sent to remote inference by network inspection in airplane mode and instrumented egress tests.
9. Benchmark load time, time-to-first-token, tokens/second, peak PSS/native heap, temperature, battery and cancellation on the actual Redmi 15C 4G 4 GB device.
10. If the chosen artifact cannot meet the measured memory/safety envelope, evaluate a separately benchmarked single-generator fallback adapter only after an explicit architecture decision. Do not ship two concurrent generators or silently switch to cloud inference.

**Exit gate:** real offline prompt completion, streaming, cancellation, unload and repeat-load pass on the physical target device with a pinned runtime/model pair and measured safe headroom.

#### P0.3 Legal source provenance and citation correctness

**Observed:** the current chunker assigns page numbers using `(chunkIdx / 3) + 1`, which is not derived from original document page boundaries. `VerifiedCitation.pageNumber` is non-nullable. The validator verifies chunk/document/hash-prefix/quote correspondence in the local store, but that alone does not prove that the original file was independently re-hashed, that the locator is accurate, or that a legal proposition is supported. The PDF text inspector reads only a 256 KiB sample and does not preserve actual page boundaries.

**Required work:**
1. Replace the estimated page formula with parser-produced source locators.
2. Extend the provenance model to represent nullable page, paragraph, heading, table, sheet/cell range, slide and web paragraph/section locations.
3. Store document version, extraction ID, parser version, source hash, OCR status/confidence and original URI/opaque ID.
4. Re-hash the encrypted original after authenticated decryption before marking file integrity verified.
5. Validate exact quote text and locator against the immutable document version; distinguish local-file integrity from quote matching and legal proposition support.
6. Never mark an unverified source, page, authority status, currentness or binding status as verified.
7. Build adversarial tests for missing, duplicate, malformed, OCR-derived, stale and contradictory sources; abstain or qualify where evidence is insufficient.
8. Have South African legal practitioners validate a golden corpus for legislation, amendments/commencement, judgments, neutral citations, paragraph pinpoints, appeal history and binding status.

**Exit gate:** every displayed pinpoint resolves to the correct original source location; unavailable locators are explicitly unavailable, never fabricated.

#### P0.4 Forensic audit matter isolation, provenance and repeatability

**Observed:** selected documents are fetched by ID and appended to the audit input without an explicit check that each document's `matterId` equals the requested matter. Outputs are then written under the requested matter ID. The audit labels non-OCR chunks `Hash Verified` without independently hashing the original in that audit path. Chronology extraction falls back to the current timestamp when a matched date fails parsing. New IDs are generated for every output, so repeated deterministic audits can duplicate findings. Extraction is heuristic and must not be described as proof of truth or credibility.

**Required work:**
1. Validate the matter exists and reject every selected document whose matter ID does not match, unless an explicit, separately authorised cross-matter operation is defined.
2. Verify original file hash and version before evidence integrity status can be elevated.
3. Return invalid dates as unresolved source strings; never substitute today's date.
4. Use stable idempotency keys based on audit run inputs, source document version, extraction rule/version, locator and normalized finding; upsert or supersede prior findings safely.
5. Wrap each persisted stage in explicit transaction/checkpoint semantics; support cancellation, process death and resumability.
6. Store source locators and exact supporting passages for every finding.
7. Replace simplistic financial/contradiction heuristics with transparent candidate detection, arithmetic recomputation and practitioner review; distinguish candidate inconsistency from a true contradiction.
8. Do not infer identity, credibility, legal conclusion, liability or authority from keyword matches.
9. Add two-matter leakage tests, invalid-ID tests, duplicate-run tests, malformed-date tests, hash-tamper tests and restart tests.

**Exit gate:** audit outputs are matter-isolated, idempotent, source-linked and correctly labelled as unreviewed candidates until practitioner approval.

#### P0.5 Document ingestion, parser completeness and memory safety

**Observed:** import first encrypts the original, then decrypts it to an app-private temporary plaintext file. The parser subsequently accumulates extracted text/chunks in memory and persists results after extraction. OCR is capped at 100 PDF pages. PDF text extraction is a raw stream inspection of only the first 256 KiB and is not a full page-aware parser. DOCX/XLSX/PPTX use custom OpenXML extraction; the code does not yet establish full preservation of every required structure. Legacy OLE2 DOC/XLS/PPT are unsupported. Page locators from the current generic chunker are synthetic.

**Required work:**
1. Replace PDF stream inspection with a maintained Android-compatible parser after licence, compatibility and memory review.
2. Extract text page-by-page with actual page locators; run OCR sequentially per page with progress/retry/checkpoints.
3. Parse DOCX with headings, paragraphs, tables, headers/footers, footnotes, comments and image/OCR handling where supported.
4. Parse XLSX with sheet names, cell ranges, displayed values and formulas separately, merged/hidden rows and workbook metadata.
5. Parse PPTX with slide numbers, text, tables, notes and image/OCR where supported.
6. Support TXT/Markdown/HTML/RTF/CSV robustly, including Unicode, hostile markup and malformed inputs.
7. Explicitly classify legacy DOC/XLS/PPT as unsupported unless a tested parser/conversion path is implemented. Never report partial extraction as full support.
8. Process bounded page/part/chunk batches, persist checkpoints and parser state, yield to UI/AI tasks, pause under memory pressure, and resume after process death.
9. Avoid full-document `ByteArray` and full text retention for large files; use streaming interfaces and size limits.
10. Preserve originals unchanged, immutable versions, parser/version metadata, source locators and extraction warnings.
11. Add corrupted, encrypted, password-protected, malformed, huge, interrupted, duplicate and permission-revoked tests.
12. Validate temporary plaintext cleanup across success, error, cancellation, crash/restart and low-storage conditions.

**Exit gate:** every declared supported format passes a real fixture matrix with source locators and bounded memory on the target handset.

#### P0.6 Complete document export

**Observed:** `ExportFormat` currently implements six formats: PDF, Markdown, TXT, HTML, RTF and CSV. The product brief requires nine: PDF, DOCX, PPTX, XLSX, CSV, Markdown, TXT, HTML and RTF.

**Required work:**
1. Implement DOCX, PPTX and XLSX exporters with maintained Android-compatible libraries and a documented dependency/licence decision.
2. Ensure PDF pagination, Unicode fonts, tables, headings, numbering, footnotes, headers/footers and images are correct; remove any fallback that silently truncates or drops content.
3. Preserve spreadsheet formulas and values correctly; use safe CSV quoting/escaping and formula-injection mitigation.
4. Re-open every generated file with an independent parser and compare structure/content.
5. Stream large exports, encrypt temporary sensitive artifacts where appropriate, hash output and record artifact metadata.
6. Add format-specific visual and structural tests.

**Exit gate:** all nine declared formats export, reopen and pass structure/content integrity tests.

#### P0.7 Authentication and key lifecycle

**Observed:** local BiometricPrompt and Keystore functionality is distinct from server passkeys. The Cloudflare WebAuthn verification endpoints explicitly return HTTP 501 until durable single-use challenge storage, credential persistence, origin/RP-ID validation and cryptographic signature verification exist. A device-only Keystore key is not portable to a replacement device. The cloud vault recovery document correctly blocks second-device restore pending a recovery protocol.

**Required work:**
1. Decide whether v1 is single-user/local-only or requires account-backed multi-device passkeys.
2. If passkeys are required, implement a standards-compliant WebAuthn relying party with durable challenge/credential/session storage, single-use expiry, replay prevention, RP-ID/origin checks, supported algorithms, attestation policy, signature/counter handling, revocation and rate limits.
3. Keep biometric unlock local and separate; test fallback, lockout, cancellation, Keystore invalidation and session expiry.
4. Implement portable vault-key recovery with reviewed KDF/AEAD, explicit enrollment, second-device restore, rotation, revocation and wrong-secret/tamper tests before enabling cloud restore.
5. Define key hierarchy and recovery for database keys, file DEKs, exports and backups; document loss/recovery limits.
6. Exclude confidential databases/files from unencrypted Android backup and verify the actual backup rules.
7. Conduct independent cryptographic review; do not invent custom primitives.

**Exit gate:** authentication, local unlock, encryption and recovery all pass security and second-device recovery tests for the chosen product scope.

#### P0.8 Global offline/privacy boundary

**Observed:** online research has fail-closed authorisation. The offline preference is passed into research calls, but scheduled update/network entry points are not yet demonstrated to obey a single global offline policy. No confidential content may be sent to external inference. The app must distinguish internet availability from online research consent.

**Required work:**
1. Centralise network policy and enforce it at every network-capable repository, Worker, WorkManager task, update check, provider connector and deep link.
2. Add explicit offline-only, online-research-disabled and provider-disconnected states.
3. Prevent scheduled update checks and background sync while global offline mode is enabled.
4. Add automated network interceptor/egress tests and airplane-mode device tests.
5. De-identify research queries; preview exact outgoing query; require consent for sensitive queries.
6. Redact document content, tokens and identifiers from logs, analytics, crash reports and provider traces.

**Exit gate:** packet/network inspection confirms offline mode blocks all disallowed network traffic and confidential documents never leave the device.

### P1 — Required operational integrations and product capabilities

#### P1.1 Online legal research gateway

- Gateway tests pass, but production research is default-deny and no Cloudflare deployment or live endpoint was verified.
- Deploy the Worker only after Cloudflare account configuration, secret setup, privacy approval and provider testing.
- Configure Brave and/or Exa credentials only for approved providers and budget.
- Implement direct primary-source adapters for gov.za, DOJCD, Judiciary, Constitutional Court and SAFLII where terms and technical access permit.
- Fetch full source content, preserve hashes and locators, distinguish search discovery from retrieved content and independent legal verification.
- Add caching, provider timeouts, size limits, rate limits, observability and kill switches.
- Test provider outage, malformed responses, prompt injection, query privacy and stale/current source labels.

#### P1.2 Cloud storage and synchronisation

**Observed:** local AKD1 vault and an S3-compatible adapter exist. S3 upload/download currently accept/read `ByteArray` payloads and do not demonstrate multipart resumability. The Google Drive/OneDrive/SharePoint/Dropbox OAuth adapter can form authorization URLs and verify some bearer tokens, but its list/upload/download/delete operations return failure. Provider capability contracts are not completed provider integrations.

**Required work:**
1. Choose the first provider(s) explicitly; implement and test each provider independently.
2. Implement OAuth Authorization Code + PKCE, state/nonce, exact redirect URI validation, token exchange/refresh/revocation and least-privilege scopes.
3. Implement actual list, metadata, download, upload, folder, delete, versions and shared-drive/site behaviour as required for each provider.
4. Use streaming file APIs, multipart/resumable uploads, range downloads, checksum verification and cancellation/retry.
5. Persist a WorkManager sync queue with process-death recovery and visible states.
6. Preserve both versions on conflict; never silently overwrite evidence or use unconditional last-write-wins.
7. Keep encrypted payloads and opaque object names; do not enable cross-device restore until portable key recovery passes.
8. Test real provider accounts, expired/revoked tokens, throttling, partial transfers, conflicts and provider outages.

#### P1.3 Complete legal workflow engine

- The current deterministic forensic engine is a starting point, not a substitute for the full forensic process in the product brief.
- Complete source inventory/completeness, chronology, party/authority maps, issues/elements, evidence-to-issue mapping, obligations/deadlines, financial schedules, admissions/denials, contradictions/gaps, alternative explanations, defences/risks, outstanding questions, report and lawyer sign-off.
- Add criminal and civil litigation workflow acceptance suites.
- Use deterministic arithmetic and source references; require review for legal analysis.
- Implement approval states and explicit approval for sending, filing, sharing, signing, deleting evidence and retention changes.
- Add real structured exports and persistent audit trails.

#### P1.4 Complete UI/UX and accessibility

- Reconcile every screen, dialog, sheet, control and state against `FRONTEND_UI_UX_PRODUCT_BRIEF.md`.
- Verify the five-destination mobile navigation, navy/gold identity, automatic native splash, onboarding, home, chat, matters, library, import, cloud connections, research, forensic workspace, chronology, evidence, party/authority/obligation, finance, drafting, workflows, reports, settings, help and diagnostics.
- Test every visible button/control for a real action, persistence, loading/success/error state and cancellation.
- Add Compose UI tests, navigation tests, screenshot/visual regression, TalkBack, large font, keyboard, landscape/adaptive layouts, light/dark themes and touch-target tests.
- Remove misleading AI, encryption, legal verification, provider-connected and sync-success indicators unless backed by real state.

### P2 — Performance, quality and release governance

1. Add Android Macrobenchmark/Baseline Profile only after measuring baseline and verifying compatibility.
2. Define numeric performance thresholds from real device measurements before claiming pass.
3. Test cold/warm launch, first frame/splash dismissal, search latency, imports, export, inference load/first token/throughput, PSS/RSS/native heap, thermal/battery, process death and memory pressure.
4. Run dependency/license review, dependency vulnerability checks, CodeQL, secret scanning, workflow action pinning and reproducible clean builds.
5. Add release SBOM/dependency summary, APK SHA-256, signing certificate verification, provenance, test reports, release notes and known limitations.
6. Require exact release-commit check runs to pass before signing/publishing.
7. Configure branch protection/rulesets for `main`, required status checks, review and restricted direct pushes. Confirm with repository administrator because the connected GitHub integration may not have administration access.
8. Merge only after review and all P0/P1 release gates are satisfied.

## 4. Sequential implementation programme and exit gates

The order below is dependency-aware. Do not parallelise changes that invalidate a running instrumentation build or obscure the tested commit.

| Phase | Work package | Mandatory exit evidence |
|---|---|---|
| 0 | Freeze controlling requirements; maintain this audit and traceability register; identify decisions and secrets without exposing values | Every requirement mapped to implementation, owner action or explicit approved deferral |
| 1 | Correct CI wrapper and obtain clean current-head CI, instrumentation and CodeQL | Green required workflows on the same exact commit; uploaded reports inspected |
| 2 | Room 3/SQLCipher/FTS5 production migration | Schema migration, encryption, rollback, FTS query and data-preservation instrumentation all pass |
| 3 | Key hierarchy, encrypted file lifecycle, recovery and backup | Tamper, wrong-key, process-death, recovery and second-device tests; independent review |
| 4 | Streaming document pipeline and format-specific extraction | Format matrix, source locators, checkpoints, cancellation and memory tests |
| 5 | FTS5 legal RAG, provenance and citation validator | Golden-source pinpoints, no fabricated locators, matter isolation and abstention tests |
| 6 | Cactus/Qwen native runtime and model lifecycle | Pinned native/model artifacts, offline generation, streaming, unload and physical-device benchmarks |
| 7 | Forensic, criminal/civil and drafting workflows | Persistent, idempotent, matter-isolated, source-linked outputs and practitioner review |
| 8 | Authentication and global offline/network enforcement | WebAuthn (if selected), biometric, key recovery, egress and replay tests |
| 9 | Research Worker and primary-source adapters | Deployed, authenticated, privacy-minimised, source-verified live tests |
| 10 | S3/Drive/Graph/Dropbox adapters and sync | Provider-by-provider real-account, resumability, recovery and conflict tests |
| 11 | Full Compose UI, accessibility and responsive acceptance | Screen inventory and every interaction pass on reference device |
| 12 | Security, performance, POPIA and practitioner acceptance | Threat model closure, legal golden corpus, performance and privacy reports |
| 13 | Signed release candidate and sideload verification | Exact release commit, permanent signing identity, APK signature/certificate/hash, clean install/upgrade and release notes |
| 14 | Publish GitHub Release and verify installation/update route | Release page contains APK and verified hashes; sideload and update tested with same signing identity |

### Change-control rules

- Work on the canonical integration branch and keep PR #4 draft until release gates pass.
- Do not modify `main`, change the application ID, rotate signing keys, replace encryption formats, change provider scope or silently reduce requirements.
- Before each code change, inspect the current file and relevant tests; make one logically bounded change; run targeted tests; then full CI on the exact head.
- Do not modify the branch while the native instrumentation workflow is running unless a test blocker requires it; wait for and record the exact run result.
- Do not call a test passing unless its run, commit, job, test result and relevant artifact/report are identified.
- Update the traceability register after each accepted phase with exact evidence.
- Keep unsupported/unconfigured providers disabled and clearly labelled; do not use mock data or simulated success.
- Do not publish a debug APK as a production release.

## 5. Manual owner configuration and decisions

The following actions cannot safely be invented or completed without the owner's accounts, decisions, device or approval.

### 5.1 GitHub governance and release signing

1. Confirm whether an existing production signing keystore/certificate exists. Preserve it if it does; do not generate a replacement.
2. If no existing signing identity exists and the owner approves creating one, configure repository Actions secret `ACTIONS_ADMIN_TOKEN` with repository Actions secrets and variables write permission.
3. Configure repository Actions secret `SIGNING_BACKUP_PASSPHRASE` with a strong random passphrase of at least 32 characters. Store it separately from the encrypted backup.
4. Only then dispatch `.github/workflows/provision-signing-secrets.yml` and enter `GENERATE` after confirming the existing-key guard should pass. This workflow creates a permanent key and registers `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` and `ASKDUBE_RELEASE_CERT_SHA256`.
5. Immediately download the encrypted signing backup artifact (90-day artifact retention) and store it offline in a secure location; keep the backup passphrase in a separate secure location. Verify recovery and fingerprint.
6. After the update gateway is deployed, set repository Actions variable `ASKDUBE_UPDATE_MANIFEST_URL` to the verified HTTPS endpoint ending `/v1/updates/latest`.
7. A repository administrator must configure main-branch rulesets/protection and required checks/reviews. Do not treat PR checks as branch protection.

### 5.2 Cloudflare Worker and research providers

Before dispatching `.github/workflows/deploy-research-gateway.yml`, the owner must configure Actions secrets `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID`. Add `ASKDUBE_RELEASES_TOKEN` only if the release repository is private and the Worker needs a least-privilege GitHub Contents-read token.

Configure Worker secrets using Wrangler only after provider/legal/privacy approval:
- `BRAVE_API_KEY` for Brave Search if selected.
- `EXA_API_KEY` only if Exa is approved.
- `PASSKEY_RP_ID` and `PASSKEY_ORIGIN` only after the WebAuthn relying party is fully implemented and deployed; setting these values alone does not enable verification.

Research budgets, provider terms, data processing, allowed source domains and query privacy policy require owner/practitioner approval. No provider key belongs in the APK or Git repository.

### 5.3 OAuth and storage

For each selected provider, register a native/public OAuth application and configure package/signing-certificate identity, redirect URI, PKCE and least-privilege scopes:
- Google Cloud project + Drive API and OAuth consent/client.
- Microsoft Entra application + Microsoft Graph delegated permissions and redirect configuration.
- Dropbox app + required scopes and PKCE redirect configuration.

Choose the first production S3-compatible provider and supply its HTTPS endpoint, region, bucket and scoped credentials through the app's protected configuration. Do not enable cloud restore until portable vault-key recovery and provider operations pass. No cloud provider is production-connected merely because its UI entry or adapter class exists.

### 5.4 Product, legal and device decisions

The controlling brief lists unresolved decisions that require owner approval:
- Confirm the final Android application ID and permanent signing identity.
- Confirm minimum Android version after verifying the handset OS and dependencies.
- Confirm distribution route (private sideload APK, managed distribution or Play Store).
- Decide whether v1 is local single-user or account-backed/multi-practitioner.
- Approve the final Cactus-compatible model artifact, quantisation and checksum only after compatibility and physical-device benchmarking.
- Approve logo/brand lockup.
- Select S3 provider(s), search provider(s), budget and data-processing terms.
- Approve legal-source access/refresh strategy and POPIA, retention, backup, recovery and cross-border data policy.
- Supply the actual Redmi 15C 4G for physical installation, performance, thermal, battery, accessibility, offline, upgrade and recovery acceptance.
- Arrange review by a qualified South African legal practitioner of the legal golden corpus, templates, citation behaviour and high-risk workflows.

## 6. Current release decision

**NO-GO for production release.** No production APK exists in GitHub Releases. The latest corrected workflow runs must finish; production Room migration, genuine offline inference, legal source locators, forensic isolation/idempotency, complete ingestion/export, authentication/recovery, offline enforcement, deployed research, real provider operations, target-device acceptance and permanent signing remain open.

A release may proceed only when all mandatory gates above are closed on the same release commit and the physical device and practitioner acceptance evidence is recorded. Any approved deferral must be explicit, documented and reflected in user-facing release notes; it must not be described as full completion.
