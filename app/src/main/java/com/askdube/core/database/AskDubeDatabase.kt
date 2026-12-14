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
        DocumentChunkFtsEntity::class,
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
    version = 2,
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
                        .addMigrations(MIGRATION_1_2)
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
