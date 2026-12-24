# AskDube release and update distribution

## Distribution contract

- The installable release artifact is a **signed APK** named `AskDube-X.Y.Z.apk`.
- The APK is uploaded as an individual GitHub Release asset. It is not wrapped in a ZIP.
- `SHA256SUMS.txt` accompanies the APK for independent integrity checking.
- Release notes contain a concise change summary, installation guidance, source commit and checksum reference.
- A release must never be published if the persistent release signing key is unavailable or invalid.
- The same application ID and persistent signing identity must be retained for every upgrade. Replacing the key breaks normal Android update continuity.

GitHub may also display automatically generated source-code archives for a release. Those are not the installable app artifact; users should download the named `.apk` asset.

## One-time signing setup

The release workflow requires these repository Actions secrets:

- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Also add this repository Actions variable:

- `ASKDUBE_RELEASE_CERT_SHA256` — the colon-separated SHA-256 certificate fingerprint printed by the keystore generator. This pins the signing identity across all releases.

Generate the key once on a trusted computer with JDK/keytool, OpenSSL and GitHub CLI installed:

```bash
bash scripts/generate-release-keystore.sh ./signing-artifacts
```

The script refuses to overwrite an existing keystore. It creates a PKCS#12 keystore, a Base64 copy and a credentials summary. Keep the original `.p12` and credentials in an encrypted offline backup/password manager. Do not commit, email, or upload the private keystore to the repository.

From the same trusted computer, set the repository secrets:

```bash
gh secret set RELEASE_KEYSTORE_BASE64 < ./signing-artifacts/askdube-release.p12.base64
gh secret set RELEASE_KEYSTORE_PASSWORD --body "THE_GENERATED_STORE_PASSWORD"
gh secret set RELEASE_KEY_ALIAS --body "askdube-release"
gh secret set RELEASE_KEY_PASSWORD --body "THE_GENERATED_KEY_PASSWORD"
gh variable set ASKDUBE_RELEASE_CERT_SHA256 --body "THE_SHA256_FINGERPRINT_FROM_THE_GENERATOR"
```

Replace the password examples with the exact values in the generated local credentials summary. Do not paste passwords into chat or source files. Verify all four secrets and the signing-fingerprint variable exist in GitHub repository Settings → Secrets and variables → Actions. GitHub intentionally does not reveal stored secret values. Set the fingerprint variable without changing its hex digits; the workflow normalises colons and letter case.

**Do not generate a second key to solve a missing-secret error.** Recover the original keystore and credentials. If the key is lost, an APK signed with a new key cannot normally update installations signed by the old key.

## Publishing a release

Only publish from a reviewed, merged, tested commit on the default branch after branch protection and required-check enforcement have been configured. The current `main` branch is reported unprotected and has no repository rulesets, so this release prerequisite is not presently satisfied:

```bash
git checkout main
git pull --ff-only
git tag -a v1.2.0 -m "AskDube 1.2.0"
git push origin v1.2.0
```

Replace the example version with the next unused semantic version. The release workflow:

1. runs the research-gateway tests;
2. validates all signing secrets and the keystore alias;
3. runs Android unit tests and release lint;
4. builds the release APK using the persistent signing key;
5. verifies the APK signature;
6. creates the direct-download APK and SHA-256 checksum;
7. generates release notes from commits since the previous version tag;
8. publishes the APK and checksum as individual GitHub Release assets.

The workflow intentionally fails closed if signing is not configured. It does not publish an unsigned APK or an AAB as a substitute for the requested APK.

## In-app update / OTA decision

### Important repository privacy constraint

The repository is currently reported by GitHub as public. Previous project notes described it as private, so visibility must be explicitly reconciled before production. If it remains public, the Worker can query public releases without a GitHub token; if it is changed to private, a least-privilege token must be stored only as a Cloudflare Worker secret. A token or client secret must never be embedded in the APK.

### Recommended zero-cost architecture

Keep the source repository private and use a small Cloudflare Worker as a public, read-only update distribution gateway:

- Store a least-privilege GitHub credential as a **Cloudflare Worker secret**, never in Android resources, BuildConfig, or the APK.
- The Worker queries only the latest published AskDube release and only serves the exact `AskDube-X.Y.Z.apk` release asset.
- Expose a small version manifest (version name/code, concise notes, APK size, SHA-256 digest and download route).
- Stream the APK response from GitHub to the device. Do not buffer the APK in Worker memory.
- Keep the endpoint read-only; reject arbitrary asset IDs, URLs, paths, uploads and release mutations.
- The Android client checks the manifest over HTTPS, compares version codes, verifies the downloaded APK digest, and launches Android's package installer.
- Persist a dismissed version so **Update later** does not repeatedly interrupt the user. Recheck on a later foreground session and optionally with a low-frequency WorkManager task.
- Keep Android's installer confirmation. The user must approve installation; a standard consumer app cannot silently install an APK.

Cloudflare documents a Workers Free allowance of 100,000 requests/day and 10 ms CPU per invocation, with no enforced Worker response-body size limit. A streaming proxy is therefore a better fit than loading the APK into memory. Quotas, GitHub API limits, network interruptions and provider availability still apply. See the official Cloudflare limits and streaming guidance:
- https://developers.cloudflare.com/workers/platform/limits/
- https://developers.cloudflare.com/workers/best-practices/

