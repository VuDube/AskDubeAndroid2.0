# AskDube remediation execution record — 29 December 2026

## Purpose and control

This record tracks remediation work initiated from the 29 December 2026 forensic audit. The work is isolated on `codex/askdube-remediation-2026-12-29`, branched from integration PR #4 head `175b64169989b1261c70cae6926a14440d4d1fb0`. It does not modify `main`, merge PR #4, change repository visibility, alter signing secrets, deploy Cloudflare, or publish a release.

The controlling product specifications remain `AGENTS.md`, `AskDube_PRODUCT_BRIEF.md`, and `FRONTEND_UI_UX_PRODUCT_BRIEF.md`.

## Fresh baseline verification

Repository: `VuDube/AskDubeAndroid2.0` (public; connected GitHub permission reports admin/maintain/push).

Integration PR: #4, open, draft, unmerged; base `main`; head `175b64169989b1261c70cae6926a14440d4d1fb0`.

The exact PR-head workflow records were re-read:

| Workflow | Run ID | Result | What it establishes |
|---|---:|---|---|
| AskDube CI | 52582093432 | **Success** | Gateway unit/safety tests, secret/private-key pattern scan, full-history Gitleaks, actionlint, JVM/Robolectric tests, Android lint, debug APK assembly and SHA-256 computation completed successfully. |
| Android Native Instrumentation Tests | 52582093463 | **Success** | SQLCipher/Room instrumentation completed on the configured Android emulator. This is not a Redmi 15C physical-device result. |
| CodeQL Security Analysis | 52582093457 | **Success** | Java/Kotlin and JavaScript/TypeScript analysis jobs completed successfully. A successful analysis workflow is not equivalent to zero open security alerts or an approved alert disposition. |

These are pull-request event runs, not release-event runs on a protected `main` commit. They do not authorize production signing or release.

## Confirmed implementation posture

- Production Room schema v4, Room 2.8.5, SQLCipher Android 4.22.0 and FTS5 migration are present in the integration code.
- Native Cactus/Qwen3 inference remains disabled: `CactusNativeBridge.isInferenceAdapterIntegrated` is false. The deterministic retrieval/structured response must not be represented as neural generation.
- Passkey verification remains fail-closed and incomplete.
- Drive, OneDrive/SharePoint and Dropbox operations remain incomplete. S3 transfer still lacks accepted bounded-memory multipart/resumable operation.
- The research gateway remains default-deny until authenticated identity and deployment are completed.
- Portable vault-key recovery, global network-egress proof, full legal corpus/practitioner acceptance, and durable crash/restart recovery remain release blockers.
- The update manager performs HTTPS endpoint restrictions, redirect refusal, bounded download, size and SHA-256 verification, package/version checks, and signing-certificate pinning before handing the APK to Android's installer. This source-level defence does not by itself resolve the reported CodeQL alert; the alert must be re-read and adjudicated against the exact current source and analyzer result.

## Remediation work completed in this execution

1. Re-checked repository metadata and PR #4 state.
2. Re-checked the exact current PR-head CI, instrumentation and CodeQL run records and their individual jobs.
3. Created an isolated remediation branch from the verified remediation-record commit, whose parent is the integration PR #4 head.
4. Replaced the APK `Intent.ACTION_VIEW` hand-off with Android `PackageInstaller.Session`: the verified APK is streamed from app-private storage into the installer session, re-hashed during staging, and committed through an explicit, non-exported status receiver. The receiver launches Android's pending user-confirmation UI when requested. APK size, SHA-256, package ID, version and pinned signer checks remain in place.
5. Registered the private PackageInstaller status receiver in the app manifest.
6. Expanded CI, instrumentation and CodeQL pull-request branch filters so the remediation PR targeting the integration branch can receive the same automated checks.
7. Added a release gate that refuses signing while any open High/Critical code-scanning alert exists. This is distinct from checking whether the CodeQL workflow itself completed.
8. Corrected Cloudflare deployment configuration so `CLOUDFLARE_ACCOUNT_ID` is consumed as a GitHub Actions variable, while `CLOUDFLARE_API_TOKEN` remains a repository secret.
9. Explicitly set `RESEARCH_GATEWAY_ENABLED = "false"` in Wrangler configuration.
10. Added `docs/deployment/CLOUDFLARE_GATEWAY_CREDENTIALS.md` documenting exact deployment credential names, scopes and storage locations.
11. Preserved `main`, PR #4, the existing integration branch, production signing identity and owner-controlled deployment settings.

### Cactus/Qwen3 runtime compatibility finding

