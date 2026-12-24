# AskDubeAndroid2.0 — Forensic Audit Update and Execution Baseline

**Audit date:** 2026-12-23 (Africa/Johannesburg)  
**Repository:** `VuDube/AskDubeAndroid2.0`  
**Canonical development branch:** `codex/askdube-integration-2026-12-16`  
**Audited integration head:** `4529a38f2335cfaac8aab86c1ee88533ba8e10c6`  
**Default branch:** `main` at `ef63ee5d293373b8f8d3511c29ddd9bdf427a33f`  
**Aggregate implementation PR:** #4  
**Decision:** NOT ACCEPTED FOR PRODUCTION — NO-GO

## 1. Purpose and evidence standard

This report updates the 2026-12-21 remaining-work strategy and acceptance report using a fresh inspection of repository metadata, branches, pull requests, workflow runs, recursive source tree, Kotlin implementations, database entities/DAOs, Android manifest and extraction rules, Gradle dependency configuration, release workflows, and controlling product/engineering documents.

It is an evidence-based source and CI audit. It is not a physical-device test, production deployment, legal opinion, or proof of zero defects. A file, class, interface, UI screen, workflow, test fixture, successful compilation or passing isolated test is not by itself proof that a production feature works.

Controlling documents remain:
- `AGENTS.md`
- `AskDube_PRODUCT_BRIEF.md`
- `FRONTEND_UI_UX_PRODUCT_BRIEF.md`

Do not silently weaken, replace or omit their requirements.

## 2. Current repository state

Direct GitHub metadata returned:

| Item | Current evidence |
|---|---|
| Repository visibility | Public |
| Default branch | `main` |
| Main SHA | `ef63ee5d293373b8f8d3511c29ddd9bdf427a33f` |
| Canonical integration branch | `codex/askdube-integration-2026-12-16` |
| Integration SHA | `4529a38f2335cfaac8aab86c1ee88533ba8e10c6` |
| Main-to-integration comparison | Integration is 242 commits ahead, 0 behind |
| PR #4 | Open, draft, unmerged; 242 commits, 87 changed files |
| PR #1 | Open, draft, unmerged; 28 commits, 18 changed files |
| PR #2 | Open, draft, unmerged; 26 commits, 12 changed files |
| PR #3 | Open, draft, unmerged; 104 commits, 44 changed files |
| PR #5 | Closed, not merged |
| Branch protection | Listed branches report unprotected |
| Repository rulesets | No rulesets returned |
| Published Releases | None |

The repository is public, although earlier project context described it as private. This discrepancy requires an explicit owner decision. Do not change repository visibility without approval. If private visibility is intended, the owner must change it in GitHub repository settings and verify that access is restricted.

PR #4 is the most complete aggregate implementation line. PRs #1–#3 remain open draft work and must not be blindly merged. Current comparisons show PR #3 is 138 commits behind the canonical integration branch; PR #2 and PR #1 are divergent, with 26 and 28 commits respectively not in the integration branch. Review any unique changes by file and commit before deciding whether to cherry-pick them. PR #5 was closed without merging.

## 3. Updated automated verification

The latest workflow runs against integration head `4529a38f2335cfaac8aab86c1ee88533ba8e10c6` completed successfully:

| Workflow | Run | Conclusion |
|---|---:|---|
| AskDube CI | 50853051874 | success |
| Android Native Instrumentation Tests | 50853051917 | success |
| CodeQL Security Analysis | 50853052169 | success |

The actual job results were also inspected:
- Cloudflare Research Gateway Tests: success.
- Android Unit/Robolectric Tests, Lint and Debug APK: success.
- Secret and private-key pattern scan: success.
- SQLCipher Room migration on Android emulator: success.
- CodeQL Java/Kotlin: success.
- CodeQL JavaScript/TypeScript: success.

This closes the pending workflow verification described in the earlier 2026-12-21 report. It verifies the tested PR merge ref and the jobs listed above. It does not establish that production Room migration, every product feature, real local AI inference, production gateway deployment, legal correctness, or physical-device acceptance is complete.

