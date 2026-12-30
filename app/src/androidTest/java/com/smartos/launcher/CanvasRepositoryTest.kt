package com.smartos.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CanvasRepositoryTest {
    @Test fun importedImageRemainsAvailableAfterSourceIsRemoved() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File.createTempFile("source", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val saved = CanvasRepository.importImage(context, Uri.fromFile(source))
        try {
            assertTrue(source.delete())
            val decoded = context.contentResolver.openInputStream(saved)?.use { BitmapFactory.decodeStream(it) }
            assertNotNull(decoded)
            assertEquals(8, decoded!!.width)
            decoded.recycle()
        } finally { saved.path?.let { File(it).delete() }; source.delete() }
    }
    @Test fun rejectsInvalidImages() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File.createTempFile("invalid", ".txt", context.cacheDir)
        try {
            source.writeText("not an image")
            assertTrue(runCatching { CanvasRepository.importImage(context, Uri.fromFile(source)) }.isFailure)
        } finally { source.delete() }
    }
}