No native Cactus library or model was added in this pass. Current upstream evidence documents Android ARM64 builds via `cactus build --android` and Kotlin/JNI bindings, but the Cactus upstream issue #795 remains open and reports that the published Android AAR 1.4.3-beta cannot load the published Cactus model weight format; the issue also reports that engine v2.1.0 source did not yet read the relevant tensor flags. The current Qwen3-0.6B model repository is updated beyond the issue's original model version, but no authoritative compatibility proof was found tying a specific Android runtime build to the exact currently published Qwen3-0.6B INT4 weights. Therefore, selecting an AAR, pinning a model revision, or declaring the adapter integrated would be an unsupported assumption. The correct next step is an upstream-version-pinned Android ARM64 compatibility proof on the actual Redmi 15C, followed by JNI integration only after load/generate/unload tests pass. The existing runtime truthfulness guard remains disabled.

Additional release-control implementation after the first verification run:

12. Refactored the signed release workflow into three ordered jobs: build/sign candidate on GitHub-hosted infrastructure; install and smoke-test that exact APK on the physical Redmi 15C through a trusted self-hosted Windows runner; publish the exact same APK only if physical-device acceptance succeeds.
13. Added `docs/testing/REDMI_15C_SELF_HOSTED_RUNNER.md` with the one-time USB/ADB runner setup and evidence contract. The runner must be labelled `redmi15c`; it must not uninstall the existing app or clear app data.
14. Added `scripts/verify_release_readiness.py` and wired it into the production release workflow. It fails closed unless the reviewed Cactus adapter is integrated, the exact INT4 model revision/size/HTTPS URL/SHA-256 are pinned and validated, and a valid ELF64 AArch64 `libcactus_engine.so` is packaged. The current code intentionally fails this gate because the runtime/model pairing remains unresolved.
15. Added a CI Python syntax check for the release-readiness gate.
16. Added a release-notes legal-use disclosure consistent with the product owner's instruction that practitioner review occurs after delivery.

The latest remediation PR head is `b8df5597a838d71e2895d72f85fbfa4494f03b1a`. Fresh AskDube CI, instrumentation and CodeQL runs have been queued for that exact head. The earlier head `a2d4a54dcb5743267bf0cf0347223d8232f1d620` passed AskDube CI and both CodeQL analyses; its emulator instrumentation was still running when subsequent workflow changes superseded that head. Do not treat those earlier results as acceptance for the latest commit.

No claim is made that the PackageInstaller remediation, physical-device gate, or Cactus runtime have passed final acceptance until the latest workflows and a real Redmi 15C run complete.

## Acceptance-gate register

| Gate | Current state | Evidence required to close |
|---|---|---|
| Current PR-head automated CI | **Pass** | Fresh all-green required workflows on the final candidate SHA. |
| SQLCipher/Room emulator instrumentation | **Pass** | Additional preserved-data migration, interruption/recovery and corruption tests; exact final-SHA run. |
| CodeQL workflow execution | **Pass** | Read and resolve the actual open security alert(s); exact final-SHA analysis. |
| Production Cactus/Qwen3 ARM64 inference | **Blocked** | Pinned compatible engine/weight pair, licence and SHA-256 verification, reproducible native build, real load/generate/stream/cancel/unload tests. |
| Redmi 15C 4 GB acceptance | **Blocked** | Physical Xiaomi Redmi 15C 4G test record with ABI, OS/build, PSS/native heap, latency, thermal and process-death evidence. |
| South African legal correctness | **Blocked** | Versioned authoritative corpus, pinpoint/original-source verification and practitioner-signed benchmark results. |
| Forensic workflow completeness | **Blocked** | Resumability/recovery tests, evidence-to-issue coverage, financial reconciliation and civil/criminal golden-corpus review. |
| Ingestion/export interoperability | **Blocked** | Representative OCR/Office corpus, bounded-memory measurements and LibreOffice/Microsoft Office open/render comparisons. |
| Portable key recovery | **Blocked** | Threat-modelled recovery/rotation/revocation design and second-device restore tests. |
| Global offline/privacy boundary | **Blocked** | Complete egress inventory and packet-level offline-mode tests; reviewed data minimisation/anonymisation controls. |
| Passkeys | **Blocked** | Production WebAuthn relying-party implementation and negative/positive protocol tests. |
| Cloud drive providers | **Blocked** | Live OAuth lifecycle and list/upload/download/delete/revoke/conflict tests for each named provider. |
| Authenticated research gateway | **Blocked** | Authenticated identity, durable/distributed rate limiting, deployment evidence and live provider tests. |
| APK signing/release | **Blocked** | Protected main, exact-SHA push-event checks, owner-configured persistent signing identity and pinned certificate, HTTPS update manifest, signed APK verification and GitHub Release publication. |
| User acceptance | **Blocked** | Explicit product-owner and practitioner acceptance; physical-device evidence. |

## Legal practitioner review sequencing

Per the product owner's explicit instruction on 29 December 2026, South African legal practitioner review of legal content, templates, and legal-output quality is a **post-delivery acceptance activity**. It is not to be represented as completed and is not to be silently inserted as a precondition to technical APK delivery. The APK/release workflow must still pass all technical, security, signing, integrity, installation and target-device gates. Release notes and in-app disclosures must accurately state that legal templates and automated outputs require independent practitioner verification and are not approved legal advice.

