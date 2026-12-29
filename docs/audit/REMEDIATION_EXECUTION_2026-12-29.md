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

No claim is made that the PackageInstaller remediation, model runtime, or new workflow changes have passed a build or security analysis until fresh workflows run on this remediation PR head.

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
