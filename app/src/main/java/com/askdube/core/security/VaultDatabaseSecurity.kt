package com.askdube.core.security

import android.content.Context
import android.database.sqlite.SQLiteDatabase as PlatformSQLiteDatabase
import android.util.Base64
import androidx.sqlite.db.SupportSQLiteOpenHelper
import net.zetetic.database.sqlcipher.SQLiteDatabase as CipherSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Owns the SQLCipher key lifecycle and the recoverable plaintext-to-encrypted Room migration.
 *
 * The database passphrase is random (not user-derived) and is wrapped by Android Keystore.
 * If the wrapped key cannot be recovered, this class fails closed rather than creating a new
 * key and making existing encrypted data appear to be an empty workspace.
 */
class VaultDatabaseSecurity private constructor(
    val openHelperFactory: SupportSQLiteOpenHelper.Factory,
    private val databaseFile: File,
    private val plaintextBackup: File,
    private val encryptedTemporaryFile: File
) {
    fun commitAfterRoomOpen() {
        if (plaintextBackup.exists()) {
            check(plaintextBackup.delete()) {
                "The plaintext database migration backup could not be removed. AskDube will not continue with an unsecured database copy."
            }
        }
        if (encryptedTemporaryFile.exists()) {
            check(encryptedTemporaryFile.delete()) {
                "The temporary encrypted database file could not be removed."
            }
        }
    }

    fun rollbackAfterRoomOpenFailure() {
        restorePlaintextBackup(databaseFile, plaintextBackup, encryptedTemporaryFile)
    }

    companion object {
        const val DATABASE_NAME = "askdube_workspace.db"
        private const val PREFERENCES_NAME = "askdube_vault_database_key"
        private const val WRAPPED_KEY_NAME = "wrapped_database_passphrase_v1"
        private const val KEY_BYTES = 32

        fun prepare(context: Context): VaultDatabaseSecurity {
            System.loadLibrary("sqlcipher")
            val appContext = context.applicationContext
            val databaseFile = appContext.getDatabasePath(DATABASE_NAME)
            check(databaseFile.parentFile?.exists() == true || databaseFile.parentFile?.mkdirs() == true) {
                "Unable to prepare the private database directory."
            }
            val plaintextBackup = File(databaseFile.parentFile, "$DATABASE_NAME.plaintext-migration-backup")
            val encryptedTemporaryFile = File(databaseFile.parentFile, "$DATABASE_NAME.encrypted-migration.tmp")
            val passphrase = getOrCreateDatabasePassphrase(appContext, databaseFile, plaintextBackup)
            ensureEncryptedDatabase(databaseFile, plaintextBackup, encryptedTemporaryFile, passphrase)
            return VaultDatabaseSecurity(
                openHelperFactory = SupportOpenHelperFactory(passphrase.toByteArray(Charsets.UTF_8)),
                databaseFile = databaseFile,
                plaintextBackup = plaintextBackup,
                encryptedTemporaryFile = encryptedTemporaryFile
            )
        }

        private fun getOrCreateDatabasePassphrase(
            context: Context,
            databaseFile: File,
            plaintextBackup: File
        ): String {
            val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            val wrappedPassphrase = preferences.getString(WRAPPED_KEY_NAME, null)
            if (wrappedPassphrase != null) {
                val passphrase = KeystoreCryptoManager.decryptString(wrappedPassphrase).getOrThrow()
                val decoded = Base64.decode(passphrase, Base64.NO_WRAP)
                check(decoded.size == KEY_BYTES) { "Stored database key has an invalid length." }
                decoded.fill(0)
                return passphrase
            }

            val existingDatabase = when {
                databaseFile.exists() -> databaseFile
                plaintextBackup.exists() -> plaintextBackup
                else -> null
            }
            if (existingDatabase != null && !isPlainSqliteDatabase(existingDatabase)) {
                error("An encrypted AskDube database exists but its protected key record is missing. Refusing to replace the key or create an empty workspace.")
            }

            val randomKey = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
            val passphrase = try {
                Base64.encodeToString(randomKey, Base64.NO_WRAP)
            } finally {
                randomKey.fill(0)
            }
            val wrapped = KeystoreCryptoManager.encryptString(passphrase).getOrThrow()
            check(preferences.edit().putString(WRAPPED_KEY_NAME, wrapped).commit()) {
                "Unable to persist the Android Keystore-wrapped database key."
            }
            return passphrase
        }

        private fun ensureEncryptedDatabase(
            databaseFile: File,
            plaintextBackup: File,
            encryptedTemporaryFile: File,
            passphrase: String
        ) {
            if (databaseFile.exists() && isEncryptedDatabase(databaseFile, passphrase)) {
                return
            }

            if (encryptedTemporaryFile.exists() && isEncryptedDatabase(encryptedTemporaryFile, passphrase)) {
                if (databaseFile.exists()) {
                    if (isPlainSqliteDatabase(databaseFile)) {
                        if (!plaintextBackup.exists()) copyFile(databaseFile, plaintextBackup)
                        else check(sha256(databaseFile) == sha256(plaintextBackup)) {
                            "Two different plaintext database candidates were found. Both have been preserved for recovery."
                        }
                    } else if (!plaintextBackup.exists() || !isPlainSqliteDatabase(plaintextBackup)) {
                        error("Database recovery candidates are inconsistent. No database file was overwritten.")
                    }
                    check(databaseFile.delete()) { "Unable to replace the plaintext database with its verified encrypted copy." }
                } else {
                    check(plaintextBackup.exists() && isPlainSqliteDatabase(plaintextBackup)) {
                        "The encrypted temporary database has no matching plaintext recovery copy."
                    }
                }
                check(encryptedTemporaryFile.renameTo(databaseFile)) {
                    "Unable to promote the verified encrypted database file."
                }
                return
            }

            if (encryptedTemporaryFile.exists()) {
                check(encryptedTemporaryFile.delete()) { "Unable to remove an incomplete encrypted migration file." }
            }

            if (!databaseFile.exists() && !plaintextBackup.exists()) {
                return
            }

            val source = when {
                databaseFile.exists() && isPlainSqliteDatabase(databaseFile) -> databaseFile
                !databaseFile.exists() && plaintextBackup.exists() && isPlainSqliteDatabase(plaintextBackup) -> plaintextBackup
                databaseFile.exists() && plaintextBackup.exists() && isPlainSqliteDatabase(plaintextBackup) -> {
                    check(databaseFile.delete()) { "Unable to remove an invalid database before restoring the verified plaintext backup." }
                    check(plaintextBackup.renameTo(databaseFile)) { "Unable to restore the preserved plaintext database." }
                    databaseFile
                }
                else -> error("The existing database is neither a verified SQLCipher database nor a recognised plaintext SQLite database. No data was overwritten.")
            }

            if (source == databaseFile) {
                checkpointPlaintextDatabase(databaseFile)
                if (!plaintextBackup.exists()) {
                    copyFile(databaseFile, plaintextBackup)
                } else {
                    check(sha256(databaseFile) == sha256(plaintextBackup)) {
                        "The plaintext database differs from its preserved migration backup. No data was overwritten."
                    }
                }
            }

            exportPlaintextToEncrypted(plaintextBackup, encryptedTemporaryFile, passphrase)
            check(isEncryptedDatabase(encryptedTemporaryFile, passphrase)) {
                "SQLCipher migration verification failed. The original database has been preserved."
            }

            check(databaseFile.delete()) { "Unable to replace the plaintext database after encryption verification." }
            if (!encryptedTemporaryFile.renameTo(databaseFile)) {
                if (!databaseFile.exists()) {
                    plaintextBackup.copyTo(databaseFile, overwrite = true)
                }
                error("Unable to promote the encrypted database. The original plaintext database was preserved for recovery.")
            }
        }

        private fun checkpointPlaintextDatabase(file: File) {
            val database = PlatformSQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                PlatformSQLiteDatabase.OPEN_READWRITE
            )
            try {
                database.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                    if (cursor.moveToFirst()) {
                        check(cursor.getInt(0) == 0) { "The database is busy and could not be checkpointed safely." }
                    }
                }
                database.rawQuery("PRAGMA journal_mode=DELETE", null).use { cursor ->
                    check(cursor.moveToFirst()) { "Unable to switch the plaintext database to rollback-journal mode." }
                }
            } finally {
                database.close()
            }
            deleteSidecars(file)
        }

        private fun exportPlaintextToEncrypted(source: File, destination: File, passphrase: String) {
            check(source.exists() && isPlainSqliteDatabase(source)) { "Plaintext SQLite source is missing or invalid." }
            val destinationDirectory = destination.parentFile
            check(destinationDirectory != null && (destinationDirectory.isDirectory || destinationDirectory.mkdirs())) {
                "Unable to prepare the private SQLCipher migration directory."
            }
            if (destination.exists()) check(destination.delete()) { "Unable to clear the temporary migration destination." }
            // SQLCipher's Android VFS must be able to open the ATTACH target. Creating the
            // empty file first makes directory/permission failures explicit before ATTACH,
            // while SQLCipher still initializes and encrypts the database contents itself.
            check(destination.createNewFile()) {
                "Unable to create the private temporary SQLCipher migration file."
            }

            val sourceDatabase = CipherSQLiteDatabase.openDatabase(
                source.absolutePath,
                null,
                CipherSQLiteDatabase.OPEN_READWRITE
            )
            try {
                val userVersion = sourceDatabase.rawQuery("PRAGMA user_version", null).use { cursor ->
                    check(cursor.moveToFirst()) { "Unable to read source database version." }
                    cursor.getInt(0)
                }
                val applicationId = sourceDatabase.rawQuery("PRAGMA application_id", null).use { cursor ->
                    check(cursor.moveToFirst()) { "Unable to read source database application ID." }
                    cursor.getInt(0)
                }
                val safePath = destination.absolutePath.replace("'", "''")
                sourceDatabase.execSQL(
                    "ATTACH DATABASE '$safePath' AS encrypted KEY '$passphrase'"
                )
                try {
                    sourceDatabase.rawQuery("SELECT sqlcipher_export('encrypted')", null).use { cursor ->
                        check(cursor.moveToFirst()) { "SQLCipher did not complete the database export." }
                    }
                    sourceDatabase.execSQL("PRAGMA encrypted.user_version = $userVersion")
                    sourceDatabase.execSQL("PRAGMA encrypted.application_id = $applicationId")
                } finally {
                    sourceDatabase.execSQL("DETACH DATABASE encrypted")
                }
            } finally {
                sourceDatabase.close()
            }
            syncFile(destination)
        }

        private fun isEncryptedDatabase(file: File, passphrase: String): Boolean {
            if (!file.exists() || file.length() < 1024 || isPlainSqliteDatabase(file)) return false
            return runCatching {
                val database = CipherSQLiteDatabase.openDatabase(
                    file.absolutePath,
                    passphrase.toByteArray(Charsets.UTF_8),
                    null,
                    CipherSQLiteDatabase.OPEN_READONLY,
                    null
                )
                try {
                    val integrityOk = database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                        var rows = 0
                        var valid = true
                        while (cursor.moveToNext()) {
                            rows += 1
                            if (!cursor.getString(0).equals("ok", ignoreCase = true)) valid = false
                        }
                        rows == 1 && valid
                    }
                    val schemaReadable = database.rawQuery(
                        "SELECT COUNT(*) FROM sqlite_master",
                        null
                    ).use { cursor ->
                        cursor.moveToFirst() && cursor.getLong(0) > 0L
                    }
                    integrityOk && schemaReadable
                } finally {
                    database.close()
                }
            }.getOrDefault(false)
        }

        private fun isPlainSqliteDatabase(file: File): Boolean {
            if (!file.isFile || file.length() < 16L) return false
            val header = ByteArray(16)
            return runCatching {
                FileInputStream(file).use { input ->
                    if (input.read(header) != header.size) return@use false
                    header.contentEquals("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII))
                }
            }.getOrDefault(false)
        }

        private fun copyFile(source: File, destination: File) {
            destination.parentFile?.mkdirs()
            FileInputStream(source).use { input ->
                FileOutputStream(destination, false).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                    output.fd.sync()
                }
            }
        }

        private fun syncFile(file: File) {
            FileOutputStream(file, true).use { it.fd.sync() }
        }

        private fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        private fun deleteSidecars(databaseFile: File) {
            listOf("-wal", "-shm", "-journal").forEach { suffix ->
                val sidecar = File(databaseFile.absolutePath + suffix)
                if (sidecar.exists()) {
                    check(sidecar.delete()) { "Unable to remove a stale database sidecar file." }
                }
            }
        }

        private fun restorePlaintextBackup(
            databaseFile: File,
            plaintextBackup: File,
            encryptedTemporaryFile: File
        ) {
            if (!plaintextBackup.exists()) return
            if (databaseFile.exists()) check(databaseFile.delete()) { "Unable to remove the failed encrypted database." }
            deleteSidecars(databaseFile)
            if (!plaintextBackup.renameTo(databaseFile)) {
                plaintextBackup.copyTo(databaseFile, overwrite = true)
            }
            if (encryptedTemporaryFile.exists()) encryptedTemporaryFile.delete()
            check(isPlainSqliteDatabase(databaseFile)) { "The preserved plaintext database could not be restored." }
        }

        /**
         * Test-only entry point for validating SQLCipher's real plaintext export using a fixed
         * disposable passphrase. Production never accepts a caller-supplied passphrase.
         */
        internal fun migratePlaintextDatabaseForTest(
            context: Context,
            passphrase: String,
            databaseName: String = DATABASE_NAME
        ) {
            System.loadLibrary("sqlcipher")
            val databaseFile = context.getDatabasePath(databaseName)
            val backup = File(databaseFile.parentFile, "$databaseName.plaintext-migration-backup")
            val temporary = File(databaseFile.parentFile, "$databaseName.encrypted-migration.tmp")
            ensureEncryptedDatabase(databaseFile, backup, temporary, passphrase)
        }

        internal fun isEncryptedDatabaseForTest(file: File, passphrase: String): Boolean =
            isEncryptedDatabase(file, passphrase)
    }
}
