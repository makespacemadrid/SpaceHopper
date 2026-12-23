package com.mks.hackerspaces.ui

import com.mks.hackerspaces.data.SyncState
import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.ui.home.homeOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkerStateTest {
    @Test
    fun `old data keeps its status but is told apart from current and unknown`() {
        assertEquals(MarkerState.OPEN, space(open = true).markerState)
        assertEquals(MarkerState.CLOSED, space(open = false).markerState)
        assertEquals(MarkerState.UNKNOWN, space(open = null).markerState)
        assertEquals(MarkerState.STALE_OPEN, space(open = true, freshness = Freshness.STALE).markerState)
        assertEquals(MarkerState.STALE_CLOSED, space(open = false, freshness = Freshness.STALE).markerState)
        assertEquals(MarkerState.UNKNOWN, space(open = null, freshness = Freshness.STALE).markerState)
    }

    @Test
    fun `home lists open spaces first and old data after current`() {
        val spaces = listOf(
            space("u", open = null), space("c", open = false),
            space("old", open = true, freshness = Freshness.STALE), space("z", open = true), space("a", open = true),
        )
        assertEquals(listOf("a", "z", "old", "c", "u"), homeOrder(spaces).map { it.name })
    }

    @Test
    fun `screen states`() {
        assertEquals(ListState.LOADING, listState(null, 0, SyncState()))
        assertEquals(ListState.LOADING, listState(0, 0, SyncState(isLoading = true)))
        assertEquals(ListState.ERROR, listState(0, 0, SyncState(error = "x")))
        assertEquals(ListState.EMPTY, listState(0, 0, SyncState()))
        assertEquals(ListState.NO_MATCHES, listState(5, 0, SyncState(error = "x")))
        // Stored data stays usable when the refresh fails or runs
        assertEquals(ListState.CONTENT, listState(5, 2, SyncState(error = "x")))
        assertEquals(ListState.CONTENT, listState(5, 2, SyncState(isLoading = true)))
    }
}
