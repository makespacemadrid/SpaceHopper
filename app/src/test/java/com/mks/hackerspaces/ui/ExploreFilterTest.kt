package com.mks.hackerspaces.ui

import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.data.catalog.coordinates
import com.mks.hackerspaces.data.catalog.countryOf
import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.ui.explore.ExploreFilter
import com.mks.hackerspaces.ui.explore.PlaceFilter
import com.mks.hackerspaces.ui.explore.countriesOf
import com.mks.hackerspaces.ui.explore.filtered
import com.mks.hackerspaces.ui.explore.nearest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExploreFilterTest {
    private val luebeck = space("Chaotikum Lübeck", url = "https://a.de/s", open = true, countryCode = "de")
    private val geneva = space("PTL", url = "https://b.ch/s", open = false, address = "Rue 1, Genève, Switzerland")
    private val old = space("Old", url = "https://c.example/s", open = true, freshness = Freshness.STALE, countryCode = "DE")
    private val all = listOf(luebeck, geneva, old)

    private fun names(filter: ExploreFilter, favorites: Set<String> = emptySet()) = all.filtered(filter, favorites).map { it.name }

    @Test
    fun `search ignores case and accents and looks at the address`() {
        assertEquals(listOf("Chaotikum Lübeck"), names(ExploreFilter(query = " lubeck ")))
        assertEquals(listOf("PTL"), names(ExploreFilter(query = "geneve")))
    }

    @Test
    fun `open now does not trust old data`() {
        assertEquals(listOf("Chaotikum Lübeck"), names(ExploreFilter(openNow = true)))
    }

    @Test
    fun `filters combine`() {
        assertEquals(listOf("Old"), names(ExploreFilter(favoritesOnly = true, place = PlaceFilter.Country("DE")), setOf(old.url, geneva.url)))
        assertEquals(emptyList<String>(), names(ExploreFilter(openNow = true, place = PlaceFilter.Country("CH"))))
    }

    @Test
    fun `country comes from the code, the address or the domain`() {
        assertEquals("DE", countryOf(luebeck))
        assertEquals("CH", countryOf(geneva))
        assertEquals("AT", countryOf(space(address = "Graz, Österreich")))
        assertEquals("NL", countryOf(space(url = "https://x.io/s", website = "https://hack42.nl")))
        assertEquals("GB", countryOf(space(url = "https://x.org.uk/s")))
        // Generic endings say nothing
        assertNull(countryOf(space(url = "https://x.io/s", website = "https://x.me")))
        assertNull(countryOf(space(countryCode = "XX")))
        assertEquals(listOf("DE" to 2, "CH" to 1), countriesOf(all))
    }

    @Test
    fun `nearest sorts by distance and skips spaces without a position`() {
        val berlin = space("Berlin", lat = 52.52, lon = 13.40)
        val madrid = space("Madrid", lat = 40.42, lon = -3.70)
        val nowhere = space("Null island", lat = 0.0, lon = 0.0)
        assertNull(nowhere.coordinates)
        val near = nearest(listOf(madrid, nowhere, berlin), Coordinates(52.0, 13.0), limit = 5)
        assertEquals(listOf("Berlin", "Madrid"), near.map { it.first.name })
        assertEquals(64.0, near[0].second, 5.0)
    }
}
