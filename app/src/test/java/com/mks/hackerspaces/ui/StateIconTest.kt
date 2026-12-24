package com.mks.hackerspaces.ui

import com.google.gson.JsonParser
import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.data.model.IconState
import com.mks.hackerspaces.data.model.SpaceApi
import com.mks.hackerspaces.data.model.State
import com.mks.hackerspaces.ui.map.spacesGeoJson
import com.mks.hackerspaces.ui.map.stateIconImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

private const val OPEN = "https://example.org/open.png"
private const val CLOSED = "http://example.org/closed.svg"

private fun withIcons(
    open: Boolean?,
    openIcon: String? = OPEN,
    closedIcon: String? = CLOSED,
    freshness: Freshness = Freshness.FRESH,
    url: String = "u",
) = space(url = url, lat = 1.0, lon = 2.0, freshness = freshness).let {
    it.copy(data = SpaceApi("s", location = it.data?.location, state = State(open = open, icon = IconState(openIcon, closedIcon))))
}

class StateIconTest {
    @Test
    fun `a current status shows the space's own icon for it`() {
        assertEquals(OPEN, stateIconUrl(withIcons(true)))
        assertEquals(CLOSED, stateIconUrl(withIcons(false)))
    }

    @Test
    fun `both icons are needed, different and from the web`() {
        assertNull(stateIconUrl(withIcons(true, closedIcon = null)))
        assertNull(stateIconUrl(withIcons(false, openIcon = null)))
        assertNull(stateIconUrl(withIcons(true, closedIcon = OPEN)))
        assertNull(stateIconUrl(withIcons(true, openIcon = "img/open.svg")))
        assertNull(stateIconUrl(withIcons(false, openIcon = "img/open.svg")))
        assertNull(stateIconUrl(space(open = true)))
    }

    @Test
    fun `old or unknown status keeps the generic glyph`() {
        assertNull(stateIconUrl(withIcons(true, freshness = Freshness.STALE)))
        assertNull(stateIconUrl(withIcons(false, freshness = Freshness.STALE)))
        assertNull(stateIconUrl(withIcons(null)))
        assertNull(stateIconUrl(withIcons(true, freshness = Freshness.NO_DATA)))
    }

    @Test
    fun `a fablab only listed keeps its hexagon`() {
        assertNull(stateIconUrl(withIcons(true, url = "fablabs:1")))
        assertNull(stateIconUrl(withIcons(true).copy(listedOnly = true)))
    }

    @Test
    fun `the geojson names the icon marker of spaces with an icon to show`() {
        val json = JsonParser.parseString(
            spacesGeoJson(listOf(withIcons(false), withIcons(true, freshness = Freshness.STALE))),
        ).asJsonObject
        val (current, old) = json.getAsJsonArray("features").map { it.asJsonObject.getAsJsonObject("properties") }
        assertEquals(CLOSED, current["icon"].asString)
        assertEquals("CLOSED", current["state"].asString)
        assertEquals(stateIconImage(CLOSED, MarkerState.CLOSED), current["iconImage"].asString)
        assertFalse(old.has("icon"))
    }
}
