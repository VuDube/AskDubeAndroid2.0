# Release Procedure

Workflow: `.github/workflows/release.yml`.

Preconditions: reviewed/merged code; passing Android unit/Robolectric, lint, debug build, gateway and Android instrumentation checks; protected default branch with required checks; confirmed repository visibility; persistent PKCS#12 release keystore; configured certificate SHA-256 and update-manifest URL; verified Worker endpoint.

The workflow accepts a `vX.Y.Z` tag or manual dispatch from `main`/`master`. It checks the commit is contained in `main`, validates the signing certificate, runs tests, builds the minified release APK, verifies its signature and publishes the APK plus SHA-256 checksum. It does not build an AAB.

No production GitHub Release or signed release artifact was present during the audit. Signing secrets and the update endpoint were not independently verified. Do not tag a production release until all gates pass.
