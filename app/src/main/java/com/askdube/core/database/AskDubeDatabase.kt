package com.askdube.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.askdube.core.security.VaultDatabaseSecurity

@Database(
    entities = [
        MatterEntity::class,
        MatterPartyEntity::class,
        DocumentEntity::class,
        DocumentVersionEntity::class,
        DocumentChunkEntity::class,
        ConversationEntity::class,
        ChatMessageEntity::class,
        ChronologyEventEntity::class,
        EvidenceItemEntity::class,
        ObligationEntity::class,
        FinancialEntryEntity::class,
        ContradictionEntity::class,
        LegalAuthorityEntity::class,
        IssueElementEntity::class,
        AdmissionsDenialsEntity::class,
        DraftEntity::class,
        ResearchRecordEntity::class,
        WorkflowRunEntity::class,
        WorkflowStepEntity::class,
        AuditEventEntity::class,
        CloudProviderEntity::class,
        SyncJobEntity::class,
        SyncConflictEntity::class,
        ExportArtifactEntity::class,
        PasskeyCredentialRefEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class AskDubeDatabase : RoomDatabase() {
    abstract fun matterDao(): MatterDao
    abstract fun documentDao(): DocumentDao
    abstract fun chatDao(): ChatDao
    abstract fun forensicDao(): ForensicDao
    abstract fun draftingAndResearchDao(): DraftingAndResearchDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `document_versions` (
                        `id` TEXT NOT NULL,
                        `documentId` TEXT NOT NULL,
                        `matterId` TEXT,
                        `versionNumber` INTEGER NOT NULL,
                        `sha256Hash` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `providerSource` TEXT NOT NULL,
                        `providerRevisionId` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_versions_documentId` ON `document_versions` (`documentId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_versions_matterId` ON `document_versions` (`matterId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `legal_authorities` (
                        `id` TEXT NOT NULL,
                        `matterId` TEXT,
                        `citationTitle` TEXT NOT NULL,
                        `authorityType` TEXT NOT NULL,
                        `jurisdiction` TEXT NOT NULL,
                        `neutralCitationOrActNo` TEXT NOT NULL,
                        `courtOrIssuer` TEXT NOT NULL,
                        `pinpointSectionOrPara` TEXT NOT NULL,
                        `ratioOrRuleSummary` TEXT NOT NULL,
                        `bindingStatus` TEXT NOT NULL,
                        `currencyStatus` TEXT NOT NULL,
                        `checkedAt` INTEGER NOT NULL,
                        `sourceUrl` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_authorities_matterId` ON `legal_authorities` (`matterId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `issue_elements` (
                        `id` TEXT NOT NULL,
                        `matterId` TEXT NOT NULL,
                        `issueTitle` TEXT NOT NULL,
                        `legalStandard` TEXT NOT NULL,
                        `onusParty` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `supportingRefs` TEXT NOT NULL,
                        `evidentialGapNote` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_issue_elements_matterId` ON `issue_elements` (`matterId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `admissions_denials` (
                        `id` TEXT NOT NULL,
                        `matterId` TEXT NOT NULL,
                        `classification` TEXT NOT NULL,
                        `partyName` TEXT NOT NULL,
                        `statementText` TEXT NOT NULL,
                        `sourceDocumentTitle` TEXT NOT NULL,
                        `sourceLocator` TEXT NOT NULL,
                        `withoutPrejudiceFlag` INTEGER NOT NULL,
                        `reviewStatus` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_admissions_denials_matterId` ON `admissions_denials` (`matterId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workflow_steps` (
                        `id` TEXT NOT NULL,
                        `workflowRunId` TEXT NOT NULL,
                        `stepIndex` INTEGER NOT NULL,
                        `stepName` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `detailNote` TEXT NOT NULL,
                        `completedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_steps_workflowRunId` ON `workflow_steps` (`workflowRunId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_jobs` (
                        `id` TEXT NOT NULL,
                        `documentId` TEXT,
                        `matterId` TEXT,
                        `providerId` TEXT NOT NULL,
                        `operationType` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `bytesTransferred` INTEGER NOT NULL,
                        `totalBytes` INTEGER NOT NULL,
                        `attemptCount` INTEGER NOT NULL,
                        `opaqueObjectKey` TEXT NOT NULL,
                        `errorDetail` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_jobs_documentId` ON `sync_jobs` (`documentId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_jobs_providerId` ON `sync_jobs` (`providerId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_conflicts` (
                        `id` TEXT NOT NULL,
                        `documentId` TEXT NOT NULL,
                        `matterId` TEXT,
                        `providerId` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `localSha256` TEXT NOT NULL,
                        `localVersion` INTEGER NOT NULL,
                        `remoteHashOrEtag` TEXT NOT NULL,
                        `remoteModifiedLabel` TEXT NOT NULL,
                        `resolutionStatus` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_conflicts_documentId` ON `sync_conflicts` (`documentId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `export_artifacts` (
                        `id` TEXT NOT NULL,
                        `matterId` TEXT,
                        `title` TEXT NOT NULL,
                        `format` TEXT NOT NULL,
                        `sha256Hash` TEXT NOT NULL,
                        `destinationLabel` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_export_artifacts_matterId` ON `export_artifacts` (`matterId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `passkey_credential_refs` (
                        `credentialId` TEXT NOT NULL,
                        `rpId` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `registeredAt` INTEGER NOT NULL,
                        PRIMARY KEY(`credentialId`)
                    )
                    """.trimIndent()
                )
            }
        }


        /**
         * Version 2 stored page numbers derived from chunk order, not source metadata.
         * Reset those estimated pinpoints and downgrade historical locator claims.
         * The migration preserves source passages, document hashes and matter records.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE document_chunks SET pageNumber = 0 WHERE pageNumber != 0")

                val historicalNotice =
                    "Historical page locator not validated; open the original document to confirm the pinpoint."
                db.execSQL(
                    "UPDATE chronology_events SET sourceLocator = ? WHERE sourceLocator LIKE 'Page %'",
                    arrayOf(historicalNotice)
                )
                db.execSQL(
                    "UPDATE evidence_items SET sourceLocator = ? WHERE sourceLocator LIKE 'Page %'",
                    arrayOf(historicalNotice)
                )
                db.execSQL(
                    "UPDATE admissions_denials SET sourceLocator = ? WHERE sourceLocator LIKE 'Page %'",
                    arrayOf(historicalNotice)
                )
                db.execSQL(
                    "UPDATE obligations SET sourceRef = substr(sourceRef, 1, instr(sourceRef, ' (p.') - 1) || ' (page locator unavailable; historical pinpoint requires review)' WHERE instr(sourceRef, ' (p.') > 0"
                )

                val staleMessages = mutableListOf<Triple<String, String, String>>()
                db.query(
                    "SELECT id, content, citationsJson FROM chat_messages WHERE isUser = 0 AND citationsJson IS NOT NULL AND TRIM(citationsJson) NOT IN ('', '[]')"
                ).use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow("id")
                    val contentColumn = cursor.getColumnIndexOrThrow("content")
                    val citationsColumn = cursor.getColumnIndexOrThrow("citationsJson")
                    while (cursor.moveToNext()) {
                        staleMessages += Triple(
                            cursor.getString(idColumn),
                            cursor.getString(contentColumn),
                            cursor.getString(citationsColumn)
                        )
                    }
                }

                staleMessages.forEach { (id, content, citationsJson) ->
                    val downgraded = runCatching {
                        val citations = org.json.JSONArray(citationsJson)
                        for (index in 0 until citations.length()) {
                            val citation = citations.optJSONObject(index) ?: continue
                            citation.put("pageNumber", 0)
                            val range = citation.optString("paragraphRange")
                            val rangeMatch = Regex("^paras? (\\d+)(?:-(\\d+))?$", RegexOption.IGNORE_CASE).matchEntire(range)
                            val blockRange = if (rangeMatch == null) {
                                "extracted block locator unavailable"
                            } else {
                                val start = rangeMatch.groupValues[1]
                                val end = rangeMatch.groupValues[2]
                                if (end.isBlank() || end == start) "extracted block $start"
                                else "extracted blocks $start-$end"
                            }
                            citation.put("paragraphRange", blockRange)
                            citation.put("verifiedInLocalStore", false)
                        }
                        citations.toString()
                    }.getOrElse { "[]" }

                    val warning = "Historical citation locations were estimated by an earlier version and must be rechecked against the original source."
                    val updatedContent = if (content.contains(warning)) content else content + "\n\n[" + warning + "]"
                    db.execSQL(
                        "UPDATE chat_messages SET content = ?, citationsJson = ? WHERE id = ?",
                        arrayOf(updatedContent, downgraded, id)
                    )
                }
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                createFts5SearchIndex(db, rebuildFromContentTable = true)
            }
        }

        /** Shared by production Room creation and SQLCipher instrumentation tests. */
        internal fun fts5IndexCallback(): RoomDatabase.Callback = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                createFts5SearchIndex(db, rebuildFromContentTable = false)
            }
        }

        /**
         * FTS5 uses the existing document_chunks table as its authoritative external content.
         * The originals and chunk rows are never rewritten by this operation; only the search
         * index and its synchronization triggers are replaced.
         */
        private fun createFts5SearchIndex(
            db: SupportSQLiteDatabase,
            rebuildFromContentTable: Boolean
        ) {
            val legacyTriggers = mutableListOf<String>()
            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'trigger' AND tbl_name = 'document_chunks'"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(0)
                    if (name.startsWith("room_fts_content_sync_document_chunks_fts")) {
                        legacyTriggers += name
                    }
                }
            }
            legacyTriggers.forEach { name ->
                require(Regex("^[A-Za-z0-9_]+$").matches(name)) {
                    "Unexpected legacy FTS trigger name; refusing to alter an unrecognised database object."
                }
                db.execSQL("DROP TRIGGER IF EXISTS `$name`")
            }

            db.execSQL("DROP TABLE IF EXISTS document_chunks_fts")
            db.execSQL(
                """
                CREATE VIRTUAL TABLE document_chunks_fts USING fts5(
                    headingPath,
                    content,
                    content = 'document_chunks',
                    content_rowid = 'rowid',
                    tokenize = 'unicode61'
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER document_chunks_fts_ai
                AFTER INSERT ON document_chunks BEGIN
                    INSERT INTO document_chunks_fts(rowid, headingPath, content)
                    VALUES (new.rowid, new.headingPath, new.content);
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER document_chunks_fts_ad
                AFTER DELETE ON document_chunks BEGIN
                    INSERT INTO document_chunks_fts(document_chunks_fts, rowid, headingPath, content)
                    VALUES ('delete', old.rowid, old.headingPath, old.content);
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER document_chunks_fts_au
                AFTER UPDATE ON document_chunks BEGIN
                    INSERT INTO document_chunks_fts(document_chunks_fts, rowid, headingPath, content)
                    VALUES ('delete', old.rowid, old.headingPath, old.content);
                    INSERT INTO document_chunks_fts(rowid, headingPath, content)
                    VALUES (new.rowid, new.headingPath, new.content);
                END
                """.trimIndent()
            )
            if (rebuildFromContentTable) {
                db.execSQL("INSERT INTO document_chunks_fts(document_chunks_fts) VALUES ('rebuild')")
            }
        }

        @Volatile
        private var INSTANCE: AskDubeDatabase? = null

        fun getInstance(context: Context): AskDubeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val security = VaultDatabaseSecurity.prepare(context.applicationContext)
                    val database = Room.databaseBuilder(
                        context.applicationContext,
                        AskDubeDatabase::class.java,
                        VaultDatabaseSecurity.DATABASE_NAME
                    )
                        .openHelperFactory(security.openHelperFactory)
                        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                        .addCallback(fts5IndexCallback())
                        .build()

                    try {
                        // Force the encrypted connection and Room schema validation before exposing
                        // DAOs or deleting the preserved plaintext migration backup.
                        database.openHelper.writableDatabase
                        security.commitAfterRoomOpen()
                        INSTANCE = database
                        database
                    } catch (failure: Throwable) {
                        database.close()
                        runCatching { security.rollbackAfterRoomOpenFailure() }
                            .onFailure(failure::addSuppressed)
                        throw failure
                    }
                }
            }
        }
    }
}
