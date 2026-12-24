package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.ColoringPage
import com.example.data.PageStorage
import com.example.export.ExportManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExportManagerTest {

    @Test
    fun preparePsdShareAndOpenIntent_writeValidPsdWithoutSyncFailure() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pageStorage = PageStorage(context)
        val exportManager = ExportManager(context, pageStorage)

        val sourceFile = File(context.cacheDir, "test_line_art.png")
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            setPixel(2, 2, Color.BLACK)
        }
        FileOutputStream(sourceFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()

        val page = ColoringPage(
            id = 1L,
            title = "Botanical Test",
            imageFileName = "test_line_art.png"
        )

        val shareIntent = exportManager.preparePsdShareIntent(page, sourceFile)
        assertNotNull(shareIntent)
        assertEquals(Intent.ACTION_CHOOSER, shareIntent!!.action)

        val openIntent = exportManager.preparePsdOpenIntent(page, sourceFile)
        assertNotNull(openIntent)
        assertEquals(Intent.ACTION_CHOOSER, openIntent!!.action)

        val exportedPsd = File(context.cacheDir, "shared_exports/Botanical_Test.psd")
        assertTrue(exportedPsd.exists())
        assertTrue(exportedPsd.length() > 26)
        sourceFile.delete()
    }
}