The six emulator instrumentation scenarios are limited test evidence. The Room 3/SQLCipher/FTS5 compatibility test is an isolated test database, not the production Room 2-to-Room 3 migration. The debug APK is not a signed production APK.

## 4. P0 release blockers verified in source

### P0.1 Complete matter deletion and orphan prevention

In `app/src/main/java/com/askdube/AskDubeViewModel.kt`, `deleteMatterCompletely()` still enumerates document IDs using `getChunksForMatter(matterId, 1000)`. This is not an authoritative document inventory. Documents with zero chunks and documents outside the query limit can be missed. The method then deletes document rows, creating a risk of orphaned encrypted originals.

The method also does not comprehensively remove matter-linked document versions, conversations/messages, drafts, research records, workflow runs/steps, export records, sync records and every relevant derivative. File and database mutations are not one durable, recoverable protocol.

**Required implementation**
1. Enumerate every document directly from authoritative `documents` rows for the matter.
2. Enumerate versions, originals, staging, OCR/cache derivatives, exports, indexes/chunks, conversations/messages, drafts, research, workflows, sync jobs/conflicts and references.
3. Establish an approved retention/legal-hold policy before deleting audit evidence.
4. Validate opaque object keys and canonical paths; never trust arbitrary database paths as filesystem authority.
5. Implement a durable deletion journal and two-phase protocol: mark/quarantine, remove files and derivatives, transactionally remove relational records, reconcile, then mark complete.
6. Recover after process death, cancellation, permission loss, low storage and partial filesystem failures.
7. Report partial deletion honestly; never claim success until reconciliation proves completion.
8. Test zero-chunk documents, more than 1,000 chunks, multiple versions, missing files, invalid paths, locked files, process death at every checkpoint, and retry/idempotency.

### P0.2 Android backup and device-transfer rules

The manifest has `android:allowBackup="false"` and references `data_extraction_rules.xml`. That file excludes databases, `matters/` and `vault/` from device transfer, but does not explicitly exclude shared preferences in the device-transfer section.

The source also creates the local encrypted vault at `File(context.filesDir, "encrypted_vault")`; the configured exclusions do not explicitly name `encrypted_vault/`.

Android documentation warns that on some manufacturers `allowBackup=false` can disable cloud backup without disabling device-to-device transfer. Separate transfer rules are required. This is material because the application uses a device-bound Keystore key and does not yet have accepted portable recovery.

**Required implementation**
- Inventory every actual path under app-private files, databases, DataStore, shared preferences, cache, staging and external app-specific storage.
- Explicitly exclude all confidential databases, encrypted originals, `encrypted_vault/`, preferences and key/recovery metadata from cloud backup and D2D transfer unless a separately approved and tested recovery design authorises transfer.
- Update legacy backup rules for older Android versions.
- Test on Android 12+ and the actual Redmi 15C/OEM backup-transfer behaviour.
- Prove that no transferred ciphertext is presented as recoverable without its legitimate recovery key and that no device-bound key is copied as an unusable or unsafe artefact.

### P0.3 Global offline-egress enforcement

`UserPreferencesRepository` has an `offlineOnlyMode` preference. Chat and research paths check it, but independent network clients also exist for model downloads, update checks/downloads, passkeys and S3-compatible storage. A UI preference and selected call-site checks are not a global egress barrier.

**Required implementation**
- Introduce a central fail-closed `NetworkAccessPolicy`/egress gateway.
- Require every HTTP client, provider adapter, model downloader, update worker, passkey client and background worker to obtain operation-specific authorisation before network access.
- Make offline mode block all nonessential network traffic, including already scheduled WorkManager tasks.
- Separate explicitly authorised research, cloud storage, authentication and update operations.
- Add adversarial tests that toggle offline mode during active and queued work, restart the process, revoke network permissions/connectivity, and attempt direct client invocation.
- Ensure confidential legal material is never sent to remote generative AI.

