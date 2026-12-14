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
                mimeType = "text/plain", extension = "txt", sizeBytes = 120, sha256Hash = "aaaa1111bbbb2222",
                createdAt = now, updatedAt = now
            )
        )
        db.documentDao().upsertDocument(
            DocumentEntity(
                id = "doc_b", matterId = "matter_b", title = "Lease Contract", fileName = "lease.txt",
                mimeType = "text/plain", extension = "txt", sizeBytes = 140, sha256Hash = "cccc3333dddd4444",
                createdAt = now, updatedAt = now
            )
        )

        db.documentDao().insertChunks(
            listOf(
                DocumentChunkEntity(
                    chunkId = "ch_a", documentId = "doc_a", documentTitle = "bail.txt", matterId = "matter_a",
                    chunkIndex = 0, pageNumber = 1, paragraphStart = 1, paragraphEnd = 1, headingPath = "Sec 1",
                    content = "Secret accused confession bail prescription facts alpha",
                    sha256Hash = "aaaa1111bbbb2222", ocrDerived = false, createdAt = now
                ),
                DocumentChunkEntity(
                    chunkId = "ch_b", documentId = "doc_b", documentTitle = "lease.txt", matterId = "matter_b",
                    chunkIndex = 0, pageNumber = 1, paragraphStart = 1, paragraphEnd = 1, headingPath = "Sec 1",
                    content = "Commercial rental deposit arrears prescription notice",
                    sha256Hash = "cccc3333dddd4444", ocrDerived = false, createdAt = now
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
    fun skillRegistry_loadsAll17SkillsFromManifestAsset() {
        val pack = SkillRegistry.loadFromAssets(context)
        assertTrue(pack.loadedFromAssets)
        assertEquals(17, pack.manifest.skills.size)
        assertTrue(pack.manifestSha256.length == 64)
        assertTrue(pack.systemPromptText.contains("Republic of South Africa"))
    }
}
