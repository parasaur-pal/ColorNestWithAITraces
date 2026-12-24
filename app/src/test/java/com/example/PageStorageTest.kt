package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.ColoringPage
import com.example.data.PageStorage
import com.example.export.ExportManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PageStorageTest {

    @Test
    fun importImageFromUri_preservesExactOriginalPngBytesAndCreatesSmallerPreview() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pageStorage = PageStorage(context)

        val srcWidth = 3000
        val srcHeight = 2400
        val srcFile = File(context.cacheDir, "large_original_test.png")
        val bmp = Bitmap.createBitmap(srcWidth, srcHeight, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
            setPixel(100, 100, Color.BLACK)
        }
        FileOutputStream(srcFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        val expectedRawBytes = srcFile.readBytes()

        val result = pageStorage.importImageFromUri(Uri.fromFile(srcFile), stripWhiteBackground = false)
        assertNotNull(result)
        val (_, asset) = result!!

        val storedOriginal = pageStorage.fileFor(asset.fileName)
        assertTrue(storedOriginal.exists())
        assertArrayEquals(expectedRawBytes, storedOriginal.readBytes())

        val origBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(storedOriginal.absolutePath, origBounds)
        assertEquals(srcWidth, origBounds.outWidth)
        assertEquals(srcHeight, origBounds.outHeight)

        val storedPreview = pageStorage.previewFileFor(asset.previewFileName)
        assertTrue(storedPreview.exists())
        val previewBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(storedPreview.absolutePath, previewBounds)
        assertEquals(640, previewBounds.outWidth)
        assertEquals(512, previewBounds.outHeight)

        srcFile.delete()
        storedOriginal.delete()
        storedPreview.delete()
    }

    @Test
    fun saveBitmapAsPng_stripBackground_keepsFullDimensionsWithout2200Cap() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pageStorage = PageStorage(context)

        val width = 2800
        val height = 2300
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
            setPixel(500, 500, Color.BLACK)
        }

        val asset = pageStorage.saveBitmapAsPng(bmp, stripWhiteBackground = true)
        bmp.recycle()

        val storedOriginal = pageStorage.fileFor(asset.fileName)
        val origBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(storedOriginal.absolutePath, origBounds)
        assertEquals(width, origBounds.outWidth)
        assertEquals(height, origBounds.outHeight)

        val storedPreview = pageStorage.previewFileFor(asset.previewFileName)
        val previewBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(storedPreview.absolutePath, previewBounds)
        assertTrue(previewBounds.outWidth <= 640)
        assertTrue(previewBounds.outHeight <= 640)

        storedOriginal.delete()
        storedPreview.delete()
    }

    @Test
    fun exportManager_exportsPsdAtFullOriginalDimensions() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pageStorage = PageStorage(context)
        val exportManager = ExportManager(context, pageStorage)

        val width = 2400
        val height = 1800
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            setPixel(10, 10, Color.BLACK)
        }
        val asset = pageStorage.saveBitmapAsPng(bmp, stripWhiteBackground = false)
        bmp.recycle()

        val page = ColoringPage(
            id = 42L,
            title = "Full Res Export",
            imageFileName = asset.fileName,
            previewFileName = asset.previewFileName
        )

        val exportedPsd = File(context.cacheDir, "Full_Res_Export.psd")
        val ok = exportManager.writePsdToUri(
            page = page,
            sourceFile = pageStorage.fileFor(asset.fileName),
            uri = Uri.fromFile(exportedPsd)
        )
        assertTrue(ok)
        assertTrue(exportedPsd.exists())

        DataInputStream(FileInputStream(exportedPsd)).use { dis ->
            val sig = ByteArray(4).also { dis.readFully(it) }
            assertEquals("8BPS", String(sig))
            dis.readUnsignedShort() // version
            dis.skipBytes(6) // reserved
            dis.readUnsignedShort() // channels
            val psdHeight = dis.readInt()
            val psdWidth = dis.readInt()
            assertEquals(height, psdHeight)
            assertEquals(width, psdWidth)
        }

        pageStorage.fileFor(asset.fileName).delete()
        pageStorage.previewFileFor(asset.previewFileName).delete()
        exportedPsd.delete()
    }
}
