# AskDubeAndroid2.0 — Repository Forensic Audit

**Date:** 2026-12-16  
**Repository:** `VuDube/AskDubeAndroid2.0`  
**Branch:** `codex/askdube-integration-2026-12-16`  
**Audit code commit:** `3f46e1219649a0b8ea7e5609fad59d75d62045e1`

## Scope and evidence limits

Examined repository metadata, branches/PRs, recursive tree, Kotlin Android source/UI, tests, prompt assets, Gradle configuration, GitHub Actions, Worker source/tests and security/privacy/storage/release documentation. The recursive tree at the audited commit contained 143 tracked files, 49 Kotlin files, 5 GitHub Actions workflows and 14 prompt-manifest assets.

This is a static repository audit, not proof of runtime behaviour. GitHub Actions/Cloudflare secret values, secret-scanning alert state, full Git-history scan results and earlier failed-job logs were not accessible through the connected interface. No physical Android device, provider sandbox, production Worker or signed release artifact was available.

## Repository exposure and governance

- GitHub reports the repository as **public**; default branch is `main`.
- Listed branches report `protected=false`; no repository rulesets were returned.
- Four pull requests (#1–#4) are open and marked draft; none is merged.
- No GitHub Releases were present.
- Public tracked content includes application source, product/UX briefs, prompt assets and security documentation. No client matter corpus was identified in the audited tracked tree; this is not a full history secret scan.
- Earlier project notes described this repository as private, but no direct user instruction to change visibility was found. Owner confirmation is required before changing access policy.

## Architecture and features

- Native Kotlin app with Compose, Navigation Compose, Room, SQLCipher configuration, DataStore, WorkManager, Android Keystore and bundled ML Kit Latin OCR.
- Hilt is not configured; application/service-locator construction is used.
- Room currently uses FTS4; the product brief specifies FTS5.
- New document originals and pasted text are AKD1 encrypted in the development branch. Parser/OCR/PDF preview use temporary decrypted cache files; cleanup is not guaranteed forensic erasure.
- SQLCipher migration is configured but instrumentation acceptance remains pending.
- WorkManager document import now requests persistable SAF grants and tracks completion; transient I/O retries are bounded.
- Cactus native JNI/Kotlin integration and a validated Qwen artifact are absent. Model download is disabled. Current responses are deterministic workflows over FTS4 retrieval.
- Prompt manifest declares 3 system prompts, 5 policies, 5 schemas and 17 skill descriptors. Individual asset checksum verification/schema enforcement and complete skill execution are not established.
- No MCP server, general plugin host or multi-agent runtime was found.
- Cloud sync fails closed; OAuth drive operations are incomplete; portable recovery/rotation/second-device restore are absent.
- Passkey verification returns HTTP 501 and client flow is disabled.
- Research routes fail closed by default. Authenticated client identity and distributed rate limiting are not implemented; in-memory rate limiting is isolate-local and the PII guard is limited pattern matching.
- Gateway source fetch now refuses upstream redirects and enforces streamed body limits.

## UI/UX and tests

Compose screens exist for home, matters, library/search, chat, forensics/drafting, research, onboarding/lock and workspace management. Automated UI coverage is a small Robolectric smoke suite; full visual regression, accessibility/TalkBack and physical-device acceptance are not established.

The repository has 20 declared JUnit test methods across JVM/Robolectric and Android instrumentation sources. Gateway tests passed on commit `3f46e1219649a0b8ea7e5609fad59d75d62045e1`. The Android JVM/Robolectric/lint/debug build and native instrumentation were still running at report creation; earlier runs failed or were cancelled.

## CI/CD and automation

Five workflows exist: Android CI, Android instrumentation, Cloudflare deployment, release signing/publishing and signing-secret provisioning. The release workflow builds a signed APK only, requires persistent signing secrets/certificate fingerprint/update URL and has not published a release. The gateway has no `package-lock.json`; dependency installation is not fully reproducible. CodeQL/Dependabot and immutable-SHA pinning of all Actions are outstanding. CI credential scanning is heuristic, not a full Git history scan.

## Ordered outstanding work

1. Confirm intended repository visibility; configure branch protection/rulesets and required checks.
2. Obtain passing Android unit/Robolectric/lint/debug build and native instrumentation results.
3. Validate SQLCipher and AKD1 migration/recovery on reference hardware.
4. Complete Cactus native integration, verified Qwen artifact and actual offline inference.
5. Resolve FTS5 and Hilt against the controlling brief.
6. Implement real WebAuthn and authenticated research gateway access, distributed quotas and privacy controls.
7. Complete OAuth/provider storage, cloud sync, portable key recovery, conflicts and restore.
8. Complete prompt/schema integrity, actual skill execution and any required MCP/plugin architecture.
9. Complete South African legal-source currency, practitioner-reviewed quality tests, UI/accessibility and Redmi 15C acceptance.
10. Complete dependency/SAST/secret-history review, signing-secret verification, Cloudflare deployment and signed release acceptance.

**Conclusion:** material security and reliability improvements have been committed to the development branch, but the application is not complete, not merged to `main`, and not accepted for production.
