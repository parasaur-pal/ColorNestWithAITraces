package com.example

import com.example.data.ColoringPage
import com.example.data.PageStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class PageStatusTest {

    @Test
    fun defaultPageStatus_isNotStarted() {
        val page = ColoringPage(
            title = "Rose",
            imageFileName = "rose.png"
        )
        assertEquals(PageStatus.NOT_STARTED.storageKey, page.status)
        assertEquals(PageStatus.NOT_STARTED, page.effectiveStatus)
    }

    @Test
    fun fromStorage_respectsLegacyCompletedFlag() {
        assertEquals(
            PageStatus.COMPLETED,
            PageStatus.fromStorage(raw = "", isCompleted = true)
        )
        assertEquals(
            PageStatus.COMPLETED,
            PageStatus.fromStorage(raw = "not_started", isCompleted = true)
        )
    }

    @Test
    fun fromStorage_parsesAllValidStatusesAndFallsBackToNotStarted() {
        assertEquals(PageStatus.NOT_STARTED, PageStatus.fromStorage("not_started", false))
        assertEquals(PageStatus.IN_PROGRESS, PageStatus.fromStorage("in_progress", false))
        assertEquals(PageStatus.IN_PROGRESS, PageStatus.fromStorage("IN_PROGRESS", false))
        assertEquals(PageStatus.COMPLETED, PageStatus.fromStorage("completed", false))
        assertEquals(PageStatus.NOT_STARTED, PageStatus.fromStorage("", false))
        assertEquals(PageStatus.NOT_STARTED, PageStatus.fromStorage("unknown_value", false))
    }
}
