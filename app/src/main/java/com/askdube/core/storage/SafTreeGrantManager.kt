package com.askdube.core.storage

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Persists and releases user-granted Android Storage Access Framework tree permissions.
 * Call persist() with the flags returned by the ACTION_OPEN_DOCUMENT_TREE result Intent.
 */
object SafTreeGrantManager {
    fun persist(
        context: Context,
        treeUri: Uri,
        resultFlags: Int
    ): Result<Unit> = runCatching {
        require(treeUri.scheme == "content") { "A content-provider tree URI is required." }
        val accessFlags = resultFlags and
            (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        require(accessFlags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0) {
            "The selected folder did not grant read access."
        }
        require(accessFlags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0) {
            "The selected folder did not grant write access required for encrypted backup."
        }
        require(resultFlags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0) {
            "The selected provider did not grant persistable access. Choose another folder/provider."
        }
        context.contentResolver.takePersistableUriPermission(treeUri, accessFlags)
    }

    fun release(context: Context, treeUri: Uri): Result<Unit> = runCatching {
        context.contentResolver.releasePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
    }
}
