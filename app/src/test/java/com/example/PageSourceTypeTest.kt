package com.example

import com.example.data.ColoringPage
import com.example.data.PageSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageSourceTypeTest {

    @Test
    fun defaultSourceType_isImage() {
        val page = ColoringPage(
            title = "Sketch",
            imageFileName = "sketch.png"
        )
        assertEquals(PageSourceType.IMAGE.storageKey, page.sourceType)
        assertFalse(page.isFromPdf)
    }

    @Test
    fun fromStorage_parsesPdfAndDefaultsEverythingElseToImage() {
        assertEquals(PageSourceType.PDF, PageSourceType.fromStorage("pdf"))
        assertEquals(PageSourceType.PDF, PageSourceType.fromStorage("PDF"))
        assertEquals(PageSourceType.IMAGE, PageSourceType.fromStorage("image"))
        assertEquals(PageSourceType.IMAGE, PageSourceType.fromStorage(""))
        assertEquals(PageSourceType.IMAGE, PageSourceType.fromStorage("unknown"))
    }

    @Test
    fun filterNonPdf_keepsOnlyPdfPages() {
        val imagePage = ColoringPage(title = "Photo", imageFileName = "a.png", sourceType = PageSourceType.IMAGE.storageKey)
        val pdfPage = ColoringPage(title = "Book - Page 1", imageFileName = "b.png", sourceType = PageSourceType.PDF.storageKey)
        val galleryImage = ColoringPage(title = "Photo (Colored)", imageFileName = "c.png", sourceType = PageSourceType.IMAGE.storageKey, isUserGalleryCopy = true)

        val pages = listOf(imagePage, pdfPage, galleryImage)
        val toDelete = pages.filter { !it.isFromPdf }
        val kept = pages.filter { it.isFromPdf }

        assertEquals(listOf(imagePage, galleryImage), toDelete)
        assertEquals(listOf(pdfPage), kept)
        assertTrue(kept.single().isFromPdf)
    }
}
