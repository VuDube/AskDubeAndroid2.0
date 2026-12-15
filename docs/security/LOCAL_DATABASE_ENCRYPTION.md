# Local Room database encryption

Status: SQLCipher integration and migration implementation added on the cloud-connect development branch; CI and device acceptance are still required.

## Design

- Room 2 remains the data access layer.
- SQLCipher for Android Community Edition 4.21.0 encrypts the complete SQLite database, including Room tables, FTS virtual tables, indexes, triggers and structured matter records.
- A random 256-bit database passphrase is generated locally. It is not derived from a user PIN or password.
- The passphrase is wrapped using the existing AES-256-GCM Android Keystore master key. Only the authenticated wrapped value is persisted in app-private SharedPreferences.
- If an existing wrapped key cannot be decrypted, startup fails closed. The app must never generate a replacement key and present the existing encrypted database as an empty workspace.
- Room opens only through SQLCipher's `SupportOpenHelperFactory`.
- SQLCipher Community Edition license and attribution are surfaced in Help, Diagnostics & About.

## Existing plaintext database migration

The migration runs before the Room database instance is exposed:

1. Check whether the database is already readable and passes SQLCipher integrity validation with the protected key.
2. For a recognised plaintext SQLite database, checkpoint and close WAL, switch to rollback-journal mode, and preserve a byte-for-byte plaintext recovery backup.
3. Export the full source database to a temporary SQLCipher database using `sqlcipher_export()`. Preserve `user_version` and `application_id`.
4. Verify the encrypted copy by opening it with the protected key, running `PRAGMA integrity_check`, and reading its schema.
5. Promote the verified encrypted database. Retain the plaintext backup until Room opens the encrypted file and validates the current Room schema/migrations.
6. Delete the plaintext recovery copy only after successful Room open. If Room validation fails, restore the preserved plaintext database and fail startup rather than silently creating an empty database.
7. Temporary and backup files allow interrupted migration to be retried without intentionally discarding the only readable copy.

## Security and recovery limitations

- This protects Room's database file and SQLCipher-managed journal/WAL pages. It does not encrypt exported files, screenshots, notification previews, OS-managed artifacts, or every Android/system-level copy.
- New imported originals are streamed into authenticated AKD1 AES-256-GCM objects under the app-private `filesDir/vault`; pasted text is encrypted before its original is persisted. Import parsing/OCR and PDF preview decrypt only into the app-private `cacheDir/askdube-decrypted` staging area. The import path deletes its staging file after extraction, preview disposal deletes its temporary PDF, and startup removes abandoned staging files. This is not a guarantee of forensic erasure on flash storage.
- Existing plaintext originals are migrated at startup only after source SHA-256 verification, encrypted-object authentication and matching plaintext digest; the Room path is switched before the old copy is deleted. The migration implementation and new stream-encryption round trip still require passing Android instrumentation and reference-device acceptance. Derived text/chunks remain dependent on the SQLCipher database migration, which has not yet passed native instrumentation.
- The database passphrase is wrapped by a device-bound Android Keystore key. This is not a portable recovery mechanism. App reinstall, device replacement, Keystore invalidation or loss of the key can make the encrypted local database inaccessible. Do not promise cross-device restore until portable recovery is implemented and tested.
- Android backup/restore is disabled for the app to avoid restoring an encrypted database without its device-bound key.
- Deleting the migration backup removes the app-visible plaintext file, but flash storage wear-leveling means software cannot guarantee forensic overwrite of every historical physical flash cell. The device's Android file-based encryption remains an additional platform protection.
- A user-visible, verified backup/export and recovery workflow remains necessary before production legal-data use.

## Acceptance tests required

- Existing Room v2 database migrates without losing matters, documents, chunks, FTS rows, chronology, evidence, obligations, drafts, audit records or indexes.
- Existing v1 database applies the Room 1→2 migration after SQLCipher export.
- Process interruption at each migration phase is recoverable; retry is idempotent.
- Wrong key and corrupted/tampered database fail closed; no new empty database is silently created.
- SQLCipher database cannot be read by the platform plaintext SQLite API.
- SQLCipher `PRAGMA integrity_check` returns `ok`.
- WAL, journal and temporary files are not left as plaintext.
- Redmi 15C 4 GB startup time, query latency, memory and battery are measured with realistic matter sizes.
- A physical-device test confirms Android Keystore key persistence across process death and normal app updates.
- A separately reviewed recovery process is tested before cloud restore or device migration is enabled.
