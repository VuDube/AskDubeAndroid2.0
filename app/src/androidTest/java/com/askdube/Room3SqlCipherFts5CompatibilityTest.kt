package com.askdube

import android.content.Context
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Fts5
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.askdube.core.database.AskDubeDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import net.zetetic.database.sqlcipher.driver.SQLCipherDriver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Isolated compatibility proof: Room 3 @Fts5 using SQLCipher's SQLiteDriver.
 *
 * This is intentionally separate from AskDubeDatabase (Room 2). It does not
 * migrate or replace the production database. Production migration is blocked
 * until this proof and the data-preservation migration tests pass.
 */
@Fts5
@Entity(tableName = "room3_fts5_probe")
data class Room3Fts5ProbeEntity(
    @PrimaryKey
    val rowid: Long,
    val content: String
)

@Dao
interface Room3Fts5ProbeDao {
    @Insert
    suspend fun insert(entity: Room3Fts5ProbeEntity)

    @Query("SELECT rowid, content FROM room3_fts5_probe WHERE room3_fts5_probe MATCH :query")
    suspend fun search(query: String): List<Room3Fts5ProbeEntity>
}

@Database(
    entities = [Room3Fts5ProbeEntity::class],
    version = 1,
    exportSchema = false
)
abstract class Room3Fts5ProofDatabase : RoomDatabase() {
    abstract fun probeDao(): Room3Fts5ProbeDao
}

@RunWith(AndroidJUnit4::class)
class Room3SqlCipherFts5CompatibilityTest {

    @Test
    fun productionRoom2Migration3To4ConvertsExternalFts4ToSqlCipherFts5AndKeepsTriggers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "askdube_room2_fts5_migration.db"
        context.deleteDatabase(databaseName)
        val databaseFile = context.getDatabasePath(databaseName)
        val passphrase = ByteArray(32) { (it + 73).toByte() }
        System.loadLibrary("sqlcipher")

