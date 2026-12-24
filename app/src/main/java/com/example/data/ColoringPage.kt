package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PageStatus(val storageKey: String, val label: String) {
    NOT_STARTED("not_started", "Not Started"),
    IN_PROGRESS("in_progress", "In Progress"),
    COMPLETED("completed", "Completed");

    companion object {
        fun fromStorage(raw: String, isCompleted: Boolean): PageStatus = when {
            isCompleted || raw.equals(COMPLETED.storageKey, ignoreCase = true) -> COMPLETED
            raw.equals(IN_PROGRESS.storageKey, ignoreCase = true) -> IN_PROGRESS
            else -> NOT_STARTED
        }
    }
}

enum class PageSourceType(val storageKey: String) {
    IMAGE("image"),
    PDF("pdf");

    companion object {
        fun fromStorage(raw: String): PageSourceType =
            if (raw.equals(PDF.storageKey, ignoreCase = true)) PDF else IMAGE
    }
}

@Entity(tableName = "coloring_pages")
data class ColoringPage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val category: String = "Uncategorized",
    val subcategory: String = "",
    val topic: String = "",
    val difficulty: String = "Medium",
    val theme: String = "",
    val notes: String = "",
    val imageFileName: String,
    val previewFileName: String = "",
    val isTransparentPng: Boolean = false,
    val isOriginalOffloaded: Boolean = false,
    val cloudPageId: String = "",
    val cloudChunkCount: Int = 0,
    val originalByteSize: Long = 0L,
    val isFavorite: Boolean = false,
    val isCompleted: Boolean = false,
    val status: String = PageStatus.NOT_STARTED.storageKey,
    val sourceType: String = PageSourceType.IMAGE.storageKey,
    val isUserGalleryCopy: Boolean = false,
    val parentOriginalId: Long? = null,
    val shareCount: Int = 0,
    val lastSharedAt: Long? = null,
    val visualHash: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val effectiveStatus: PageStatus
        get() = PageStatus.fromStorage(status, isCompleted)

    val isFromPdf: Boolean
        get() = PageSourceType.fromStorage(sourceType) == PageSourceType.PDF
}

data class BookTagDefaults(
    val category: String = "",
    val subcategory: String = "",
    val topic: String = "",
    val difficulty: String = "",
    val theme: String = "",
    val notes: String = ""
) {
    val hasAnyValue: Boolean
        get() = category.isNotBlank() ||
            subcategory.isNotBlank() ||
            topic.isNotBlank() ||
            difficulty.isNotBlank() ||
            theme.isNotBlank() ||
            notes.isNotBlank()

    fun applyTo(page: ColoringPage, now: Long = System.currentTimeMillis()): ColoringPage = page.copy(
        category = category.trim().ifBlank { page.category },
        subcategory = subcategory.trim().ifBlank { page.subcategory },
        topic = topic.trim().ifBlank { page.topic },
        difficulty = difficulty.trim().ifBlank { page.difficulty },
        theme = theme.trim().ifBlank { page.theme },
        notes = notes.trim().ifBlank { page.notes },
        updatedAt = now
    )
}
