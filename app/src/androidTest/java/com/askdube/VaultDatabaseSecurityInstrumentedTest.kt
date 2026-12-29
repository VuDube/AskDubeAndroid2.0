package com.askdube

import android.content.Context
import android.database.sqlite.SQLiteDatabase as PlatformSQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.database.ConfidentialityClass
import com.askdube.core.database.DocumentEntity
import com.askdube.core.database.DocumentChunkEntity
import com.askdube.core.database.MatterEntity
import com.askdube.core.documents.DocumentIngestionService
import com.askdube.core.documents.EncryptedDocumentStorage
import com.askdube.core.security.KeystoreCryptoManager
import com.askdube.core.security.VaultDatabaseSecurity
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.Base64

@RunWith(AndroidJUnit4::class)
class VaultDatabaseSecurityInstrumentedTest {
    private lateinit var context: Context
    private val migrationDatabaseName = "askdube_sqlcipher_migration_test.db"
    private val tamperDatabaseName = "askdube_sqlcipher_tamper_test.db"
    private val fts5DatabaseName = "askdube_sqlcipher_fts5_test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        cleanDatabase(migrationDatabaseName)
        cleanDatabase(tamperDatabaseName)
        cleanDatabase(fts5DatabaseName)
    }

    @After
    fun tearDown() {
        cleanDatabase(migrationDatabaseName)
        cleanDatabase(tamperDatabaseName)
        cleanDatabase(fts5DatabaseName)
    }

    @Test
    fun migratesRealRoomDatabaseAndPreservesRowsUnderSqlCipher() {
        val plaintextRoom = createPlaintextRoomDatabase(migrationDatabaseName, "matter-security-test")
        plaintextRoom.close()

        val passphrase = Base64.getEncoder().encodeToString(ByteArray(32) { (it + 1).toByte() })
        VaultDatabaseSecurity.migratePlaintextDatabaseForTest(
            context = context,
            passphrase = passphrase,
            databaseName = migrationDatabaseName
        )

        val databaseFile = context.getDatabasePath(migrationDatabaseName)
        assertTrue(databaseFile.exists())
        assertFalse(hasPlaintextSqliteHeader(databaseFile))
        assertTrue(VaultDatabaseSecurity.isEncryptedDatabaseForTest(databaseFile, passphrase))

        val plaintextSqliteCannotRead = runCatching {
            PlatformSQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                PlatformSQLiteDatabase.OPEN_READONLY
            ).use { database ->
                database.rawQuery("SELECT name FROM matters", null).use { it.moveToFirst() }
            }
        }.isFailure
        assertTrue("The encrypted database must not be readable through platform SQLite.", plaintextSqliteCannotRead)

        val encryptedRoom = Room.databaseBuilder(
            context,
            AskDubeDatabase::class.java,
            migrationDatabaseName
        )
            .openHelperFactory(SupportOpenHelperFactory(passphrase.toByteArray(Charsets.UTF_8)))
            .allowMainThreadQueries()
            .build()

        try {
            val cursor = encryptedRoom.openHelper.writableDatabase.query(
                "SELECT name FROM matters WHERE id = 'matter-security-test'"
            )
            cursor.use {
                assertTrue(it.moveToFirst())
                assertTrue(it.getString(0) == "Confidential Matter")
            }
        } finally {
            encryptedRoom.close()
        }

        val wrongPassphrase = Base64.getEncoder().encodeToString(ByteArray(32) { (it + 2).toByte() })
        assertFalse(
            "A wrong passphrase must not authenticate the encrypted database.",
            VaultDatabaseSecurity.isEncryptedDatabaseForTest(databaseFile, wrongPassphrase)
        )
    }

    @Test
    fun rejectsTamperedEncryptedDatabasePages() {
        val plaintextRoom = createPlaintextRoomDatabase(tamperDatabaseName, "matter-tamper-test")
        plaintextRoom.close()

        val passphrase = Base64.getEncoder().encodeToString(ByteArray(32) { (it + 3).toByte() })
        VaultDatabaseSecurity.migratePlaintextDatabaseForTest(
            context = context,
            passphrase = passphrase,
            databaseName = tamperDatabaseName
        )
        val encryptedFile = context.getDatabasePath(tamperDatabaseName)
        assertTrue(VaultDatabaseSecurity.isEncryptedDatabaseForTest(encryptedFile, passphrase))

        val corruptedFile = File(context.cacheDir, "tampered-askdube.db")
        encryptedFile.copyTo(corruptedFile, overwrite = true)
        RandomAccessFile(corruptedFile, "rw").use { file ->
            file.seek(100L)
            val original = file.read()
            file.seek(100L)
            file.write(original xor 0x7F)
            file.fd.sync()
        }
        assertFalse(VaultDatabaseSecurity.isEncryptedDatabaseForTest(corruptedFile, passphrase))
        corruptedFile.delete()
    }

    @Test
    fun freshProductionRoomDatabaseCreatesAndUsesFts5DirectlyUnderSqlCipher() {
        val passphrase = ByteArray(32) { (it + 7).toByte() }
        var encryptedRoom: AskDubeDatabase? = null
        try {
            // This is a genuinely new database: Room's production onCreate callback must
            // create document_chunks_fts as FTS5 through SQLCipher, not via plaintext SQLite.
            encryptedRoom = Room.databaseBuilder(
                context,
                AskDubeDatabase::class.java,
                fts5DatabaseName
            )
                .openHelperFactory(SupportOpenHelperFactory(passphrase.copyOf()))
                .addCallback(AskDubeDatabase.fts5IndexCallback())
                .allowMainThreadQueries()
                .build()

            val sql = encryptedRoom.openHelper.writableDatabase
            val ftsSql = sql.query(
                "SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'document_chunks_fts'"
            ).use { cursor ->
                assertTrue("Fresh production database must create its FTS search table.", cursor.moveToFirst())
                cursor.getString(0)
            }
            assertTrue("Fresh production search table must use FTS5.", ftsSql.contains("fts5", ignoreCase = true))
            assertTrue(
                "FTS5 must use document_chunks as external content.",
                Regex("content\\s*=\\s*'document_chunks'", RegexOption.IGNORE_CASE).containsMatchIn(ftsSql)
            )

            val document = DocumentEntity(
                id = "fts5-doc",
                matterId = null,
                title = "FTS5 integration test",
                fileName = "fts5.txt",
                mimeType = "text/plain",
                extension = "txt",
                sizeBytes = 64L,
                sha256Hash = "a".repeat(64),
                createdAt = 1L,
                updatedAt = 1L
            )
            val chunk = DocumentChunkEntity(
                chunkId = "fts5-doc-chunk",
                documentId = document.id,
                documentTitle = document.title,
                matterId = null,
                chunkIndex = 0,
                pageNumber = 1,
                paragraphStart = 1,
                paragraphEnd = 1,
                headingPath = "Evidence",
                content = "Privileged original contract passage",
                sha256Hash = document.sha256Hash,
                ocrDerived = false,
                createdAt = 1L
            )
            runBlocking {
                encryptedRoom.documentDao().upsertDocument(document)
                encryptedRoom.documentDao().insertChunks(listOf(chunk))
                val firstSearch = encryptedRoom.documentDao().searchChunksFts("privileged", null, 10)
                assertEquals(1, firstSearch.size)
                assertEquals("fts5-doc-chunk", firstSearch.single().chunkId)
            }

            sql.execSQL(
                "UPDATE document_chunks SET headingPath = ?, content = ? WHERE chunkId = ?",
                arrayOf("Updated Evidence", "Updated witness statement", "fts5-doc-chunk")
            )
            runBlocking {
                assertTrue(
                    "FTS5 update trigger must remove old terms.",
                    encryptedRoom.documentDao().searchChunksFts("privileged", null, 10).isEmpty()
                )
                assertEquals(
                    "fts5-doc-chunk",
                    encryptedRoom.documentDao().searchChunksFts("witness", null, 10).single().chunkId
                )
                encryptedRoom.documentDao().deleteChunksForDocument("fts5-doc")
                assertTrue(
                    "FTS5 deletion trigger must remove indexed text.",
                    encryptedRoom.documentDao().searchChunksFts("witness", null, 10).isEmpty()
                )
                encryptedRoom.documentDao().insertChunks(
                    listOf(
                        chunk.copy(
                            chunkId = "fts5-reopen-chunk",
                            content = "Persistent FTS5 reopen witness passage"
                        )
                    )
                )
                assertEquals(
                    "fts5-reopen-chunk",
                    encryptedRoom.documentDao().searchChunksFts("persistent", null, 10).single().chunkId
                )
            }

            encryptedRoom.close()
            encryptedRoom = null
            val databaseFile = context.getDatabasePath(fts5DatabaseName)
            assertFalse(
                "A freshly created SQLCipher FTS5 database must not have a plaintext SQLite header.",
                databaseFile.readBytes().take(16).toByteArray()
                    .contentEquals("SQLite format 3\\u0000".toByteArray(Charsets.US_ASCII))
            )

            encryptedRoom = Room.databaseBuilder(
                context,
                AskDubeDatabase::class.java,
                fts5DatabaseName
            )
                .openHelperFactory(SupportOpenHelperFactory(passphrase.copyOf()))
                .allowMainThreadQueries()
                .build()
            val reopenedDatabase = requireNotNull(encryptedRoom)
            runBlocking {
                val reopened = reopenedDatabase.documentDao().searchChunksFts("persistent", null, 10)
                assertEquals("fts5-reopen-chunk", reopened.single().chunkId)
            }
        } finally {
            encryptedRoom?.close()
            passphrase.fill(0)
        }
    }

    @Test
    fun encryptsDocumentOriginalsAndAuthenticatesTemporaryDecryption() = runBlocking {
        val status = KeystoreCryptoManager.ensureMasterKey()
        assertTrue("Android Keystore master key must be available for vault objects.", status.keystoreAvailable && status.masterKeyExists)

        val storage = EncryptedDocumentStorage(context)
        val documentId = "document-encryption-test"
        val encryptedFile = storage.encryptedObjectFile(documentId)
        val plaintext = "Confidential South African legal document — must never remain in the persistent vault.".toByteArray(Charsets.UTF_8)
        val expectedHash = KeystoreCryptoManager.sha256(plaintext)
        var temporaryFile: File? = null

        try {
            ByteArrayInputStream(plaintext).use { input ->
                storage.encryptStream(input, encryptedFile)
            }
            assertTrue(encryptedFile.isFile)
            assertFalse(
                "Persistent AKD1 object must not contain the original plaintext.",
                String(encryptedFile.readBytes(), Charsets.ISO_8859_1).contains(String(plaintext, Charsets.UTF_8))
            )
            assertTrue(storage.verifyPlaintextSha256(encryptedFile, expectedHash))

            temporaryFile = storage.decryptToTemporaryFile(encryptedFile, "txt")
            assertTrue(temporaryFile!!.isFile)
            assertTrue(temporaryFile!!.readBytes().contentEquals(plaintext))
        } finally {
            temporaryFile?.delete()
            encryptedFile.delete()
            storage.cleanupStagingFiles()
            plaintext.fill(0)
        }
    }

    @Test
    fun pastedTextImportPersistsOnlyEncryptedOriginalAndVerifiesHash() = runBlocking {
        val keystore = KeystoreCryptoManager.ensureMasterKey()
        assertTrue(keystore.keystoreAvailable && keystore.masterKeyExists)

        val database = Room.inMemoryDatabaseBuilder(context, AskDubeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        var original: File? = null
        try {
            val service = DocumentIngestionService(
                context,
                database
            )
            val imported = service.importPastedText(
                title = "Confidential import test",
                rawText = "Privileged legal text that must be encrypted before it is persisted.",
                matterId = null,
                confidentiality = ConfidentialityClass.PRIVILEGED,
                pinOffline = true
            ).getOrThrow()

            original = File(imported.document.localFilePath)
            assertTrue(original!!.isFile)
            assertTrue(original!!.name.endsWith(".akd1", ignoreCase = true))
            assertTrue(
                String(original!!.readBytes(), Charsets.ISO_8859_1)
                    .contains("Privileged legal text that must be encrypted before it is persisted.")
                    .not()
            )
            val verified = service.verifyIntegrity(imported.document)
            assertTrue(verified.second, verified.first)
            assertTrue(EncryptedDocumentStorage(context).verifyPlaintextSha256(original!!, imported.document.sha256Hash))
        } finally {
            original?.delete()
            database.close()
        }
    }

    private fun createPlaintextRoomDatabase(databaseName: String, matterId: String): AskDubeDatabase {
        val database = Room.databaseBuilder(
            context,
            AskDubeDatabase::class.java,
            databaseName
        ).allowMainThreadQueries().build()

        runBlocking {
            database.matterDao().upsertMatter(
                MatterEntity(
                    id = matterId,
                    name = "Confidential Matter",
                    reference = "SEC-001",
                    type = "CIVIL",
                    createdAt = 1_700_000_000_000L,
                    updatedAt = 1_700_000_000_000L
                )
            )
        }
        return database
    }

    private fun hasPlaintextSqliteHeader(file: File): Boolean {
        val expected = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        val actual = ByteArray(expected.size)
        file.inputStream().use { input ->
            var offset = 0
            while (offset < actual.size) {
                val count = input.read(actual, offset, actual.size - offset)
                if (count < 0) return false
                offset += count
            }
        }
        return actual.contentEquals(expected)
    }

    private fun cleanDatabase(databaseName: String) {
        val file = context.getDatabasePath(databaseName)
        context.deleteDatabase(databaseName)
        listOf(
            file,
            File(file.parentFile, "$databaseName.plaintext-migration-backup"),
            File(file.parentFile, "$databaseName.encrypted-migration.tmp"),
            File(file.absolutePath + "-wal"),
            File(file.absolutePath + "-shm"),
            File(file.absolutePath + "-journal")
        ).forEach { it.delete() }
    }
}
