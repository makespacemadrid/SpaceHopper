package com.mks.hackerspaces

import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceApi
import com.mks.hackerspaces.data.model.SpaceStatus
import com.mks.hackerspaces.data.model.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val URL = "https://a.example.org/api"
private const val NOW = 1_798_000_000_000L
private const val MINUTE = 60_000L

class WidgetModelTest {

    private fun space(open: Boolean? = true, age: Long = 0, failed: Boolean = false, message: String? = null) = Space(
        url = URL,
        name = "Lab",
        data = SpaceApi(space = "Lab", state = State(open = open, message = message)),
        dataAt = NOW - age,
        freshness = Freshness.FRESH,
        refreshFailed = failed,
    )

    private fun view(space: Space?, online: Boolean = true, loadingSince: Long? = null, name: String? = null) =
        spaceView(URL, space, name, loadingSince, online, NOW)

    @Test
    fun `recent data is stated as it is`() {
        val view = view(space(open = true, age = 20 * MINUTE, message = " Come in "))
        assertEquals(SpaceStatus.OPEN, view.status)
        assertFalse(view.doubtful)
        assertEquals(Problem.NONE, view.problem)
        assertEquals("Come in", view.message)
    }

    @Test
    fun `data older than the refresh cycle is doubtful`() {
        assertTrue(view(space(age = WIDGET_STALE_AFTER_MS + 1)).doubtful)
    }

    @Test
    fun `a failed refresh makes even recent data doubtful and says why`() {
        assertEquals(Problem.UNREACHABLE, view(space(failed = true)).problem)
        val offline = view(space(failed = true), online = false)
        assertEquals(Problem.OFFLINE, offline.problem)
        assertTrue(offline.doubtful)
    }

    @Test
    fun `without data there is nothing to doubt, only a name to show`() {
        val view = view(null, name = "Remembered")
        assertFalse(view.hasData)
        assertFalse(view.doubtful)
        assertEquals("Remembered", view.name)
        assertEquals("a.example.org", view(null).name)
        assertNull(view.message)
    }

    @Test
    fun `an abandoned refresh stops counting as loading`() {
        assertTrue(view(space(), loadingSince = NOW - 1000).refreshing)
        assertFalse(view(space(), loadingSince = NOW - LOADING_TIMEOUT_MS).refreshing)
    }

    @Test
    fun `favourites put open spaces first and doubtful ones after the certain ones`() {
        fun named(name: String, space: Space?) = view(space).copy(name = name)
        val ordered = favoritesOrder(
            listOf(
                named("closed", space(open = false)),
                named("unknown", null),
                named("was open", space(age = WIDGET_STALE_AFTER_MS + 1)),
                named("open", space()),
            )
        )
        assertEquals(listOf("open", "was open", "closed", "unknown"), ordered.map { it.name })
    }
}