## Release decision

**NO-GO at the current execution checkpoint.** No production APK is approved or published by this execution. A debug APK and green PR workflows are not production release evidence. Do not bypass the release workflow, invent signing inputs, rotate existing keys, enable incomplete cloud/passkey/gateway features, or mark blocked gates as passed.


## 30 December 2026 — resumed verification and Cactus gate correction

### Exact remediation-head workflow results

The prior checkpoint's pending workflows subsequently completed successfully on commit `90d2c045ba2c513363c4a6c911ba8d456437d46b`:

| Workflow | Run ID | Result |
|---|---:|---|
| AskDube CI | 52604100335 | **Success** — JVM/Robolectric, Android lint, debug APK assembly, gateway tests, secret-pattern scan, full-history Gitleaks, actionlint and fail-closed readiness-gate check all passed. |
| Android native instrumentation | 52604100279 | **Success** — SQLCipher/Room instrumentation on the configured emulator passed. |
| CodeQL | 52604100363 | **Success** — Java/Kotlin analysis and JavaScript/TypeScript analysis completed. The PR CodeQL check reported no new alerts in code changed by PR #6. |

This proves automated checks for that exact commit only. The CodeQL check's “no new alerts in code changed by this pull request” result is not proof that every pre-existing repository alert is closed. The repository's rulesets endpoint returned an empty list; the connected GitHub integration could not read branch protection because GitHub returned HTTP 403. Therefore main-branch protection and the pre-existing APK installation alert's final disposition remain unverified. The release workflow continues to fail closed on open High/Critical code-scanning alerts.

### Cactus upstream evidence — corrected runtime selection

A further upstream check identified an important version/provenance distinction:

- Cactus's Android build documentation describes building `libcactus_engine.so` for Android ARM64 with `cactus build --android`, and its Kotlin documentation describes the JNI bridge and the native init/complete/destroy lifecycle: https://docs.cactuscompute.com/v2.2.1/android/ and https://docs.cactuscompute.com/v2.2.1/kotlin/
- The `cactus-engine 2.2.2` PyPI release lists Linux ARM64 and macOS ARM64 Python wheels, but no Android wheel; PyPI also reports no build provenance for those release files: https://pypi.org/project/cactus-engine/2.2.2/
- Cactus's compatibility guidance says model weight-format tags must be matched to a runtime that supports them; a package's ordinary semantic version is not itself a substitute for an exact model-format compatibility proof: https://docs.cactuscompute.com/latest/docs/compatibility/
- Upstream issue #795 reports a weight-format incompatibility in the published Android AAR 1.4.3-beta. It is a warning that must be tested against the exact source-built engine and exact model archive; it does not establish that every later source build is incompatible: https://github.com/cactus-compute/engine/issues/795
- The pinned Qwen3-0.6B INT4 archive remains at HF revision `595bcb0`, but no real native model load/generation run against that archive has been produced.

Accordingly, the app's runtime descriptor no longer labels Cactus Engine v2.2.2 as the Android candidate. It now says the Android ARM64 source-build version remains unverified. No AAR, Python wheel, or Linux ARM64 wheel is being misrepresented as an Android JNI library. The native adapter flag remains false, artifact validation remains false, no model download is enabled, and no remote inference fallback is introduced.

### Release-gate correction

The previous readiness script compared the Cactus engine package semantic version numerically with the Hugging Face weight version. Those are not guaranteed to be the same version namespace. That comparison has been removed.

The release gate now requires an explicit `modelCompatibility` proof object in `cactus-engine-build.json`, including exact model revision, weight version, archive SHA-256, successful native load and generation tests, offline-inference success, target device identity, and the path plus SHA-256 of a repository-stored device report. The report is re-read and its model revision, weight version, archive digest, device ABI, load/generate result and offline result are independently checked. This deliberately makes it impossible to satisfy the production gate merely by choosing a numerically larger runtime version.

The gate remains expected to fail today: the adapter, Android native library, model compatibility report and on-device inference evidence do not exist yet. The current runtime descriptor's unverified wording is intentional.

### Current branch state and release decision

The above checks were for commit `90d2c045ba2c513363c4a6c911ba8d456437d46b`. Follow-up commits have since been added to the same PR #6 branch to correct the version-comparison flaw and remove the unsupported runtime-version label. Those later commits require their own fresh CI, instrumentation and CodeQL results before they can be treated as verified.

PR #6 remains a draft, open and unmerged, based on `codex/askdube-integration-2026-12-16`. No changes have been made to `main`; no production key was read or rotated; no Cloudflare deployment was performed; no physical Redmi 15C run has been recorded; and no production APK has been signed or published.

**Release decision remains NO-GO.** The automated checks on the earlier head are positive evidence, but they do not close the new commits' verification, Cactus integration, existing alert disposition, protected-main, owner-secret, physical-device, or other product acceptance gates.