### P0.4 Production Room/FTS5 migration

Production `AskDubeDatabase.kt` remains Room 2.7.1, schema version 2; `AskDubeEntities.kt` uses `@Fts4`. The isolated Room 3 test uses `androidx.room3`, `@Fts5` and SQLCipher's `SQLCipherDriver`. It proves a narrow compatibility path and reopen behaviour, not production migration.

**Required implementation**
- Pin a compatible Room 3, SQLCipher driver and SQLite dependency set.
- Migrate the production database and every entity/DAO/schema under Room 3.
- Implement a versioned Room 2 encrypted database migration and FTS4-to-FTS5 index reconstruction.
- Preserve existing Keystore key continuity and AKD1 encrypted originals.
- Test schema hashes, row counts, source hashes, FTS counts, encrypted reopen, wrong key, corruption, low storage, process death, rollback and recovery.
- Retain the old database until the migrated database is independently verified and committed.
- Never use destructive migration or destructive fallback for legal matter data.

### P0.5 Actual Cactus/Qwen3 on-device inference

`LocalInferenceEngine.kt` explicitly sets `CactusNativeBridge.isInferenceAdapterIntegrated = false`. The model revision is unresolved, quantisation is unverified, artifact validation is false and no expected SHA-256 is pinned. The source correctly prevents neural inference from being reported as active.

Cactus's Kotlin documentation describes a native Android/JNI build path. However, upstream Cactus issue #795 reports a model-weight-format incompatibility for the published Android AAR 1.4.3-beta and published quantised model weights. That issue was retrieved as open. This is a compatibility risk for that specific pairing, not proof that all current Cactus source builds are unusable.

**Required implementation**
- Pin exact Cactus source/release commit, native ARM64 build, JNI/Kotlin bridge and licence.
- Pin exact Qwen3-0.6B artifact repository, immutable revision, format, quantisation, licence, file size and SHA-256.
- Prove runtime/model compatibility on ARM64 before enabling downloads.
- Implement actual native initialization, token streaming, cancellation, memory-pressure handling, unload/destroy, bounded context and safe error recovery.
- Verify that no remote AI fallback exists.
- Test genuine generation in airplane mode with no model/network dependency after provisioning.
- Measure memory, first-token latency, sustained throughput, thermal state and process survival on the Redmi 15C.

### P0.6 Forensic matter isolation, provenance and determinism

`ForensicAuditEngine.kt` loads selected document IDs without an explicit validation that each document belongs to the requested matter, then writes outputs under the supplied matter ID. It creates a new workflow ID for each run and generates new result IDs, so repeated runs can duplicate findings. Invalid date parsing can substitute the current timestamp. Authority extraction is pattern recognition, not independent verification of legal authorities.

**Required implementation**
- Enforce matter/document ownership before reading any selected source.
- Verify original source SHA-256 and document version.
- Preserve actual source page, paragraph, section and stable source locator.
- Never replace an invalid date with the current date.
- Make reruns deterministic/idempotent and checkpointed.
- Label machine-extracted items as candidates pending review.
- Separate fact, inference, contradiction candidate, legal authority and practitioner conclusion.
- Add adversarial tests for cross-matter IDs, forged hashes, invalid dates, repeated execution, partial extraction, OCR errors and source mutation.

### P0.7 Authentication and gateway production readiness

Passkey client flows use Android Credential Manager, but the gateway's registration/login verification handler returns HTTP 501. A local credential reference is not proof of server-side WebAuthn verification.

The gateway contains in-memory IP rate-limit buckets and pattern-based sensitive-payload checks. In-memory per-isolate limits are not a distributed durable quota. Pattern checks for selected identifiers, email, mobile and private-key strings do not prove that names, addresses, case references or confidential factual narratives have been de-identified.

