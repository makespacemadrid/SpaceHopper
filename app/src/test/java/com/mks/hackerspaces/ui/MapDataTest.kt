package com.mks.hackerspaces.ui

import com.google.gson.JsonParser
import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.ui.map.Framing
import com.mks.hackerspaces.ui.map.initialFraming
import com.mks.hackerspaces.ui.map.mapData
import com.mks.hackerspaces.ui.map.spacesGeoJson
import org.junit.Assert.assertEquals
import org.junit.Test

class MapDataTest {
    @Test
    fun `geojson has one point per placed space, with what the layers need`() {
        val json = JsonParser.parseString(
            spacesGeoJson(
                listOf(
                    space("open", url = "u1", open = true, lat = 50.0, lon = 8.0),
                    space("stale", url = "u2", open = true, freshness = Freshness.STALE, lat = 50.0, lon = 8.0),
                    space("closed", url = "u3", open = false, lat = -33.0, lon = 151.0),
                    space("unknown", url = "u4", lat = 1.0, lon = 2.0),
                    space("unplaced", url = "u5", open = true),
                )
            )
        ).asJsonObject
        assertEquals("FeatureCollection", json["type"].asString)
        val features = json.getAsJsonArray("features").map { it.asJsonObject }
        val properties = features.map { it.getAsJsonObject("properties") }
        assertEquals(listOf("u1", "u2", "u3", "u4"), properties.map { it["url"].asString })
        assertEquals(
            listOf("marker-open", "marker-stale_open", "marker-closed", "marker-unknown"),
            properties.map { it["marker"].asString },
        )
        assertEquals(listOf(1, 0, 0, 0), properties.map { it["open"].asInt })
        assertEquals(listOf(1, 0, 1, 0), properties.map { it["fresh"].asInt })
        assertEquals(listOf(1, 1, 1, 1), properties.map { it["status"].asInt })
        // GeoJSON order is longitude, latitude
        val coordinates = features[2].getAsJsonObject("geometry").getAsJsonArray("coordinates")
        assertEquals(151.0, coordinates[0].asDouble, 0.0)
        assertEquals(-33.0, coordinates[1].asDouble, 0.0)
    }

    @Test
    fun `a fablab does not count as closed and draws under the open ones`() {
        val json = JsonParser.parseString(spacesGeoJson(listOf(space(url = "fablabs:1", lat = 1.0, lon = 2.0))))
        val properties = json.asJsonObject.getAsJsonArray("features")[0].asJsonObject.getAsJsonObject("properties")
        assertEquals("marker-no_status", properties["marker"].asString)
        assertEquals(listOf(0, 0, 0, 0), listOf("open", "fresh", "status", "rank").map { properties[it].asInt })
    }

    @Test
    fun `spaces and fablabs have their own source, and one has both`() {
        val data = mapData(listOf(space(url = "fablabs:1", lat = 1.0, lon = 2.0), space("s", url = "u1", lat = 3.0, lon = 4.0)))
        fun urls(json: String) = JsonParser.parseString(json).asJsonObject.getAsJsonArray("features")
            .map { it.asJsonObject.getAsJsonObject("properties")["url"].asString }
        assertEquals(listOf("u1"), urls(data.spaces))
        assertEquals(listOf("fablabs:1"), urls(data.listed))
        assertEquals(listOf("u1", "fablabs:1"), urls(data.all))
    }

    @Test
    fun `the map opens where it was left, else on the favorites, else on Europe`() {
        val saved = Framing.Camera(1.0, 2.0, 3.0)
        val madrid = Coordinates(40.0, -3.0)
        assertEquals(saved, initialFraming(saved, listOf(madrid)))
        assertEquals(Framing.EUROPE, initialFraming(null, emptyList()))
        assertEquals(Framing.Camera(40.0, -3.0, Framing.CITY_ZOOM), initialFraming(null, listOf(madrid, madrid)))
        assertEquals(Framing.Bounds(40.0, -3.0, 52.0, 13.0), initialFraming(null, listOf(madrid, Coordinates(52.0, 13.0))))
    }
}
