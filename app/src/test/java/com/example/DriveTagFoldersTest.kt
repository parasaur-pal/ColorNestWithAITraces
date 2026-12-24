package com.example

import com.example.cloud.DriveTagFolders
import com.example.data.ColoringPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveTagFoldersTest {

    @Test
    fun extractTags_skipsUncategorizedAndBlank_splitsMultiValuesAndDeduplicates() {
        val page = ColoringPage(
            title = "Secret Garden",
            imageFileName = "secret_garden.png",
            category = "Uncategorized",
            subcategory = "Flowers; Botanicals",
            topic = "roses, flowers",
            theme = "Spring, SPRING, Cozy",
            difficulty = "Intricate",
            notes = "Ignore these freeform notes"
        )

        val tags = DriveTagFolders.extractTags(page)

        assertEquals(
            listOf("Flowers", "Botanicals", "roses", "Spring", "Cozy", "Intricate"),
            tags
        )
    }

    @Test
    fun extractTags_includesNonDefaultCategory() {
        val page = ColoringPage(
            title = "Forest Fox",
            imageFileName = "forest_fox.png",
            category = "Animals",
            subcategory = "Woodland",
            topic = "Fox",
            theme = "animals",
            difficulty = "Medium"
        )

        val tags = DriveTagFolders.extractTags(page)

        assertEquals(listOf("Animals", "Woodland", "Fox", "Medium"), tags)
    }

    @Test
    fun sanitizeFolderName_stripsForbiddenCharsAndCollapsesSpaces() {
        assertEquals(
            "Cozy Cottagecore",
            DriveTagFolders.sanitizeFolderName("  Cozy / Cottagecore:*?\"<>|... ")
        )
        assertEquals("", DriveTagFolders.sanitizeFolderName(" / \\ : * ? "))
        assertTrue(DriveTagFolders.sanitizeFolderName("A".repeat(120)).length == 64)
    }

    @Test
    fun escapeDriveQueryLiteral_escapesBackslashesAndQuotes() {
        assertEquals(
            "O\\\\\\'Brien\\\\s Garden",
            DriveTagFolders.escapeDriveQueryLiteral("O\\'Brien\\s Garden")
        )
        assertEquals(
            "Nature\\'s Best",
            DriveTagFolders.escapeDriveQueryLiteral("Nature's Best")
        )
    }

    @Test
    fun compactAppPropTagKey_staysWithinDriveByteLimitForLongUnicodeTags() {
        val shortKey = DriveTagFolders.compactAppPropTagKey("Botanicals")
        assertEquals("botanicals", shortKey)

        val longUnicode = "花".repeat(50)
        val compacted = DriveTagFolders.compactAppPropTagKey(longUnicode)
        assertEquals(64, compacted.toByteArray(Charsets.UTF_8).size)
        assertEquals(compacted, DriveTagFolders.compactAppPropTagKey(longUnicode))
    }
}
