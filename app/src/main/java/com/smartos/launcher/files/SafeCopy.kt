package com.smartos.launcher.files

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile

/** Copies first, removes source only on complete success. Providers may reject operations. */
object SafeCopy {
    fun copy(context: Context, sourceUri: Uri, destinationUri: Uri, move: Boolean): String {
        val source = DocumentFile.fromSingleUri(context, sourceUri) ?: error("Source unavailable")
        val name = source.name ?: error("Source name unavailable")
        val destinationId = DocumentsContract.getDocumentId(destinationUri)
        val destinationChildren = DocumentsContract.buildChildDocumentsUriUsingTree(destinationUri, destinationId)
        context.contentResolver.query(destinationChildren, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) require(cursor.getString(0) != name) { "An item with that name already exists in the destination." }
        } ?: error("Cannot inspect destination folder")
        if (source.isDirectory) {
            if (Build.VERSION.SDK_INT < 29) error("Folder copy requires Android 10 or newer so the destination can be checked safely.")
            require(sourceUri != destinationUri) { "Cannot copy a folder into itself." }
            val descendant = try { DocumentsContract.isChildDocument(context.contentResolver, sourceUri, destinationUri) } catch (e: Exception) { error("Cannot verify destination is outside source folder.") }
            require(!descendant) { "Cannot copy a folder into one of its descendants." }
        }
        copyNode(context, sourceUri, destinationUri, 0)
        if (!move) return "Copied."
        return try {
            if (DocumentsContract.deleteDocument(context.contentResolver, sourceUri)) "Moved." else "Copied, but could not delete original."
        } catch (_: Exception) { "Copied, but could not delete original." }
    }
    private fun copyNode(context: Context, sourceUri: Uri, parentUri: Uri, depth: Int): Uri {
        require(depth <= 32) { "Folder nesting exceeds the supported limit." }
        val source = DocumentFile.fromSingleUri(context, sourceUri) ?: error("Source unavailable")
        val mime = if (source.isDirectory) DocumentsContract.Document.MIME_TYPE_DIR else source.type ?: "application/octet-stream"
        val target = DocumentsContract.createDocument(context.contentResolver, parentUri, mime, source.name ?: error("Source name unavailable")) ?: error("Could not create destination")
        try {
            if (source.isDirectory) {
                val childUri = DocumentsContract.buildChildDocumentsUriUsingTree(sourceUri, DocumentsContract.getDocumentId(sourceUri))
                val ids = mutableListOf<String>()
                context.contentResolver.query(childUri, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { cursor -> while (cursor.moveToNext()) ids.add(cursor.getString(0)) } ?: error("Cannot read source folder")
                ids.forEach { id -> copyNode(context, DocumentsContract.buildDocumentUriUsingTree(sourceUri, id), target, depth + 1) }
            } else {
                val input = context.contentResolver.openInputStream(sourceUri) ?: error("Could not read source")
                val output = context.contentResolver.openOutputStream(target) ?: error("Could not write destination")
                input.use { i -> output.use { o -> i.copyTo(o) } }
            }
            return target
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
            throw e
        }
    }
}