**Required implementation**
- Deploy a genuine WebAuthn relying party with persistent challenges, single-use challenge expiry, origin/RP ID checks, signature and authenticator-data verification, credential persistence, counters, revocation and account recovery.
- Keep passkey UI unavailable until server verification is genuinely operational.
- Add authenticated client identity, durable/distributed rate limits, abuse controls and audit telemetry without logging confidential queries.
- Replace simple pattern-only redaction with explicit data-minimisation policy and user review; default-deny uncertain remote queries.
- Deploy and test the Worker before configuring production research.

## 5. P1 completion requirements

1. **Documents and OCR:** complete robust PDF, DOCX, XLSX and PPTX extraction, preserving page/slide/sheet/paragraph/table provenance; detect partial extraction; bound memory; support cancellation and resumability; validate OCR languages and scans on the target phone.
2. **Exports:** add DOCX, PPTX and XLSX to the six existing formats (PDF, Markdown, TXT, HTML, RTF and CSV). Test Unicode, pagination, tables, formulas, CSV formula injection, large exports and round-trip integrity.
3. **Storage:** complete Google Drive, OneDrive/SharePoint and Dropbox OAuth PKCE and real list/upload/download/delete/version operations; validate S3 SigV4 against provider test vectors; replace whole-file ByteArray transfer with streaming, multipart/resumable operations, checksums and conflict resolution.
4. **Recovery:** implement portable vault recovery, key rotation/revocation, second-device restore, recovery-key custody, lost-device handling and tested backup/restore.
5. **Dependency injection:** Hilt is explicitly required by the product brief; current manual wiring does not meet it. Implement Hilt modules/scopes and test process recreation and singleton native/database lifecycles.
6. **Legal RAG:** exact source locators, versioned citations, official source verification, currency checking, retrieval benchmarks, prompt-injection tests and lawyer-reviewed South African legal golden corpus.
7. **UI/accessibility:** complete five-destination mobile navigation, every screen/control, real persistence and error states, TalkBack semantics, font scaling, contrast, adaptive windows, keyboard and process recreation.
8. **Legal/professional governance:** practitioner review of templates, corpus, forensic outputs, legal workflow boundaries, POPIA safeguards, confidentiality, retention, legal holds and cross-border provider terms.

## 6. P2 performance and engineering quality

The target remains Xiaomi Redmi 15C 4G, 4 GB physical RAM, MediaTek Helio G81-Ultra, ARM64-v8a. Virtual RAM must not be used as an inference capacity assumption.

Implement a repeatable target-device programme covering:
- Cold/warm/hot launch and first usable frame.
- Matter navigation, scrolling, search and chat latency.
- Import of representative small/large PDF and Office files.
- OCR throughput and memory.
- FTS5 index creation and query latency.
- Model load, time-to-first-token, sustained tokens/sec and unload.
- Peak PSS, Java/native heap, low-memory events, ANR and OOM.
- Battery/thermal throttling.
- WorkManager/process-death recovery.
- Offline operation after provisioning.
- Accessibility and layout at supported font/display sizes.

Use Android Macrobenchmark and Baseline Profiles to measure and optimise real user journeys, not to substitute for physical-device testing. Set numerical acceptance thresholds only after baseline measurements on the actual target device and approved representative corpus. The product brief's three-second launch objective is a target to measure, not an unconditional guarantee.

## 7. Sequential implementation and release strategy

