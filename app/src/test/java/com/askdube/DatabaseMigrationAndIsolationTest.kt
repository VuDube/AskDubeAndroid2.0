package com.askdube

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.database.DocumentChunkEntity
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.documents.EncryptedDocumentStorage
import com.askdube.core.documents.MatterDeletionService
import com.askdube.core.prompts.SkillRegistry
import com.askdube.core.rag.CitationValidator
import com.askdube.core.rag.LocalRagEngine
import com.askdube.core.rag.VerifiedCitation
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.xmlpull.v1.XmlPullParser
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = RobolectricTestApplication::class, sdk = [35])
class DatabaseMigrationAndIsolationTest {

    private lateinit var context: Context
    private lateinit var db: AskDubeDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AskDubeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun ragRetrieval_enforcesStrictMatterIsolation() = runBlocking {
        val now = 1_700_000_000_000L
        db.matterDao().upsertMatter(
            MatterEntity(id = "matter_a", name = "State v Dlamini", reference = "CR-001", type = "CRIMINAL", createdAt = now, updatedAt = now)
        )
        db.matterDao().upsertMatter(
            MatterEntity(id = "matter_b", name = "Nkosi Construction", reference = "CV-002", type = "CIVIL", createdAt = now, updatedAt = now)
        )

        db.documentDao().upsertDocument(
            DocumentEntity(
                id = "doc_a", matterId = "matter_a", title = "Bail Statement", fileName = "bail.txt",
                mimeType = "text/plain", extension = "txt", sizeBytes = 120, sha256Hash = "a".repeat(64),
                createdAt = now, updatedAt = now
            )
        )
        db.documentDao().upsertDocument(
            DocumentEntity(
                id = "doc_b", matterId = "matter_b", title = "Lease Contract", fileName = "lease.txt",
                mimeType = "text/plain", extension = "txt", sizeBytes = 140, sha256Hash = "c".repeat(64),
                createdAt = now, updatedAt = now
            )
        )

        db.documentDao().insertChunks(
            listOf(
                DocumentChunkEntity(
                    chunkId = "ch_a", documentId = "doc_a", documentTitle = "bail.txt", matterId = "matter_a",
                    chunkIndex = 0, pageNumber = 1, paragraphStart = 1, paragraphEnd = 1, headingPath = "Sec 1",
                    content = "Secret accused confession bail prescription facts alpha",
                    sha256Hash = "a".repeat(64), ocrDerived = false, createdAt = now
                ),
                DocumentChunkEntity(
                    chunkId = "ch_b", documentId = "doc_b", documentTitle = "lease.txt", matterId = "matter_b",
                    chunkIndex = 0, pageNumber = 1, paragraphStart = 1, paragraphEnd = 1, headingPath = "Sec 1",
                    content = "Commercial rental deposit arrears prescription notice",
                    sha256Hash = "c".repeat(64), ocrDerived = false, createdAt = now
                )
            )
        )

        val rag = LocalRagEngine(db.documentDao())
        val matterBResults = rag.retrievePassages("confession prescription", "matter_b", emptySet(), 5)
        assertTrue(matterBResults.all { it.matterId == "matter_b" })
        assertFalse(matterBResults.any { it.chunkId == "ch_a" })

        val verified = rag.toVerifiedCitations(matterBResults)
        assertTrue(verified.isNotEmpty())
        assertTrue(verified.all { it.verifiedInLocalStore })

        val forged = CitationValidator.validateAgainstStore(
            listOf(
                VerifiedCitation(
                    chunkId = "non_existent", documentId = "doc_b", documentTitle = "fake.txt",
                    pageNumber = 9, paragraphRange = "para 1", quoteExcerpt = "fabricated quote",
                    sha256Prefix = "deadbeef", ocrDerived = false, verifiedInLocalStore = true
                )
            ),
            db.documentDao()
        )
        assertFalse(forged.first().verifiedInLocalStore)
    }

