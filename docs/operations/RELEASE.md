# Release Procedure

Workflow: `.github/workflows/release.yml`.

Preconditions: `main` branch protection must be enabled with required CI, instrumentation and CodeQL checks;  reviewed/merged code; passing Android unit/Robolectric, lint, debug build, gateway and Android instrumentation checks; protected default branch with required checks; confirmed repository visibility; persistent PKCS#12 release keystore; verified encrypted offline keystore/password backup downloaded and stored; configured release-signing secrets and matching certificate SHA-256 variable; configured update-manifest URL; verified Worker endpoint.

The workflow also installs the exact checksum- and signer-verified release APK on an Android API 35 emulator and verifies that the launcher activity starts before publishing. This is a CI side-install smoke test; it does not replace physical Redmi 15C acceptance.

The workflow accepts a `vX.Y.Z` tag or manual dispatch from `main`/`master`. It checks the commit is contained in `main`, validates the signing certificate, runs tests, builds the minified release APK, verifies its signature and publishes the APK plus SHA-256 checksum. It does not build an AAB.

No production GitHub Release or signed release artifact was present during the audit. Signing secrets and the update endpoint were not independently verified. Do not tag a production release until all gates pass.


## One-time signing setup

Do not dispatch `.github/workflows/provision-signing-secrets.yml` until the owner has confirmed there is no existing production signing identity to preserve and has configured both `ACTIONS_ADMIN_TOKEN` (repository Secrets/Variables write) and `SIGNING_BACKUP_PASSPHRASE` (strong random passphrase, at least 32 characters). The workflow refuses to overwrite any existing signing secret or certificate fingerprint variable. After it completes, immediately download the encrypted signing-backup artifact, store it offline, and retain the backup passphrase separately. Then configure `ASKDUBE_UPDATE_MANIFEST_URL` only after the authenticated update gateway is deployed and verified.