### Android update endpoint and artifact-publication hardening

The Android client accepts only the exact HTTPS manifest route `/v1/updates/latest` and APK route `/v1/updates/apk` on the same configured gateway origin. It rejects query strings, fragments, user-info credentials, alternate paths and non-standard ports.

APK downloads are written to a unique temporary file. Size, SHA-256, package ID, version name/code and pinned signing-certificate checks complete against that temporary artifact before it is atomically moved into the FileProvider-visible update directory. A failed or interrupted transfer deletes the temporary file and does not publish a partial APK to the installer.

### Required release/update security checks

- HTTPS only; no cleartext update endpoints.
- Exact package ID and monotonically increasing Android `versionCode`.
- Verify SHA-256 before installation.
- Preserve the release signing key; Android's package installer remains the final signing-identity enforcement point.
- No downgrade installation.
- No automatic install attempt without an explicit user action.
- Handle unknown-source permission, insufficient storage, interrupted downloads, checksum mismatch, stale manifests, unsupported releases and installer cancellation.
- Do not send documents, matter data, credentials, telemetry or legal content to the update service.
- No user-visible success message until the installer/system reports the actual outcome.

### Implemented update path

The current development branch contains:
- Worker routes `GET /v1/updates/latest` and `GET /v1/updates/apk`.
- Exact stable-release and APK filename validation, semantic version checks, GitHub asset SHA-256 requirement, and trusted GitHub asset-redirect host validation.
- Streaming APK proxying; the Worker does not buffer the APK in memory.
- Android foreground update checks, a per-version **Update later** dismissal, streamed APK download, exact size and SHA-256 verification, package/version/pinned-certificate verification, and handoff to Android's package installer.
- A best-effort 24-hour WorkManager check that posts an Android notification with **Update now** and **Update later** actions. WorkManager scheduling is controlled by Android and is not an exact-time or push-notification guarantee; Android 13+ notification permission is required.
- An in-app **Update now / Update later** dialog.
- A Cloudflare Worker deployment workflow and automated gateway tests.

The Android update checker is intentionally inactive in builds where `ASKDUBE_UPDATE_MANIFEST_URL` is empty. This prevents the app from claiming update support before a real gateway URL is configured.

### One-time gateway configuration

Add these GitHub repository Actions secrets:

- `CLOUDFLARE_API_TOKEN` — scoped to deploy Workers scripts and read the account required by Wrangler.
- `CLOUDFLARE_ACCOUNT_ID`.
- `ASKDUBE_RELEASES_TOKEN` — a fine-grained GitHub token restricted to this private repository with **Contents: read** only.

For a private release repository, the deployment workflow publishes `ASKDUBE_RELEASES_TOKEN` to the Cloudflare Worker secret store. For a public repository, an unauthenticated GitHub release read is sufficient and the token is optional. In either case the token, if used, is never placed in the APK or repository files. After the first successful deployment, copy the actual `workers.dev` URL shown by Wrangler and add this GitHub repository Actions variable:

```text
ASKDUBE_UPDATE_MANIFEST_URL=https://<actual-worker-host>/v1/updates/latest
```

Do not leave the angle-bracket example in the variable. The release workflow requires a valid HTTPS URL before it will build or publish a production APK.

The Worker exposes the latest signed APK publicly through its update endpoint. This means the app binary is publicly downloadable even though the source repository remains private. Do not use this architecture if APK downloads must be restricted to authenticated users; that would require an authenticated distribution design.

The app checks for updates when it enters the foreground after onboarding and also schedules a best-effort daily WorkManager check. When Android runs that worker and notifications are permitted, it posts an update notification with **Update now** and **Update later**. WorkManager may defer or skip execution because of Doze, battery restrictions, force-stop, network availability or OEM policies; it is not push messaging and cannot guarantee an exact notification time. The in-app prompt remains available on foreground entry. Update now downloads and verifies the APK, then hands it to Android. Android may require the user to authorize AskDube as an install source and always controls the final installation confirmation.

### Activation gate

The update path is not considered operational until the Worker is deployed to the user's Cloudflare account, its GitHub read-only secret is configured, the real manifest URL is set in the repository variable, a signed production release is published, and a real Android device successfully checks, downloads, verifies and hands the APK to Android's installer. Until those account-specific steps and device tests are completed, the app must not display a fictitious "updates enabled" status.


## Current repository acceptance state (2026-12-16)

- GitHub reports this repository as **public**; no repository rulesets are configured and the `main` branch metadata reports `protected=false`.
- Four pull requests are open and marked draft; none is merged. No GitHub Release or release tag is currently present.
- The release workflow builds and publishes a signed APK only; no AAB build is configured. The APK path is the selected direct-download distribution contract.
- Production signing secrets, Cloudflare deployment credentials, deployed Worker URL and physical-device acceptance have not been verified from this audit.
- The deployment workflow and app updater must remain inactive until the visibility decision, authentication, release signing and end-to-end acceptance gates are resolved.
