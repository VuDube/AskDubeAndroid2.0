# Key Management and Release Signing

## 1. Android Keystore master key

- Provider: Android Keystore.
- Actual alias in `KeystoreCryptoManager`: `askdube_vault_master_aes256`.
- Algorithm: AES-256-GCM with a 128-bit authentication tag and a 96-bit IV.
- Hardware-backed storage is used only where the device/Keystore implementation supports it; hardware backing is not assumed.
- The key is not configured with per-operation biometric authentication. The app's biometric lock is a separate UI access control, not a cryptographic requirement for every decrypt operation.

## 2. AKD1 encrypted document objects

- Each object receives a fresh random 256-bit data-encryption key (DEK).
- Document bytes are encrypted with AES-256-GCM; the DEK is wrapped by the Android Keystore master key.
- New imported originals and pasted text are persisted as authenticated AKD1 objects in app-private internal storage.
- Parsing/OCR and PDF preview decrypt into app-private cache staging files. These files are cleaned after use and abandoned staging files are removed at startup; this is not a guarantee of forensic erasure on flash storage.
- Legacy plaintext-file migration verifies source SHA-256 and authenticated encrypted output before changing the Room path and deleting the old file. Native instrumentation and reference-device acceptance remain pending.

## 3. SQLCipher database key

- A random 256-bit database passphrase is generated locally.
- The passphrase is wrapped using the Android Keystore master key and stored in app-private SharedPreferences.
- SQLCipher for Android is used through Room's open-helper factory.
- Missing/unrecoverable wrapped-key state fails closed; the app must not create an empty database over existing encrypted data.
- Database migration and instrumentation have not yet passed the current acceptance gates.

## 4. Recovery and rotation

The current key hierarchy is device-bound. Portable vault-key recovery, cross-device restoration, key rotation, key revocation, and verified recovery drills are not implemented. Do not enable cloud backup/restore for confidential documents until a reviewed recovery design and full acceptance matrix pass. Loss of the Android Keystore key can make the local encrypted database and document originals unrecoverable.

## 5. Android application signing

- Debug builds use the Android Gradle Plugin's generated debug signing configuration. No repository debug keystore is required or allowed.
- Release builds require the persistent PKCS#12 keystore and all four signing environment values: `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD`.
- The release workflow validates the configured certificate fingerprint and publishes a signed APK plus SHA-256 checksum. It does not currently build an AAB.
- The release keystore and passwords must never be committed to Git or embedded in the APK.
- One-time provisioning requires the explicit `confirm_new_key=GENERATE` dispatch input after the owner has confirmed that no existing production signing key must be preserved. The workflow refuses to run if any release-signing secret or the certificate fingerprint variable already exists; it has no overwrite path.
- Provisioning requires `ACTIONS_ADMIN_TOKEN` with repository Secrets and Variables write permission and a separate `SIGNING_BACKUP_PASSPHRASE` repository secret containing a strong random passphrase of at least 32 characters.
- Before registering the GitHub signing secrets, the provisioning workflow creates an encrypted GPG/AES-256 backup of both the PKCS#12 keystore and the signing-password summary, then uploads that encrypted artifact for 90-day retention. The owner must download the artifact immediately, store it offline, and retain the backup passphrase separately in a password manager. Do not rely on the 90-day artifact as the only backup.
- Provisioning also sets the `ASKDUBE_RELEASE_CERT_SHA256` repository variable. The owner must separately configure `ASKDUBE_UPDATE_MANIFEST_URL` after the authenticated update gateway is deployed and verified.
- The release-signing secrets, certificate variable, Cloudflare deployment credentials and live release endpoint have not been verified by this audit. No production release is present.