| Phase | Objective | Mandatory exit evidence |
|---|---|---|
| 0 | Freeze controlling requirements, audit branch history, resolve repository visibility and owner decisions | Approved traceability matrix; canonical branch; no unresolved specification conflicts |
| 1 | Repair deletion, backup/D2D and global offline-egress boundaries | Adversarial deletion, backup and network-denial tests pass |
| 2 | Complete Room 3/SQLCipher/FTS5 production migration | Data-preserving migration/reopen/recovery instrumentation passes |
| 3 | Integrate Cactus and pinned Qwen3 artifact | Genuine ARM64 offline generation and checksum/model compatibility tests pass |
| 4 | Complete RAG, source provenance and legal-source validation | Citation/source/page accuracy and legal golden-corpus acceptance |
| 5 | Correct forensic isolation, idempotency, source hashes and chronology | Cross-matter, invalid-date, rerun and recovery tests pass |
| 6 | Complete PDF/Office ingestion, OCR and nine exports | Format corpus, memory, cancellation and output-integrity tests pass |
| 7 | Complete S3/Drive/Graph/Dropbox, streaming sync and portable recovery | Live provider contract, conflict, checksum, restore and key-rotation tests pass |
| 8 | Complete WebAuthn and authenticated research gateway | Production relying-party, auth, quota, privacy and source tests pass |
| 9 | Implement Hilt and complete UI/workflows/accessibility | Screen/control acceptance and architecture tests pass |
| 10 | Complete security and privacy review | CodeQL alerts reviewed, dependency/license/history scans and threat-model gates closed |
| 11 | Physical Redmi 15C performance and offline acceptance | Reproducible target-device evidence and no unresolved P0/P1 defects |
| 12 | Freeze release candidate and verify signing continuity | Exact main SHA, persistent signer, version, reproducible signed build and all checks |
| 13 | Publish signed APK to GitHub Releases | APK signature, signer fingerprint, SHA-256, release metadata and asset verification |
| 14 | Sideload, upgrade and update-route acceptance | Clean install, upgrade, update signature continuity, rollback/error and offline tests pass |

Do not merge PR #4 or publish an APK while any P0/P1 requirement is open. Do not merge PRs #1–#3 wholesale; reconcile their unique commits against PR #4 first.

## 8. Release workflow and manual owner configuration

The current release workflow is intentionally stricter than the PR CI:
- It requires the release commit to equal the current `main` head.
- It requires successful **push-event** runs of AskDube CI, Android Native Instrumentation Tests and CodeQL on that exact SHA.
- PR-event checks alone do not satisfy this release condition.
- It requires a stable semantic version, an HTTPS `/v1/updates/latest` manifest endpoint, a persistent keystore, and a matching pinned signer SHA-256.
- It verifies the APK signature and generates SHA-256 checksum material before publishing.

Therefore, after all engineering gates close, merge the reviewed release candidate to main under required protection, allow the three workflows to pass on the resulting exact main commit, then tag/dispatch the release according to `.github/workflows/release.yml`.

### Owner-only actions

1. **Repository visibility:** resolve the discrepancy between prior private-repository context and GitHub's current public metadata. Change visibility only through an explicit owner decision.
2. **Branch protection:** a repository administrator must configure main protection/rulesets, required CI/instrumentation/CodeQL checks, review requirements and restricted direct pushes. The current branches report unprotected.
3. **Signing identity:** locate and verify any existing production keystore and certificate first. Never generate a replacement key until continuity is established and the owner explicitly approves it.
4. **Signing provisioning:** only if no existing identity exists and the owner approves, configure `ACTIONS_ADMIN_TOKEN` with repository Actions secrets/variables write permission and `SIGNING_BACKUP_PASSPHRASE` with a strong random passphrase of at least 32 characters. Run the provisioning workflow only after the existing-key guard is checked. Download the encrypted backup immediately; retain it offline and keep the passphrase separately.
5. **Release secrets:** ensure `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` and Actions variable `ASKDUBE_RELEASE_CERT_SHA256` are present and match the preserved signer.
6. **Update gateway:** deploy and verify the production HTTPS update manifest, then configure `ASKDUBE_UPDATE_MANIFEST_URL` to the exact endpoint.
7. **Cloudflare:** configure `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID` only when the gateway is ready. Configure provider keys only for approved providers. Do not enable research just by setting a flag.
8. **Passkeys:** configure `PASSKEY_RP_ID` and `PASSKEY_ORIGIN` only after the real relying party is implemented and deployed.
9. **Cloud storage:** register Google OAuth, Microsoft Entra/Graph and Dropbox applications with correct redirect URIs, PKCE and least-privilege scopes; select an S3-compatible provider and supply scoped HTTPS endpoint, region, bucket and credentials.
10. **Legal and privacy:** owner/practitioner approval is required for retention, legal holds, POPIA safeguards, confidentiality, cross-border transfers, approved legal sources and provider terms.
11. **Physical acceptance:** the actual Redmi 15C 4G must be available for the final test programme.

