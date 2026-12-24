package com.example

import com.example.data.BookTagDefaults
import com.example.data.ColoringPage
import com.example.data.PageSourceType
import com.example.data.PageStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookTagDefaultsTest {

    @Test
    fun hasAnyValue_isFalseWhenAllFieldsBlank() {
        assertFalse(BookTagDefaults().hasAnyValue)
        assertFalse(BookTagDefaults(category = "   ", notes = "").hasAnyValue)
        assertTrue(BookTagDefaults(category = "Botanical").hasAnyValue)
        assertTrue(BookTagDefaults(difficulty = "Easy").hasAnyValue)
    }

    @Test
    fun applyTo_updatesOnlyProvidedFieldsAndPreservesTitleStatusAndSource() {
        val original = ColoringPage(
            id = 42L,
            title = "Forest Book - Page 3",
            category = "Uncategorized",
            subcategory = "Ferns",
            topic = "",
            difficulty = "Medium",
            theme = "Cozy",
            notes = "Keep soft greens",
            imageFileName = "p3.png",
            status = PageStatus.NOT_STARTED.storageKey,
            sourceType = PageSourceType.PDF.storageKey
        )

        val tags = BookTagDefaults(
            category = "  Botanical  ",
            topic = "Woodland",
            difficulty = "Intricate"
        )

        val updated = tags.applyTo(original, now = 9999L)

        assertEquals(42L, updated.id)
        assertEquals("Forest Book - Page 3", updated.title)
        assertEquals("Botanical", updated.category)
        assertEquals("Ferns", updated.subcategory)
        assertEquals("Woodland", updated.topic)
        assertEquals("Intricate", updated.difficulty)
        assertEquals("Cozy", updated.theme)
        assertEquals("Keep soft greens", updated.notes)
        assertEquals(PageStatus.NOT_STARTED, updated.effectiveStatus)
        assertTrue(updated.isFromPdf)
        assertEquals(9999L, updated.updatedAt)
    }
}
