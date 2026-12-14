package com.askdube

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.askdube.core.database.AskDubeDatabase
import com.askdube.core.database.MatterEntity
import com.askdube.core.security.VaultDatabaseSecurity
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.RandomAccessFile
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(application = VaultDatabaseTestApplication::class, sdk = [35])
class VaultDatabaseSecurityTest {
    private lateinit var context: Context
    private lateinit var databaseFile: File
    private lateinit var backupFile: File
    private lateinit var temporaryFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        databaseFile = context.getDatabasePath(VaultDatabaseSecurity.DATABASE_NAME)
        backupFile = File(databaseFile.parentFile, "${VaultDatabaseSecurity.DATABASE_NAME}.plaintext-migration-backup")
        temporaryFile = File(databaseFile.parentFile, "${VaultDatabaseSecurity.DATABASE_NAME}.encrypted-migration.tmp")
        removeDatabaseFiles()
    }

    @After
    fun tearDown() {
        removeDatabaseFiles()
    }

    @Test
    fun migratesRealRoomDatabaseAndPreservesRowsUnderSqlCipher() {
        val plaintextRoom = Room.databaseBuilder(
            context,
            AskDubeDatabase::class.java,
            VaultDatabaseSecurity.DATABASE_NAME
        ).allowMainThreadQueries().build()

        runBlocking { plaintextRoom.matterDao().upsertMatter(
            MatterEntity(
                id = "matter-security-test",
                name = "Confidential Matter",
                reference = "SEC-001",
                type = "CIVIL",
                createdAt = 1_700_000_000_000L,
                updatedAt = 1_700_000_000_000L
            )
        ) }
        plaintextRoom.close()

        val passphrase = Base64.getEncoder().encodeToString(ByteArray(32) { (it + 1).toByte() })
        VaultDatabaseSecurity.migratePlaintextDatabaseForTest(context, passphrase)

        assertTrue(databaseFile.exists())
        assertFalse(hasPlaintextSqliteHeader(databaseFile))
        assertTrue(VaultDatabaseSecurity.isEncryptedDatabaseForTest(databaseFile, passphrase))
        assertTrue("The plaintext recovery copy must remain until Room validates the encrypted database.", backupFile.exists())

        val encryptedRoom = Room.databaseBuilder(
            context,
            AskDubeDatabase::class.java,
            VaultDatabaseSecurity.DATABASE_NAME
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

        assertFalse("The wrong passphrase must not authenticate the encrypted database.",
            VaultDatabaseSecurity.isEncryptedDatabaseForTest(
                databaseFile,
                Base64.getEncoder().encodeToString(ByteArray(32) { (it + 2).toByte() })
            )
        )
    }

    @Test
    fun rejectsTamperedEncryptedDatabasePages() {
        val plaintextRoom = Room.databaseBuilder(
            context,
            AskDubeDatabase::class.java,
            VaultDatabaseSecurity.DATABASE_NAME
        ).allowMainThreadQueries().build()
        runBlocking { plaintextRoom.matterDao().upsertMatter(
            MatterEntity(
                id = "tamper-test",
                name = "Tamper Matter",
                reference = "TAMPER-1",
                type = "CIVIL",
                createdAt = 1L,
                updatedAt = 1L
            )
        ) }
        plaintextRoom.close()

        val passphrase = Base64.getEncoder().encodeToString(ByteArray(32) { (it + 3).toByte() })
        VaultDatabaseSecurity.migratePlaintextDatabaseForTest(context, passphrase)
        assertTrue(VaultDatabaseSecurity.isEncryptedDatabaseForTest(databaseFile, passphrase))

        val corruptedFile = File(databaseFile.parentFile, "tampered-askdube.db")
        databaseFile.copyTo(corruptedFile, overwrite = true)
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

    private fun removeDatabaseFiles() {
        listOf(databaseFile, backupFile, temporaryFile).forEach { it.delete() }
        listOf("-wal", "-shm", "-journal").forEach { File(databaseFile.absolutePath + it).delete() }
    }
}

class VaultDatabaseTestApplication : Application()