    @Test
    fun migration1To2_createsAllNewTablesWithoutError() {
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        AskDubeDatabase.MIGRATION_1_2.migrate(db)
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val sqlite = helper.writableDatabase
        val expectedTables = listOf(
            "document_versions", "legal_authorities", "issue_elements", "admissions_denials",
            "workflow_steps", "sync_jobs", "sync_conflicts", "export_artifacts", "passkey_credential_refs"
        )
        expectedTables.forEach { table ->
            sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table)).use { cursor ->
                assertTrue("Missing table $table after MIGRATION_1_2", cursor.moveToFirst())
            }
        }
        helper.close()
    }

    @Test
    fun migration2To3_resetsSyntheticPageNumbersAndDowngradesLegacyCitationPinpoints() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE document_chunks (chunkId TEXT PRIMARY KEY NOT NULL, pageNumber INTEGER NOT NULL, content TEXT NOT NULL, sha256Hash TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE chat_messages (id TEXT PRIMARY KEY NOT NULL, isUser INTEGER NOT NULL, content TEXT NOT NULL, citationsJson TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE chronology_events (sourceLocator TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE evidence_items (sourceLocator TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE admissions_denials (sourceLocator TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE obligations (sourceRef TEXT NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val sqlite = helper.writableDatabase
        try {
            val sourceText = "The original contractual source passage remains unchanged."
            val sourceHash = "a".repeat(64)
            sqlite.execSQL(
                "INSERT INTO document_chunks (chunkId, pageNumber, content, sha256Hash) VALUES ('chunk-1', 4, ?, ?)",
                arrayOf(sourceText, sourceHash)
            )
            val citations = org.json.JSONArray().put(
                org.json.JSONObject()
                    .put("chunkId", "chunk-1")
                    .put("documentId", "doc-1")
                    .put("documentTitle", "contract.docx")
                    .put("pageNumber", 4)
                    .put("paragraphRange", "paras 7-8")
                    .put("quoteExcerpt", sourceText)
                    .put("sha256Prefix", sourceHash.take(12))
                    .put("ocrDerived", false)
                    .put("verifiedInLocalStore", true)
            )
            sqlite.execSQL(
                "INSERT INTO chat_messages (id, isUser, content, citationsJson) VALUES ('message-1', 0, 'Historical analysis', ?)",
                arrayOf(citations.toString())
            )
            sqlite.execSQL("INSERT INTO chronology_events (sourceLocator) VALUES ('Page 4, paras 7-8')")
            sqlite.execSQL("INSERT INTO evidence_items (sourceLocator) VALUES ('Page 4, paras 7-8')")
            sqlite.execSQL("INSERT INTO admissions_denials (sourceLocator) VALUES ('Page 4, paras 7-8')")
            sqlite.execSQL("INSERT INTO obligations (sourceRef) VALUES ('contract.docx (p.4)')")

            AskDubeDatabase.MIGRATION_2_3.migrate(sqlite)

            sqlite.query("SELECT pageNumber, content, sha256Hash FROM document_chunks WHERE chunkId='chunk-1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
                assertEquals(sourceText, cursor.getString(1))
                assertEquals(sourceHash, cursor.getString(2))
            }
            sqlite.query("SELECT content, citationsJson FROM chat_messages WHERE id='message-1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.getString(0).contains("must be rechecked against the original source"))
                val migrated = org.json.JSONArray(cursor.getString(1)).getJSONObject(0)
                assertEquals(0, migrated.getInt("pageNumber"))
                assertEquals("extracted blocks 7-8", migrated.getString("paragraphRange"))
                assertFalse(migrated.getBoolean("verifiedInLocalStore"))
                assertEquals("chunk-1", migrated.getString("chunkId"))
            }

            listOf("chronology_events", "evidence_items", "admissions_denials").forEach { table ->
                sqlite.query("SELECT sourceLocator FROM " + table).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertTrue(cursor.getString(0).contains("Historical page locator not validated"))
                }
            }
            sqlite.query("SELECT sourceRef FROM obligations").use { cursor ->
                assertTrue(cursor.moveToFirst())
                val sourceRef = cursor.getString(0)
                assertTrue(sourceRef.startsWith("contract.docx"))
                assertFalse(sourceRef.contains("(p.4)"))
                assertTrue(sourceRef.contains("page locator unavailable"))
            }
        } finally {
            helper.close()
        }
    }

    @Test
    fun skillRegistry_loadsAll17SkillsFromManifestAsset() {
        val pack = SkillRegistry.loadFromAssets(context)
        assertTrue(pack.loadedFromAssets)
        assertEquals(17, pack.manifest.skills.size)
        assertTrue(pack.manifestSha256.length == 64)
        assertTrue(pack.systemPromptText.contains("Republic of South Africa"))
    }

    @Test
    fun backupRules_excludePrivateDatabaseFilesAndPreferencesFromCloudAndDeviceTransfer() {
        fun exclusions(resourceId: Int, sectioned: Boolean): Set<String> {
            val parser = context.resources.getXml(resourceId)
            val found = mutableSetOf<String>()
            var section = ""
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> {
                        if (parser.name == "cloud-backup" || parser.name == "device-transfer") {
                            section = parser.name
                        } else if (parser.name == "exclude") {
                            val domain = parser.getAttributeValue(null, "domain")
                            val path = parser.getAttributeValue(null, "path")
                            found += if (sectioned) "$section|$domain|$path" else "$domain|$path"
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "cloud-backup" || parser.name == "device-transfer") {
                            section = ""
                        }
                    }
                }
                parser.next()
            }
            parser.close()
            return found
        }

        val legacyRules = exclusions(R.xml.backup_rules, sectioned = false)
        listOf("database|.", "file|.", "sharedpref|.").forEach { assertTrue("Missing legacy backup exclusion: $it", it in legacyRules) }

        val extractionRules = exclusions(R.xml.data_extraction_rules, sectioned = true)
        listOf("cloud-backup", "device-transfer").forEach { section ->
            listOf("database", "file", "sharedpref").forEach { domain ->
                val rule = "$section|$domain|."
                assertTrue("Missing data extraction exclusion: $rule", rule in extractionRules)
            }
        }
    }


    @Test
    fun matterDeletion_enumeratesDocumentsWithoutChunksAndBeyondFormerChunkLimit() = runBlocking {
        val now = 1_700_000_000_000L
        val matterId = "matter_delete"
        db.matterDao().upsertMatter(
            MatterEntity(id = matterId, name = "Deletion Test Matter", reference = "DEL-001", type = "CIVIL", createdAt = now, updatedAt = now)
        )

        val vault = java.io.File(context.filesDir, "vault").apply { mkdirs() }
        val noChunkFile = java.io.File(vault, "obj_doc_no_chunks.akd1").apply { writeBytes(byteArrayOf(0x41, 0x4b, 0x44, 0x31)) }
        val manyChunkFile = java.io.File(vault, "obj_doc_many_chunks.akd1").apply { writeBytes(byteArrayOf(0x41, 0x4b, 0x44, 0x31)) }

        db.documentDao().upsertDocument(
            DocumentEntity(
                id = "doc_no_chunks", matterId = matterId, title = "No chunks", fileName = "none.pdf",
                mimeType = "application/pdf", extension = "pdf", sizeBytes = 4, sha256Hash = "a".repeat(64),
                localFilePath = noChunkFile.absolutePath, createdAt = now, updatedAt = now
            )
        )
        db.documentDao().upsertDocument(
            DocumentEntity(
                id = "doc_many_chunks", matterId = matterId, title = "Many chunks", fileName = "many.pdf",
                mimeType = "application/pdf", extension = "pdf", sizeBytes = 4, sha256Hash = "b".repeat(64),
                localFilePath = manyChunkFile.absolutePath, createdAt = now, updatedAt = now
            )
        )
        db.documentDao().insertChunks((0..1004).map { index ->
            DocumentChunkEntity(
                chunkId = "chunk_$index", documentId = "doc_many_chunks", documentTitle = "many.pdf",
                matterId = matterId, chunkIndex = index, pageNumber = index + 1,
                paragraphStart = 1, paragraphEnd = 1, headingPath = "", content = "test passage $index",
                sha256Hash = "c".repeat(64), ocrDerived = false, createdAt = now
            )
        })

        val outcome = MatterDeletionService(db, EncryptedDocumentStorage(context))
            .deleteMatter(matterId, "Test Practitioner")

        assertEquals(2, outcome.documentsRemoved)
        assertTrue(outcome.encryptedFileCleanupComplete)
        assertFalse(noChunkFile.exists())
        assertFalse(manyChunkFile.exists())
        assertTrue(db.matterDao().getMatterById(matterId) == null)
        assertTrue(db.documentDao().getDocumentsForMatter(matterId).isEmpty())
        assertTrue(db.documentDao().getChunksForMatter(matterId, 2000).isEmpty())
    }

}
