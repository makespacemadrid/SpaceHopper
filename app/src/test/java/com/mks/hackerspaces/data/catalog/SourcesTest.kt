package com.mks.hackerspaces.data.catalog

import com.mks.hackerspaces.data.labs.Lab
import com.mks.hackerspaces.data.model.SpaceStatus
import com.mks.hackerspaces.ui.explore.ExploreFilter
import com.mks.hackerspaces.ui.explore.PlaceKind
import com.mks.hackerspaces.ui.explore.filtered
import com.mks.hackerspaces.ui.explore.forSources
import com.mks.hackerspaces.ui.space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcesTest {
    private val both = space(
        "Both", url = "https://both.example/api", open = true, lat = 40.0, lon = -3.0, website = "https://both.example",
    )
    private val apiOnly = space("Api only", url = "https://api.example/api", open = false)
    private val twin = Lab(1, "both", "Both", city = "Madrid", countryCode = "ES", lat = 40.0, lon = -3.0,
        links = listOf("https://both.example"), email = "info@both.example")
    private val labOnly = Lab(2, "lab", "Lab only", countryCode = "ES")
    private val catalog = CatalogBuilder().build(listOf(both, apiOnly), listOf(twin, labOnly))

    private fun ids(sources: Sources) = catalog.visible(sources).map { it.url }.toSet()

    @Test
    fun `a place in both sources stays while one of them is on`() {
        assertEquals(setOf(both.url, apiOnly.url, "fablabs:2"), ids(Sources()))
        assertEquals(setOf(both.url, apiOnly.url), ids(Sources(fablabs = false)))
        assertEquals(setOf(both.url, "fablabs:2"), ids(Sources(spaceApi = false)))
    }

    @Test
    fun `with only fablabs it is a fablab without status, with the same identity`() {
        val place = catalog.visible(Sources(spaceApi = false)).single { it.url == both.url }
        assertEquals(false, place.publishesStatus)
        assertEquals(SpaceStatus.UNKNOWN, place.status)
        assertEquals(twin, place.lab)
        assertEquals("Madrid", place.city)
    }

    @Test
    fun `with only SpaceAPI nothing from fablabs is left`() {
        val place = catalog.visible(Sources(fablabs = false)).single { it.url == both.url }
        assertNull(place.lab)
        assertNull(place.data?.contact?.email)
        assertTrue(place.publishesStatus)
    }

    @Test
    fun `followed places are found in full whatever the sources`() {
        assertTrue(catalog["fablabs:2"] != null)
        assertTrue(catalog[both.url]!!.publishesStatus)
        assertEquals(both.url, catalog["fablabs:1"]?.url)
    }

    @Test
    fun `the type filter has both kinds for a place in both, and nothing to filter with one source`() {
        val places = catalog.visible(Sources())
        fun names(kind: PlaceKind) = places.filtered(ExploreFilter(kind = kind), emptySet()).map { it.name }.toSet()
        assertEquals(setOf("Both", "Api only"), names(PlaceKind.HACKERSPACE))
        assertEquals(setOf("Both", "Lab only"), names(PlaceKind.FABLAB))

        val filter = ExploreFilter(kind = PlaceKind.HACKERSPACE)
        assertEquals(filter, filter.forSources(Sources()))
        assertEquals(ExploreFilter(), filter.forSources(Sources(spaceApi = false)))
        assertEquals(ExploreFilter(), filter.forSources(Sources(fablabs = false)))
    }

    @Test
    fun `the last source cannot be turned off`() {
        val onlyApi = Sources().with(fablabs = false)
        assertEquals(Sources(spaceApi = true, fablabs = false), onlyApi)
        assertEquals(onlyApi, onlyApi.with(spaceApi = false))
        assertEquals(Sources(), onlyApi.with(fablabs = true))
    }
}
