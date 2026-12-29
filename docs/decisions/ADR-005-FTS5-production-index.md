# ADR-005: Production FTS5 external-content index

- **Status:** Implemented on the integration branch; final release acceptance remains subject to migration and target-device verification.
- **Supersedes:** The FTS4 search-index choice recorded in ADR-001 and the original Room v2 data-model description.
- **Production database:** Room schema version 4, Room 2.8.5 runtime and SQLCipher Android 4.22.0.
- **Decision:** Keep `document_chunks` as the authoritative Room entity table and maintain a separate SQLite FTS5 external-content virtual table named `document_chunks_fts`, using `rowid` as the content row identifier. Synchronize inserts, updates and deletes with explicit SQLite triggers.
- **Migration:** `MIGRATION_3_4` replaces legacy FTS4 synchronization triggers and index, creates the FTS5 index and rebuilds it from existing `document_chunks` rows. It does not rewrite document originals or chunk records.
- **New databases:** The shared `fts5IndexCallback()` creates the same index and triggers during Room's `onCreate` callback.
- **Query safety:** DAO search uses a bound `SimpleSQLiteQuery` for the FTS expression, matter ID and result limit; user text is not interpolated into SQL.
- **Evidence:** Production `AskDubeDatabase` is schema version 4. `VaultDatabaseSecurityInstrumentedTest` exercises encrypted database creation, FTS5 indexing, insert/update/delete synchronization and close/reopen. `Room3SqlCipherFts5CompatibilityTest` separately exercises a Room 3 compatibility probe and a production-style FTS migration fixture.
- **Remaining acceptance:** Test every shipped production schema path with preserved realistic data, interrupted migration and recovery; inspect exported schema history; measure query correctness and latency on the Redmi 15C. The isolated Room 3 proof is not a substitute for production Room migration acceptance.
