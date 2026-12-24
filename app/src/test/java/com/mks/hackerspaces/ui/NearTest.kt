package com.mks.hackerspaces.ui

import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.ui.explore.ExploreFilter
import com.mks.hackerspaces.ui.explore.PlaceFilter
import com.mks.hackerspaces.ui.explore.PlaceKind
import com.mks.hackerspaces.ui.near.Distance
import com.mks.hackerspaces.ui.near.LocationState
import com.mks.hackerspaces.ui.near.NearCity
import com.mks.hackerspaces.ui.near.locationState
import com.mks.hackerspaces.ui.near.nearList
import com.mks.hackerspaces.ui.near.roundDistance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NearTest {
    private val madrid = Coordinates(40.42, -3.70)
    private val berlin = space("Berlin", url = "b", open = true, lat = 52.52, lon = 13.40)
    private val closed = space("Madrid closed", url = "m", open = false, lat = 40.46, lon = -3.70)
    private val toledo = space("Toledo", url = "t", open = true, lat = 39.86, lon = -4.02)
    private val lab = space("Fablab", url = "fablabs:1", lat = 40.43, lon = -3.70)
    private val nowhere = space("Nowhere", url = "n", open = true)
    private val all = listOf(berlin, closed, nowhere, toledo, lab)

    private fun names(filter: ExploreFilter = ExploreFilter()) = nearList(all, madrid, filter).map { it.first.name }

    @Test
    fun `closest first, without those that don't say where they are`() {
        assertEquals(listOf("Fablab", "Madrid closed", "Toledo", "Berlin"), names())
    }

    @Test
    fun `open now and type filters apply`() {
        assertEquals(listOf("Toledo", "Berlin"), names(ExploreFilter(openNow = true)))
        assertEquals(listOf("Madrid closed", "Toledo", "Berlin"), names(ExploreFilter(kind = PlaceKind.HACKERSPACE)))
    }

    @Test
    fun `distances are as precise as an approximate position`() {
        assertEquals(Distance(2, under = true), roundDistance(0.347))
        assertEquals(Distance(3), roundDistance(3.2))
        assertEquals(Distance(45), roundDistance(46.9))
        assertEquals(Distance(1870), roundDistance(1868.3))
    }

    @Test
    fun `every way of not having a position has its state`() {
        fun state(granted: Boolean = true, forGood: Boolean = false, enabled: Boolean = true, locating: Boolean = false, has: Boolean = false) =
            locationState(granted, forGood, enabled, locating, has)
        assertEquals(LocationState.NEEDS_PERMISSION, state(granted = false))
        assertEquals(LocationState.DENIED, state(granted = false, forGood = true))
        assertEquals(LocationState.LOCATION_OFF, state(enabled = false, has = true))
        assertEquals(LocationState.LOCATING, state(locating = true))
        assertEquals(LocationState.NO_POSITION, state())
        assertEquals(LocationState.FOUND, state(locating = true, has = true))
    }

    @Test
    fun `a city chosen by hand stands for the position`() {
        val places = listOf(toledo.copy(city = "Toledo"), space("Unplaced").copy(city = "Ávila"))
        val city = NearCity.of(PlaceFilter.City(null, "toledo", "Toledo"), places)
        assertEquals(Coordinates(39.86, -4.02), city?.center)
        assertNull(NearCity.of(PlaceFilter.City(null, "avila", "Ávila"), places))
    }
}
