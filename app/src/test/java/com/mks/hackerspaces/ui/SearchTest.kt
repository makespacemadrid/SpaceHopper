package com.mks.hackerspaces.ui

import com.mks.hackerspaces.data.catalog.CatalogBuilder
import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.data.catalog.cityFromAddress
import com.mks.hackerspaces.data.catalog.cleanCity
import com.mks.hackerspaces.data.catalog.knownCity
import com.mks.hackerspaces.data.labs.Lab
import com.mks.hackerspaces.ui.explore.ExploreFilter
import com.mks.hackerspaces.ui.explore.PlaceFilter
import com.mks.hackerspaces.ui.explore.PlaceIndex
import com.mks.hackerspaces.ui.explore.filtered
import com.mks.hackerspaces.ui.map.Framing
import com.mks.hackerspaces.ui.map.placeFraming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private val places = CatalogBuilder().build(
        listOf(
            space("MakeSpace Madrid", url = "a", address = "Calle Ruiz Palacios 7, 28039 Madrid, Spain"),
            space("xHain", url = "b", address = "Grünberger Str. 16, 10243 Berlin, Germany"),
            space("MuCCC", url = "c", address = "Schleißheimer Str. 39, 80797 München, Germany"),
            space("Lodz", url = "d", address = "Zielona 30, Łódź, Poland"),
        ),
        listOf(
            Lab(1, "a", "Fab Lab Madrid CEU", city = "Madrid", countryCode = "ES"),
            Lab(2, "b", "FabLab Kamp", city = "Munich", countryCode = "DE"),
            Lab(3, "c", "Fablab Leon", city = "León", countryCode = "ES", address = "Avenida de Madrid 3"),
            Lab(4, "d", "Lab Córdoba", city = "Córdoba", countryCode = "AR"),
        ),
    ).places

    private fun search(query: String) = places.filtered(ExploreFilter(query = query), emptySet()).map { it.name }.toSet()

    @Test
    fun `finds by city with and without accents and in capitals, in both sources`() {
        assertEquals(setOf("xHain"), search("BERLIN"))
        assertEquals(setOf("Lab Córdoba"), search("cordoba"))
        assertEquals(setOf("Lodz"), search("lodz"))
        assertEquals(setOf("MuCCC", "FabLab Kamp"), search("münchen"))
        assertEquals(setOf("MuCCC", "FabLab Kamp"), search("Munich"))
    }

    @Test
    fun `finds by country in Spanish and English, in both sources`() {
        val german = setOf("xHain", "MuCCC", "FabLab Kamp")
        assertEquals(german, search("alemania"))
        assertEquals(german, search("Germany"))
        assertTrue(search("españa").containsAll(listOf("MakeSpace Madrid", "Fab Lab Madrid CEU", "Fablab Leon")))
    }

    @Test
    fun `every word must match, each in any field`() {
        assertEquals(setOf("Fab Lab Madrid CEU", "Fablab Leon"), search("fab madrid"))
        assertEquals(setOf("xHain"), search("berlin alemania"))
        assertEquals(setOf("MakeSpace Madrid"), search("palacios, spain"))
        assertTrue(search("berlin españa").isEmpty())
    }

    @Test
    fun `suggests countries and cities with how many places each has`() {
        val index = PlaceIndex(places)
        val munich = index.suggest("mun").single()
        assertEquals(2, munich.count)
        assertEquals("DE", (munich.place as PlaceFilter.City).country)
        val germany = index.suggest("aleman").single()
        assertEquals(PlaceFilter.Country("DE"), germany.place)
        assertEquals(3, germany.count)
        assertEquals(listOf("Madrid" to 2), index.suggest("madr").map { (it.place as PlaceFilter.City).name to it.count })
        assertTrue(index.suggest("m").isEmpty())
    }

    @Test
    fun `a chosen city or country filters the list`() {
        val munich = PlaceIndex(places).suggest("muni").single().place
        assertEquals(
            setOf("MuCCC", "FabLab Kamp"),
            places.filtered(ExploreFilter(place = munich), emptySet()).map { it.name }.toSet(),
        )
        assertEquals(3, places.filtered(ExploreFilter(place = PlaceFilter.Country("DE")), emptySet()).size)
    }

    @Test
    fun `the city is deduced from an address only when it is clear`() {
        fun city(address: String, country: String? = null, vararg known: String) =
            cityFromAddress(address, country, known.map { knownCity(country!!, it) }.toSet())
        assertEquals("Offenburg", city("Hauptstraße 1, 77652 Offenburg, Germany"))
        assertEquals("Amsterdam", city("Eerste Schinkelstraat 16, 1075 TX Amsterdam, The Netherlands"))
        assertEquals("Seattle", city("4534 1/2 University Way NE, Seattle, WA 98105, US"))
        assertEquals("Leeds", city("Sheepscar Street South, Leeds LS7 1AD"))
        assertEquals("Malmö", city("Lundavägen 12, 212 18 Malmö, Sweden"))
        assertEquals("Zürich", city("Neue Hard 12, CH-8005 Zürich, Switzerland"))
        assertEquals("München", city("Heßstrasse 90, München, Germany", "DE", "Munich"))
        // Nothing to go by
        assertNull(city("Heßstrasse 90, München, Germany", "DE"))
        assertNull(city("2201 Marconi Road, USA", "US"))
        assertNull(city("Space"))
    }

    @Test
    fun `cities as fablabs_io writes them are tidied`() {
        assertEquals("Madrid", cleanCity("MADRID "))
        assertEquals("Lima", cleanCity("Lima / Lima / Santa Anita"))
        assertNull(cleanCity("Praha 3 - Žižkov"))
        assertEquals("Santurtzi", cleanCity("Santurtzi ( Antes Bermeo)"))
        assertNull(cleanCity("6th of October City"))
    }

    @Test
    fun `the map frames a country without its far away outliers`() {
        val spain = (0..20).map { Coordinates(40.0 + it * 0.1, -3.0) } + Coordinates(-21.0, 55.0)
        val bounds = placeFraming(spain) as Framing.Bounds
        assertEquals(40.0, bounds.south, 0.01)
        assertEquals(42.0, bounds.north, 0.01)
        assertEquals(Framing.Camera(1.0, 2.0, Framing.CITY_ZOOM), placeFraming(listOf(Coordinates(1.0, 2.0))))
        assertNull(placeFraming(emptyList()))
    }
}
