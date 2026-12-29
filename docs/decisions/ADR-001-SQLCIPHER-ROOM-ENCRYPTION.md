# ADR-001: Encrypt the Room database with SQLCipher

- Status: Implemented on the development branch; CI and physical-device acceptance pending.
- Date: 2026-12-14.

## Context

AskDube stores confidential matter data, document metadata, extracted text chunks, FTS indexes, drafts, evidence, chronology, obligations and audit events in Room/SQLite. Ordinary SQLite does not encrypt database pages. Encrypting only imported document files would leave the database and its derivatives exposed.

The product specification explicitly requires encrypted local metadata/database fields and permits SQLCipher as a maintained Room-compatible option.

## Decision

Use SQLCipher for Android Community Edition 4.21.0 as the SQLite engine behind Room 2.

- Keep Room entities, DAOs, schema migrations and repositories.
- Open Room through SQLCipher's SupportOpenHelperFactory.
- Generate a random 256-bit database passphrase.
- Wrap the passphrase with the existing Android Keystore AES-GCM key.
- Persist only the authenticated wrapped passphrase in app-private preferences.
- Fail closed if an existing encrypted database's wrapped key cannot be recovered.
- Migrate existing plaintext SQLite using SQLCipher's sqlcipher_export(), preserve a recovery copy until Room opens and validates the encrypted database, then remove the app-visible plaintext backup.
- Disable Android backup/restore for app-private data because the database key is device-bound.
- Retain FTS and all Room tables inside the encrypted database.
- Include the current upstream Community Edition license, the LibTomCrypt 1.18.2 Unlicense and SQLite public-domain notice; expose all three in the app's About screen.

SQLCipher 4.21.0 is selected as the latest stable SQLCipher 4 release. The upstream SQLCipher 5.0.0-rc is a release candidate explicitly intended for testing, not production, and is not used here. Moving to SQLCipher 5 requires a separate compatibility and migration review.

## Alternatives considered

1. Encrypt selected Room fields with custom TypeConverters. Rejected as the primary database protection because it is easy to miss sensitive columns, leaves indexes/FTS and other metadata exposed, and complicates searchable fields.
2. Encrypt only document files. Rejected because extracted text, matter metadata, drafts and audit data remain in SQLite.
3. Keep plaintext SQLite and rely only on Android file-based encryption. Rejected because the product requires application-level database encryption and stronger protection for app data.
4. A custom SQLite encryption layer. Rejected because custom cryptography and a custom SQLite engine would increase security and maintenance risk.

## Consequences

- Database pages, Room records, FTS tables and SQLCipher-managed WAL/journal pages are encrypted at rest.
- SQLCipher adds native binaries and some CPU/IO overhead. Benchmark on the Redmi 15C 4 GB device.
- The current Community Edition license must be reproduced in the distributed app and documentation. The 4.21.0 Android release uses LibTomCrypt 1.18.2 as its community crypto provider; its Unlicense and SQLite's public-domain notice are also included.
- The one-time migration must be idempotent and recoverable. It must never overwrite the only readable database copy.
- The migration's temporary plaintext backup can be deleted from app-visible storage, but flash wear-leveling prevents a software guarantee of forensic overwrite of every historical physical flash cell.
- The database passphrase is device-bound through Android Keystore. Portable recovery is not implemented by this ADR.
- Separate original document files, parser/OCR temporary files and exports are not covered by SQLCipher. Cloud backup remains disabled until those paths are secured and portable recovery is completed.

## Verification required

- Robolectric tests use the actual SQLCipher native library and a real Room database fixture.
- Verify the migrated database is not readable through platform plaintext SQLite.
- Verify correct key, wrong key, integrity check, tamper detection, Room schema validation and data preservation.
- Test process interruption/retry at migration stages.
- Test on the Redmi 15C with realistic matter/document sizes and measure startup, query latency, PSS, memory, thermal and battery effects.
- Security review the complete file/cache/export/backup surface before production acceptance.

## References

- https://github.com/sqlcipher/sqlcipher-android/releases
- https://www.zetetic.net/sqlcipher/community/
- https://github.com/libtom/libtomcrypt/blob/develop/LICENSE
- https://sqlite.org/copyright.html
- https://www.zetetic.net/sqlcipher/sqlcipher-for-android-community/
- https://www.zetetic.net/sqlcipher/encrypting-plaintext-databases/
- https://developer.android.com/training/data-storage
