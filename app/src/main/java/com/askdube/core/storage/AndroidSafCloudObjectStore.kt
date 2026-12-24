package com.askdube.core.storage

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * Real Android Storage Access Framework encrypted-object adapter.
 * User chooses a cloud-backed folder through ACTION_OPEN_DOCUMENT_TREE.
 * Stores only opaque AKD1 envelope objects; this is not account-level OAuth.
 */
class AndroidSafCloudObjectStore(
    context: Context,
    private val treeUri: Uri,
    private val accountLabel: String = "Selected cloud folder"
) : EncryptedCloudObjectStore {
    private val resolver: ContentResolver = context.applicationContext.contentResolver
    override val providerId = CloudStorageProviderId.ANDROID_SAF

    override suspend fun verifyConnection(): Result<CloudAccountDescriptor> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rootId = DocumentsContract.getTreeDocumentId(treeUri)
                val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
                resolver.query(
                    rootUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                    null, null, null
                )?.use { cursor ->
                    check(cursor.moveToFirst()) { "Selected cloud folder is no longer accessible." }
                } ?: error("Storage provider did not return folder metadata.")
                CloudAccountDescriptor(
                    providerId = providerId,
                    accountId = rootId,
                    displayName = accountLabel,
                    connectedAtEpochMillis = System.currentTimeMillis(),
                    lastVerifiedAtEpochMillis = System.currentTimeMillis(),
                    state = CloudConnectionState.CONNECTED
                )
            }
        }

    override suspend fun capabilities() = CloudStorageCapabilities(
        list = true, createFolder = true, upload = true, download = true,
        delete = true, resumableUpload = false, changeFeed = false,
        accountLevelAccess = false
    )

    override suspend fun listEncryptedObjects(): Result<List<EncryptedCloudObject>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val parentId = DocumentsContract.getTreeDocumentId(treeUri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                )
                val objects = mutableListOf<EncryptedCloudObject>()
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                    val modifiedCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(nameCol).orEmpty()
                        if (cursor.getString(mimeCol) == DocumentsContract.Document.MIME_TYPE_DIR ||
                            !name.endsWith(".akd1")) continue
                        val size = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol)
                        val modified = if (cursor.isNull(modifiedCol)) null else cursor.getLong(modifiedCol)
                        objects += EncryptedCloudObject(
                            objectId = cursor.getString(idCol),
                            opaqueName = name,
                            sizeBytes = size,
                            sha256 = null,
                            modifiedAtEpochMillis = modified
                        )
                    }
                } ?: error("Storage provider could not list the selected folder.")
                objects
            }
        }

    override suspend fun uploadEncryptedObject(
        opaqueName: String,
        envelopeBytes: ByteArray
    ): Result<EncryptedCloudObject> = withContext(Dispatchers.IO) {
        runCatching {
            require(opaqueName.matches(Regex("obj_[A-Za-z0-9_-]{16,80}\\.akd1"))) {
                "Only opaque AskDube object names are accepted."
            }
            require(envelopeBytes.size >= 4 &&
                envelopeBytes[0] == 'A'.code.toByte() &&
                envelopeBytes[1] == 'K'.code.toByte() &&
                envelopeBytes[2] == 'D'.code.toByte() &&
                envelopeBytes[3] == '1'.code.toByte()
            ) { "Refusing to upload content that is not an AKD1 encrypted envelope." }

            val parentId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
            val targetUri = DocumentsContract.createDocument(
                resolver, parentUri, "application/octet-stream", opaqueName
            ) ?: error("Storage provider did not create the encrypted object.")
            try {
                resolver.openOutputStream(targetUri, "w")?.use { output ->
                    output.write(envelopeBytes)
                    output.flush()
                } ?: error("Storage provider did not open the upload stream.")
            } catch (failure: Throwable) {
                runCatching { DocumentsContract.deleteDocument(resolver, targetUri) }
                throw failure
            }
            EncryptedCloudObject(
                objectId = DocumentsContract.getDocumentId(targetUri),
                opaqueName = opaqueName,
                sizeBytes = envelopeBytes.size.toLong(),
                sha256 = sha256Hex(envelopeBytes),
                modifiedAtEpochMillis = System.currentTimeMillis()
            )
        }
    }

    override suspend fun downloadEncryptedObject(objectId: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(objectId.isNotBlank()) { "Object identifier is required." }
                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, objectId)
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Storage provider did not open the encrypted object.")
                require(bytes.size >= 4 &&
                    bytes[0] == 'A'.code.toByte() &&
                    bytes[1] == 'K'.code.toByte() &&
                    bytes[2] == 'D'.code.toByte() &&
                    bytes[3] == '1'.code.toByte()
                ) { "Downloaded object is not a recognised AKD1 envelope." }
                bytes
            }
        }

    override suspend fun deleteEncryptedObject(objectId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(objectId.isNotBlank()) { "Object identifier is required." }
                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, objectId)
                check(DocumentsContract.deleteDocument(resolver, uri)) {
                    "Storage provider did not confirm deletion."
                }
                Unit
            }
        }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
}
