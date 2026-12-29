package com.smartos.launcher.files

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile

/** User-initiated bounded search to avoid unbounded cloud-provider traversal. */
object FileSearch {
    data class Result(val files: List<DocumentFile>, val truncated: Boolean)
    fun find(context: Context, root: Uri, needle: String, limit: Int = 1000): Result {
        require(needle.isNotBlank())
        val queue = ArrayDeque<Uri>()
        val matches = mutableListOf<DocumentFile>()
        val visited = mutableSetOf<String>()
        queue.add(root)
        var inspected = 0
        while (queue.isNotEmpty() && inspected < limit) {
            val parent = queue.removeFirst()
            if (!visited.add(parent.toString())) continue
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(parent, DocumentsContract.getDocumentId(parent))
            val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
            context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
                while (inspected < limit && cursor.moveToNext()) {
                    inspected++
                    val uri = DocumentsContract.buildDocumentUriUsingTree(parent, cursor.getString(0))
                    val name = cursor.getString(1).orEmpty()
                    val mime = cursor.getString(2).orEmpty()
                    if (name.contains(needle, ignoreCase = true)) DocumentFile.fromSingleUri(context, uri)?.let(matches::add)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) queue.add(uri)
                }
            } ?: error("A folder could not be read by the selected provider.")
        }
        return Result(matches, inspected >= limit || queue.isNotEmpty())
    }
}
