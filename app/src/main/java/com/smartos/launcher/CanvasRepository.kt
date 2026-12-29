package com.smartos.launcher

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.util.UUID

/** Copies selected artwork into app-private storage so it remains available offline. */
object CanvasRepository {
    fun importImage(context: Context, uri: Uri): Uri {
        val directory = File(context.filesDir, "canvas").apply { check(isDirectory || mkdirs()) { "Cannot create artwork folder" } }
        val temporary = File.createTempFile("import-", ".tmp", directory)
        try {
            val source = context.contentResolver.openInputStream(uri) ?: error("Cannot read image")
            source.use { input -> temporary.outputStream().use { output ->
                val buffer = ByteArray(65536)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 25L * 1024 * 1024) { "Image exceeds the 25 MB limit" }
                    output.write(buffer, 0, count)
                }
            } }
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temporary.absolutePath, options)
            require(options.outWidth > 0 && options.outHeight > 0) { "The selected file is not a readable image" }
            val saved = File(directory, UUID.randomUUID().toString() + ".img")
            check(temporary.renameTo(saved)) { "Could not save the image" }
            return Uri.fromFile(saved)
        } finally { temporary.delete() }
    }
}
