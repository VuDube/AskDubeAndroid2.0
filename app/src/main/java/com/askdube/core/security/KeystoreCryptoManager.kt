package com.askdube.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.askdube.core.common.AppError
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class KeystoreStatus(
    val keystoreAvailable: Boolean,
    val masterKeyExists: Boolean,
    val algorithm: String,
    val supportsEnvelopeWrapping: Boolean = true,
    val errorSummary: String? = null
)

object KeystoreCryptoManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "askdube_vault_master_aes256"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128
    private val ENVELOPE_MAGIC = byteArrayOf('A'.code.toByte(), 'K'.code.toByte(), 'D'.code.toByte(), '1'.code.toByte())

    fun ensureMasterKey(): KeystoreStatus {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (!keyStore.containsAlias(MASTER_KEY_ALIAS)) {
                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEYSTORE
                )
                val spec = KeyGenParameterSpec.Builder(
                    MASTER_KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGenerator.init(spec)
                keyGenerator.generateKey()
            }
            val exists = keyStore.containsAlias(MASTER_KEY_ALIAS)
            KeystoreStatus(
                keystoreAvailable = true,
                masterKeyExists = exists,
                algorithm = "AES-256-GCM (Android Keystore)",
                supportsEnvelopeWrapping = exists
            )
        } catch (t: Throwable) {
            KeystoreStatus(
                keystoreAvailable = false,
                masterKeyExists = false,
                algorithm = "Unavailable",
                supportsEnvelopeWrapping = false,
                errorSummary = t.message ?: "Keystore initialization failed"
            )
        }
    }

    fun inspectStatus(): KeystoreStatus {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val exists = keyStore.containsAlias(MASTER_KEY_ALIAS)
            KeystoreStatus(
                keystoreAvailable = true,
                masterKeyExists = exists,
                algorithm = if (exists) "AES-256-GCM (Android Keystore)" else "Key not yet generated",
                supportsEnvelopeWrapping = exists
            )
        } catch (t: Throwable) {
            KeystoreStatus(
                keystoreAvailable = false,
                masterKeyExists = false,
                algorithm = "Unavailable",
                supportsEnvelopeWrapping = false,
                errorSummary = t.message
            )
        }
    }

    fun encryptString(plaintext: String): Result<String> = runCatching {
        val status = ensureMasterKey()
        check(status.keystoreAvailable && status.masterKeyExists) {
            status.errorSummary ?: "Android Keystore master key unavailable."
        }
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val secretKey = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
            ?: throw AppError.EncryptionFailed("Android Keystore master key unavailable.")
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        check(iv.size == 12) { "Unexpected AES-GCM IV length." }
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptString(encodedPayload: String): Result<String> = runCatching {
        require(encodedPayload.isNotBlank()) { "Encrypted payload is empty." }
        val combined = Base64.decode(encodedPayload, Base64.NO_WRAP)
        require(combined.size >= 1 + 12 + 16) { "Encrypted payload is truncated." }
        val ivLength = combined[0].toInt() and 0xFF
        require(ivLength == 12 && combined.size >= 1 + ivLength + 16) {
            "Encrypted payload has an invalid AES-GCM structure."
        }
        val iv = combined.copyOfRange(1, 1 + ivLength)
        val ciphertext = combined.copyOfRange(1 + ivLength, combined.size)
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val secretKey = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
            ?: throw AppError.DecryptionFailed("Android Keystore master key unavailable.")
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    /**
     * Generates a fresh per-object 256-bit AES Data Encryption Key (DEK),
     * encrypts the payload using AES-256-GCM, and wraps the DEK using either
     * Android Keystore master key or a provided 256-bit wrapping key (for JVM tests).
     *
     * Wire format AKD1:
     * [4B magic "AKD1"][1B wrapIvLen][wrapIv][2B wrappedDekLen][wrappedDek][1B dataIvLen][dataIv][ciphertext+tag]
     */
    fun encryptEnvelope(plaintextBytes: ByteArray, explicitKek: SecretKey? = null): Result<ByteArray> = runCatching {
        val dekBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        try {
            val dekSpec = SecretKeySpec(dekBytes, "AES")
            val dataIv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val dataCipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            dataCipher.init(Cipher.ENCRYPT_MODE, dekSpec, GCMParameterSpec(GCM_TAG_LENGTH_BITS, dataIv))
            val ciphertext = dataCipher.doFinal(plaintextBytes)

            val kek = explicitKek ?: run {
                val status = ensureMasterKey()
                check(status.keystoreAvailable && status.masterKeyExists) {
                    status.errorSummary ?: "Android Keystore master key unavailable."
                }
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
                    ?: throw AppError.EncryptionFailed("Android Keystore master key unavailable.")
            }
            require(kek.algorithm.equals("AES", ignoreCase = true)) { "AES wrapping key required." }

            val wrapCipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            if (explicitKek != null) {
                val wrapIv = ByteArray(12).also { SecureRandom().nextBytes(it) }
                wrapCipher.init(Cipher.ENCRYPT_MODE, kek, GCMParameterSpec(GCM_TAG_LENGTH_BITS, wrapIv))
            } else {
                wrapCipher.init(Cipher.ENCRYPT_MODE, kek)
            }
            val wrapIv = wrapCipher.iv
            check(wrapIv.size == 12) { "Unexpected AES-GCM wrapping IV length." }
            val wrappedDek = wrapCipher.doFinal(dekBytes)
            check(wrappedDek.size == 48) { "Unexpected wrapped DEK length." }

            val total = 4 + 1 + wrapIv.size + 2 + wrappedDek.size + 1 + dataIv.size + ciphertext.size
            ByteBuffer.allocate(total).apply {
                put(ENVELOPE_MAGIC)
                put(wrapIv.size.toByte())
                put(wrapIv)
                putShort(wrappedDek.size.toShort())
                put(wrappedDek)
                put(dataIv.size.toByte())
                put(dataIv)
                put(ciphertext)
            }.array()
        } finally {
            dekBytes.fill(0)
        }
    }

    fun decryptEnvelope(envelopeBytes: ByteArray, explicitKek: SecretKey? = null): Result<ByteArray> = runCatching {
        val minimumSize = 4 + 1 + 12 + 2 + 48 + 1 + 12 + 16
        require(envelopeBytes.size >= minimumSize) { "Envelope is truncated." }
        val buf = ByteBuffer.wrap(envelopeBytes)
        val magic = ByteArray(4).also { buf.get(it) }
        require(magic.contentEquals(ENVELOPE_MAGIC)) { "Unrecognised envelope magic header." }

        val wrapIvLen = buf.get().toInt() and 0xFF
        require(wrapIvLen == 12 && buf.remaining() >= wrapIvLen + 2) { "Invalid wrapping IV length." }
        val wrapIv = ByteArray(wrapIvLen).also { buf.get(it) }
        val wrappedDekLen = buf.short.toInt() and 0xFFFF
        require(wrappedDekLen == 48 && buf.remaining() >= wrappedDekLen + 1) { "Invalid wrapped DEK length." }
        val wrappedDek = ByteArray(wrappedDekLen).also { buf.get(it) }
        val dataIvLen = buf.get().toInt() and 0xFF
        require(dataIvLen == 12 && buf.remaining() >= dataIvLen + 16) { "Invalid data IV or truncated ciphertext." }
        val dataIv = ByteArray(dataIvLen).also { buf.get(it) }
        val ciphertext = ByteArray(buf.remaining()).also { buf.get(it) }

        val kek = explicitKek ?: run {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
                ?: throw AppError.DecryptionFailed("Android Keystore master key unavailable.")
        }
        require(kek.algorithm.equals("AES", ignoreCase = true)) { "AES wrapping key required." }

        val unwrapCipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        unwrapCipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(GCM_TAG_LENGTH_BITS, wrapIv))
        val dekBytes = unwrapCipher.doFinal(wrappedDek)
        try {
            require(dekBytes.size == 32) { "Invalid unwrapped DEK length." }
            val dekSpec = SecretKeySpec(dekBytes, "AES")
            val dataCipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            dataCipher.init(Cipher.DECRYPT_MODE, dekSpec, GCMParameterSpec(GCM_TAG_LENGTH_BITS, dataIv))
            dataCipher.doFinal(ciphertext)
        } finally {
            dekBytes.fill(0)
        }
    }

    /**
     * Streams a plaintext input into an AKD1 AES-256-GCM envelope without loading the
     * complete document into memory. The caller owns both streams and must delete any
     * partial output if this Result fails.
     */
    fun encryptEnvelopeStream(
        input: InputStream,
        output: OutputStream,
        explicitKek: SecretKey? = null
    ): Result<Long> = runCatching {
        val dekBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        try {
            val kek = explicitKek ?: run {
                val status = ensureMasterKey()
                check(status.keystoreAvailable && status.masterKeyExists) {
                    status.errorSummary ?: "Android Keystore master key unavailable."
                }
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
                    ?: throw AppError.EncryptionFailed("Android Keystore master key unavailable.")
            }
            require(kek.algorithm.equals("AES", ignoreCase = true)) { "AES wrapping key required." }

            val wrapCipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            if (explicitKek != null) {
                val wrapIv = ByteArray(12).also { SecureRandom().nextBytes(it) }
                wrapCipher.init(Cipher.ENCRYPT_MODE, kek, GCMParameterSpec(GCM_TAG_LENGTH_BITS, wrapIv))
            } else {
                wrapCipher.init(Cipher.ENCRYPT_MODE, kek)
            }
            val wrapIv = wrapCipher.iv
            check(wrapIv.size == 12) { "Unexpected AES-GCM wrapping IV length." }
            val wrappedDek = wrapCipher.doFinal(dekBytes)
            check(wrappedDek.size == 48) { "Unexpected wrapped DEK length." }

            val dataIv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val dataCipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            dataCipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(dekBytes, "AES"),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, dataIv)
            )

            val header = DataOutputStream(output)
            header.write(ENVELOPE_MAGIC)
            header.writeByte(wrapIv.size)
            header.write(wrapIv)
            header.writeShort(wrappedDek.size)
            header.write(wrappedDek)
            header.writeByte(dataIv.size)
            header.write(dataIv)
            header.flush()

            val buffer = ByteArray(64 * 1024)
            var totalPlaintextBytes = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                val encrypted = dataCipher.update(buffer, 0, count)
                if (encrypted != null && encrypted.isNotEmpty()) output.write(encrypted)
                totalPlaintextBytes += count
                buffer.fill(0, 0, count)
            }
            val finalCiphertextAndTag = dataCipher.doFinal()
            if (finalCiphertextAndTag.isNotEmpty()) output.write(finalCiphertextAndTag)
            output.flush()
            totalPlaintextBytes
        } finally {
            dekBytes.fill(0)
        }
    }

    /**
     * Streams an AKD1 envelope into an output stream. AES-GCM may emit plaintext before
     * the final authentication tag is checked. Callers MUST write to a private temporary
     * file and publish/rename it only after this method returns success; delete it on failure.
     */
    fun decryptEnvelopeStream(
        input: InputStream,
        output: OutputStream,
        explicitKek: SecretKey? = null
    ): Result<Long> = runCatching {
        val envelope = DataInputStream(input)
        val magic = ByteArray(4)
        envelope.readFully(magic)
        require(magic.contentEquals(ENVELOPE_MAGIC)) { "Unrecognised envelope magic header." }

        val wrapIvLength = envelope.readUnsignedByte()
        require(wrapIvLength == 12) { "Invalid wrapping IV length." }
        val wrapIv = ByteArray(wrapIvLength)
        envelope.readFully(wrapIv)

        val wrappedDekLength = envelope.readUnsignedShort()
        require(wrappedDekLength == 48) { "Invalid wrapped DEK length." }
        val wrappedDek = ByteArray(wrappedDekLength)
        envelope.readFully(wrappedDek)

        val dataIvLength = envelope.readUnsignedByte()
        require(dataIvLength == 12) { "Invalid data IV length." }
        val dataIv = ByteArray(dataIvLength)
        envelope.readFully(dataIv)

        val kek = explicitKek ?: run {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
                ?: throw AppError.DecryptionFailed("Android Keystore master key unavailable.")
        }
        require(kek.algorithm.equals("AES", ignoreCase = true)) { "AES wrapping key required." }

        val unwrapCipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        unwrapCipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(GCM_TAG_LENGTH_BITS, wrapIv))
        val dekBytes = unwrapCipher.doFinal(wrappedDek)
        try {
            require(dekBytes.size == 32) { "Invalid unwrapped DEK length." }
            val dataCipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            dataCipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(dekBytes, "AES"),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, dataIv)
            )

            val buffer = ByteArray(64 * 1024)
            var totalPlaintextBytes = 0L
            while (true) {
                val count = envelope.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                val plaintext = dataCipher.update(buffer, 0, count)
                if (plaintext != null && plaintext.isNotEmpty()) {
                    output.write(plaintext)
                    totalPlaintextBytes += plaintext.size
                    plaintext.fill(0)
                }
            }
            val finalPlaintext = dataCipher.doFinal()
            if (finalPlaintext.isNotEmpty()) {
                output.write(finalPlaintext)
                totalPlaintextBytes += finalPlaintext.size
                finalPlaintext.fill(0)
            }
            output.flush()
            totalPlaintextBytes
        } finally {
            dekBytes.fill(0)
        }
    }

    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256Stream(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        var read: Int
        while (input.read(buffer).also { read = it } != -1) {
            md.update(buffer, 0, read)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
