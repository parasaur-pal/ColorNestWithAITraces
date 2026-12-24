package com.example

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import com.example.ui.model.LibraryFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareIntentTest {

    @Test
    fun libraryFilter_includesNotStartedCategory() {
        assertTrue(LibraryFilter.entries.contains(LibraryFilter.NOT_STARTED))
        assertEquals("Not Started", LibraryFilter.NOT_STARTED.label)
    }

    @Test
    fun extractSharedUris_readsSingleSendExtraAndDeduplicatesClipData() {
        val uri = Uri.parse("content://media/external/images/media/1")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("image", uri)
        }

        assertEquals(listOf(uri), extractSharedUris(intent))
    }

    @Test
    fun extractSharedUris_readsMultipleSendExtrasAndClipDataFallback() {
        val uri1 = Uri.parse("content://media/external/images/media/10")
        val uri2 = Uri.parse("content://media/external/images/media/20")
        val uri3 = Uri.parse("content://media/external/images/media/30")
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(uri1, uri2))
            clipData = ClipData.newRawUri("images", uri2).apply {
                addItem(ClipData.Item(uri3))
            }
        }

        assertEquals(listOf(uri1, uri2, uri3), extractSharedUris(intent))
    }

    @Test
    fun extractSharedUris_ignoresNonShareActions() {
        val intent = Intent(Intent.ACTION_MAIN)
        assertTrue(extractSharedUris(intent).isEmpty())
        assertTrue(extractSharedUris(null).isEmpty())
    }
}