Never paste secrets, private keys, passwords, client documents or recovery material into chat or commit them to the repository.

## 9. Release acceptance and stop conditions

A release candidate is eligible only when all of the following are true:
- Every controlling requirement maps to a real implementation and a passing acceptance test.
- No unresolved P0/P1 defect remains.
- No confidential data can leave the device in strict offline mode.
- Matter deletion and recovery are complete and tested.
- Production Room/SQLCipher/FTS5 migration is data-preserving and accepted.
- Actual Cactus/Qwen local inference works on the target ARM64 device.
- Legal source provenance and forensic matter isolation pass the approved corpus.
- All nine export formats and required live storage operations work.
- Passkeys and online research are either genuinely complete or remain explicitly unavailable with owner-approved product scope; no mock success states.
- Hilt, UI, accessibility and process-recreation acceptance pass.
- Physical performance thresholds are measured and met.
- The exact main release SHA has successful push-event CI, instrumentation and CodeQL.
- Permanent signing identity continuity is verified.
- APK package ID, version, signer certificate, signature and SHA-256 are independently checked.
- GitHub Release contains the APK, checksums and accurate release notes.
- Clean sideload, upgrade and update-route tests pass.

No engineering process can guarantee zero defects, legal correctness or a legal outcome. The release decision must be evidence-based and must not overstate the verified scope.

## 10. Execution record for this audit update

Completed in this audit:
- Re-read repository metadata and recursive source tree.
- Verified current branch heads, PR states, branch divergence, visibility, protection/rulesets and release inventory.
- Confirmed the three latest CI/instrumentation/CodeQL runs and their individual job conclusions.
- Inspected the production database and FTS entity, Room 3 isolated compatibility test, matter deletion implementation, DAOs/entities, inference engine, forensic engine, storage contracts/providers, passkey code, Android backup rules, manifest, build configuration and release/signing workflows.
- Identified the missing explicit device-transfer exclusions for shared preferences and `encrypted_vault/`.
- Reconciled the updated findings into this execution baseline.

Not performed or claimed:
- No production Kotlin implementation changes.
- No workflow dispatch or production deployment.
- No repository visibility change or branch-protection change.
- No secret, signing-key or credential changes.
- No PR merge.
- No APK signing, publication or physical-device installation.

**Final status:** automated integration verification is green on the tested PR merge ref; the product remains incomplete and production release remains NO-GO.


## 11. Execution evidence update — 24 December 2026

### 11.1 Verified commit and workflow evidence

The integration branch has advanced through the following additional commits:

- `911e600aebe55d721c77fa997c970e1e1c5f65b3`: persisted offline-only policy for research and scheduled update checks.
- `4ecf5a12fafd4e05d74916bbf1a1506746e12bc3` and `ed83f658a65fe2b456a07ae53e0cc4a6a6cae615`: offline-policy checks for interactive update and passkey paths, with nullable-safe fail-closed handling.
- `94b2814bd1b870c5a2ec6662d92007b25f9251c9`: policy checks for S3 connection verification and model downloads, plus update connection rechecks.
- `f9a02ba9a8ad0371d081dc0938ccde940cb6adb8`: network-policy checks added inside S3 and OAuth provider operations.
- `a14d7a964d853f4ce09413704b9380367e734672`: policy passed to the local model downloader and enforced at download boundaries.
- `a2ec09946e41585b6463e762e8d0df11ae374f45`: direct SAFLII research requests now recheck the policy before opening the connection.
- `eb03d7429270ebc4d2a1ae4ff6199023e4057346`: fail-closed regression tests for cloud provider operations when network policy is absent.
- `4870be0c76905a20acecdfd617f1534c290d5225`: explicit Android API 28+ passkey checks and handling for Credential Manager's no-credential outcome.
- `8c88fe2cfea6625dbfb2b579983702cc0fab4afc` and `ed599e9f605035d26942fbb15839502696185239`: forensic audit preflight rejects missing/cross-matter documents and mismatched chunk ownership before creating workflow state; invalid calendar dates no longer fall back to the current timestamp; extracted evidence is no longer labelled hash-verified without independent original-source revalidation.