        fun openHelper(version: Int): SupportSQLiteOpenHelper {
            val factory = SupportOpenHelperFactory(passphrase.copyOf())
            return factory.create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(databaseName)
                    .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                """
                                CREATE TABLE document_chunks (
                                    rowid INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                    chunkId TEXT NOT NULL,
                                    headingPath TEXT NOT NULL,
                                    content TEXT NOT NULL,
                                    matterId TEXT,
                                    chunkIndex INTEGER NOT NULL
                                )
                                """.trimIndent()
                            )
                            db.execSQL(
                                "CREATE VIRTUAL TABLE document_chunks_fts USING fts4(headingPath, content, content='document_chunks')"
                            )
                            db.execSQL(
                                "INSERT INTO document_chunks (rowid, chunkId, headingPath, content, matterId, chunkIndex) " +
                                    "VALUES (1, 'chunk-1', 'Confidential Evidence', 'Privileged contract passage alpha', 'matter-a', 0)"
                            )
                            db.execSQL("INSERT INTO document_chunks_fts(document_chunks_fts) VALUES ('rebuild')")
                            // Mirror the four trigger statements emitted by Room's @Fts4
                            // external-content entity. Migration must remove every one before
                            // replacing FTS4, otherwise UPDATE/DELETE would target FTS4's docid.
                            db.execSQL(
                                """
                                CREATE TRIGGER room_fts_content_sync_document_chunks_fts_BEFORE_UPDATE
                                BEFORE UPDATE ON document_chunks BEGIN
                                    DELETE FROM document_chunks_fts WHERE docid = OLD.rowid;
                                END
                                """.trimIndent()
                            )
                            db.execSQL(
                                """
                                CREATE TRIGGER room_fts_content_sync_document_chunks_fts_BEFORE_DELETE
                                BEFORE DELETE ON document_chunks BEGIN
                                    DELETE FROM document_chunks_fts WHERE docid = OLD.rowid;
                                END
                                """.trimIndent()
                            )
                            db.execSQL(
                                """
                                CREATE TRIGGER room_fts_content_sync_document_chunks_fts_AFTER_UPDATE
                                AFTER UPDATE ON document_chunks BEGIN
                                    INSERT INTO document_chunks_fts(docid, headingPath, content)
                                    VALUES (NEW.rowid, NEW.headingPath, NEW.content);
                                END
                                """.trimIndent()
                            )
                            db.execSQL(
                                """
                                CREATE TRIGGER room_fts_content_sync_document_chunks_fts_AFTER_INSERT
                                AFTER INSERT ON document_chunks BEGIN
                                    INSERT INTO document_chunks_fts(docid, headingPath, content)
                                    VALUES (NEW.rowid, NEW.headingPath, NEW.content);
                                END
                                """.trimIndent()
                            )
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    })
                    .build()
            )
        }

        fun containsMatch(db: SupportSQLiteDatabase, expression: String): Boolean =
            db.query(
                "SELECT rowid FROM document_chunks_fts WHERE document_chunks_fts MATCH ?",
                arrayOf(expression)
            ).use { it.moveToFirst() }

        var helper: SupportSQLiteOpenHelper? = null
        try {
            helper = openHelper(3)
            val sqlite = helper.writableDatabase
            assertTrue("The version 3 FTS4 fixture should contain the original text.", containsMatch(sqlite, "privileged"))
            AskDubeDatabase.MIGRATION_3_4.migrate(sqlite)

            val oldRoomTriggerCount = sqlite.query(
                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'trigger' AND name LIKE 'room_fts_content_sync_document_chunks_fts%'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getInt(0)
            }
            assertEquals("All four Room FTS4 sync triggers must be removed before FTS5 goes live.", 0, oldRoomTriggerCount)

            val newFtsSql = sqlite.query(
                "SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'document_chunks_fts'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            }
            assertTrue("Migration must replace FTS4 with FTS5.", newFtsSql.contains("fts5", ignoreCase = true))
            assertTrue(
                "Migration must keep external content linked to the authoritative chunks table.",
                Regex("content\\s*=\\s*'document_chunks'", RegexOption.IGNORE_CASE).containsMatchIn(newFtsSql)
            )

            assertTrue("Migration rebuild must preserve searchable rows.", containsMatch(sqlite, "privileged"))
            sqlite.execSQL(
                "UPDATE document_chunks SET headingPath = ?, content = ? WHERE rowid = 1",
                arrayOf("Updated Heading", "New confidential witness statement beta")
            )
            assertFalse("The FTS5 update trigger must remove the stale passage.", containsMatch(sqlite, "privileged"))
            assertTrue("The FTS5 update trigger must index new content.", containsMatch(sqlite, "witness"))

            sqlite.execSQL(
                "INSERT INTO document_chunks (chunkId, headingPath, content, matterId, chunkIndex) " +
                    "VALUES ('chunk-2', 'New Evidence', 'New forensic chronology gamma', 'matter-a', 1)"
            )
            assertTrue("The FTS5 insert trigger must index newly added chunks.", containsMatch(sqlite, "chronology"))

            sqlite.execSQL("DELETE FROM document_chunks WHERE rowid = 1")
            assertFalse("The FTS5 delete trigger must remove deleted chunk text.", containsMatch(sqlite, "witness"))
            assertTrue("Deleting one chunk must not remove another chunk.", containsMatch(sqlite, "chronology"))

            sqlite.execSQL("PRAGMA user_version = 4")
            helper.close()
            helper = null

            assertFalse(
                "Production SQLCipher SupportOpenHelper must not leave a plaintext SQLite header.",
                databaseFile.readBytes().take(16).toByteArray()
                    .contentEquals("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII))
            )

            helper = openHelper(4)
            assertTrue("FTS5 data and triggers must survive encrypted close/reopen.", containsMatch(helper.writableDatabase, "chronology"))
        } finally {
            helper?.close()
            passphrase.fill(0)
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun room3Fts5WorksInsideAnEncryptedSqlCipherDatabaseAndAfterReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "room3_sqlcipher_fts5_compatibility.db"
        context.deleteDatabase(databaseName)
        val databaseFile = context.getDatabasePath(databaseName)
        val passphrase = ByteArray(32) { (it + 41).toByte() }
        System.loadLibrary("sqlcipher")

        fun openDatabase(): Room3Fts5ProofDatabase {
            val driver = SQLCipherDriver(passphrase.copyOf(), null, null)
            return Room.databaseBuilder(
                context,
                Room3Fts5ProofDatabase::class.java,
                databaseFile.absolutePath
            )
                .setDriver(driver)
                .build()
        }

        var database: Room3Fts5ProofDatabase? = null
        try {
            database = openDatabase()
            database.probeDao().insert(
                Room3Fts5ProbeEntity(
                    rowid = 1L,
                    content = "Confidential South African legal authority and privileged matter evidence"
                )
            )
            val firstSearch = database.probeDao().search("privileged")
            assertEquals(1, firstSearch.size)
            assertEquals(1L, firstSearch.single().rowid)

            database.close()
            database = null

            assertFalse(
                "Room 3 + SQLCipher must not leave a plaintext SQLite database header.",
                databaseFile.readBytes().take(16).toByteArray()
                    .contentEquals("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII))
            )

            database = openDatabase()
            val reopenedSearch = database.probeDao().search("authority")
            assertEquals(1, reopenedSearch.size)
            assertEquals(1L, reopenedSearch.single().rowid)
        } finally {
            database?.close()
            passphrase.fill(0)
            context.deleteDatabase(databaseName)
        }
    }
}