On commit `eb03d7429270ebc4d2a1ae4ff6199023e4057346`, the following completed runs passed:

- [AskDube CI #51482675941](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/51482675941): full-history Gitleaks scan, actionlint, Cloudflare gateway tests, JVM/Robolectric tests, Android Lint and debug APK assembly.
- [Android instrumentation #51482675944](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/51482675944): six emulator tests passed, including the isolated Room 3/SQLCipher/FTS5 probe and five vault/database security scenarios.
- [CodeQL #51482675966](https://github.com/VuDube/AskDubeAndroid2.0/actions/runs/51482675966): Java/Kotlin and JavaScript/TypeScript analyses passed.

The CI artifact for that commit contained 24 JVM/Robolectric tests (9 core, 2 UI smoke, 5 database migration/isolation, 3 parser/export and 5 forensic/crypto), all with zero failures/errors/skips. Android Lint completed successfully but reported 67 warnings, including outdated dependencies, target SDK recommendation, Credential Manager handling, API-level passkey use, unused resources, launcher icon issues and KTX opportunities. A successful lint task is not equivalent to zero lint warnings.

The debug APK artifact was 74,554,828 bytes with SHA-256:

`0f20e2e14a6ff49df2285d0696685c3792240cd1e35344c816d1a67f0afeda8d`

This is a CI-generated **debug APK**, not a release-signed production APK. The artifact's build logs show debug signing validation only.

The six emulator instrumentation tests passed on an Android 15 emulator. This is not physical Redmi 15C acceptance. The isolated Room 3 FTS5 probe does not migrate the production Room 2 database.

### 11.2 Latest code changes awaiting verification

The branch subsequently advanced to `ed599e9f605035d26942fbb15839502696185239`. The latest passkey and forensic changes have not yet been accepted by completed CI, instrumentation and CodeQL runs at this exact commit. The earlier passing results above must not be represented as verification of later commits.

### 11.3 Remaining release blockers reconfirmed

At the latest inspected source revision:

- Production database remains Room 2.7.1/schema version 2 with FTS4. Room 3.0.3/FTS5 is an isolated instrumentation proof only.
- `CactusNativeBridge.isInferenceAdapterIntegrated` remains false; model revision and quantisation remain unresolved; no production Qwen3-0.6B generation is enabled.
- OAuth Drive/OneDrive/SharePoint/Dropbox adapter list, upload, download and delete operations still return authentication-required failures. PKCE URL construction is not a complete authorization-code/token lifecycle.
- The SAF adapter is a functional user-selected folder connector but does not provide account-level OAuth or resumable uploads.
- Local biometric lock exists, but this is not proof that all provider credential access and remote-storage operations are gated by biometric reauthentication.
- WebAuthn relying-party verification remains unavailable; the gateway must remain fail-closed.
- Production source page/paragraph provenance, full parser coverage, DOCX/PPTX/XLSX exports, complete forensic idempotency and portable key recovery remain outstanding.
- Hilt remains absent from the app's Gradle plugin/dependency and application wiring.
- Existing release signing configuration is guarded by environment variables and refuses an unsigned release build. No production release has been published; the actual certificate identity and current Actions secret values have not been inspected.
- The repository still has no published GitHub Release. PR #4 remains draft and unmerged; `main` remains unchanged.

**Decision remains NOT ACCEPTED FOR PRODUCTION.** Do not merge, tag or publish until all P0/P1 gates are closed and the exact release commit passes push-event CI, instrumentation, CodeQL, signing-certificate continuity checks, APK verification and sideload/upgrade acceptance.
