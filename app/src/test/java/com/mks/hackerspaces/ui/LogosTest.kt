package com.mks.hackerspaces.ui

import com.google.gson.JsonParser
import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.data.labs.Lab
import com.mks.hackerspaces.data.model.SpaceApi
import com.mks.hackerspaces.ui.map.ClusterTap
import com.mks.hackerspaces.ui.map.LogoQueue
import com.mks.hackerspaces.ui.map.OnScreen
import com.mks.hackerspaces.ui.map.Plate
import com.mks.hackerspaces.ui.map.Hit
import com.mks.hackerspaces.ui.map.clusterTap
import com.mks.hackerspaces.ui.map.hit
import com.mks.hackerspaces.ui.map.decodableSize
import com.mks.hackerspaces.ui.map.logoImage
import com.mks.hackerspaces.ui.map.mapLogo
import com.mks.hackerspaces.ui.map.plateFor
import com.mks.hackerspaces.ui.map.readAtMost
import com.mks.hackerspaces.ui.map.spacesGeoJson
import com.mks.hackerspaces.ui.map.underFinger
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LOGO = "https://example.org/logo.png"

private fun withLogo(logo: String?, url: String = "u", lab: Lab? = null) = space(url = url, lat = 1.0, lon = 2.0)
    .copy(data = SpaceApi("s", logo = logo, location = space(lat = 1.0, lon = 2.0).data?.location), lab = lab)

class LogosTest {
    @Test
    fun `only a SpaceAPI space shows the web logo it publishes`() {
        assertEquals(LOGO, mapLogo(withLogo(LOGO)))
        assertEquals("http://example.org/l.svg", mapLogo(withLogo("http://example.org/l.svg")))
        assertNull(mapLogo(withLogo(null)))
        assertNull(mapLogo(withLogo("file:///sdcard/x.png")))
        assertNull(mapLogo(withLogo(LOGO, url = "fablabs:1")))
        assertNull(mapLogo(withLogo(LOGO).copy(listedOnly = true)))
    }

    @Test
    fun `a fablabs avatar is never fetched, even on a merged space without logo`() {
        val lab = Lab(id = 1, slug = "s", name = "s", avatar = LOGO)
        assertNull(mapLogo(withLogo(LOGO, lab = lab)))
        assertEquals("https://example.org/own.png", mapLogo(withLogo("https://example.org/own.png", lab = lab)))
    }

    @Test
    fun `the geojson names the logo marker of each state`() {
        val json = JsonParser.parseString(spacesGeoJson(listOf(withLogo(LOGO), withLogo(null)))).asJsonObject
        val (with, without) = json.getAsJsonArray("features").map { it.asJsonObject.getAsJsonObject("properties") }
        assertEquals(LOGO, with["logo"].asString)
        assertEquals("UNKNOWN", with["state"].asString)
        assertEquals(logoImage(LOGO, MarkerState.UNKNOWN), with["logoImage"].asString)
        assertFalse(without.has("logo"))
        assertNotEquals(logoImage(LOGO, MarkerState.OPEN), logoImage(LOGO, MarkerState.STALE_OPEN))
    }

    @Test
    fun `a download over the limit is dropped, whether or not it says its length`() {
        fun source(size: Int) = Buffer().write(ByteArray(size))
        assertEquals(10, readAtMost(source(10), declared = 10, limit = 10)?.size)
        assertEquals(10, readAtMost(source(10), declared = -1, limit = 10)?.size)
        assertNull(readAtMost(source(11), declared = -1, limit = 10))
        assertNull(readAtMost(source(11), declared = 3, limit = 10))
        assertNull(readAtMost(source(1), declared = 11, limit = 10))
    }

    @Test
    fun `huge images are not decoded`() {
        assertTrue(decodableSize(4000, 4000))
        assertFalse(decodableSize(7999, 3124))
        assertFalse(decodableSize(100_000, 100_000))
        assertTrue(decodableSize(-1, -1)) // Vector: it says no size
    }

    @Test
    fun `light drawings on nothing go on a dark plate`() {
        val clear = 0x00000000
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        assertEquals(Plate.DARK, plateFor(intArrayOf(white, white, clear, clear)))
        assertEquals(Plate.LIGHT, plateFor(intArrayOf(black, black, clear, clear)))
        assertEquals(Plate.LIGHT, plateFor(intArrayOf(white, white, white, black))) // Its own background
        assertNull(plateFor(intArrayOf(clear, clear)))
    }

    @Test
    fun `only logos in view are asked for, a few at a time, and failures once`() {
        val queue = LogoQueue(atOnce = 2)
        assertEquals(listOf("a", "b"), queue.show(listOf("a", "a", "b", "c", "d")))
        assertEquals(emptyList<String>(), queue.show(listOf("a", "b", "c", "d")))
        // The view moved: "c" and "d" are no longer wanted
        assertEquals(emptyList<String>(), queue.show(listOf("e", "f")))
        assertEquals(listOf("e"), queue.finished("a", ok = true))
        assertEquals(listOf("f"), queue.finished("b", ok = false))
        assertEquals(emptyList<String>(), queue.finished("e", ok = true))
        assertEquals(emptyList<String>(), queue.show(listOf("a", "b")))
        assertTrue(queue.hasFailed("b"))
        assertFalse(queue.hasFailed("a"))
        assertEquals(listOf("b"), queue.retry())
        assertFalse(queue.hasFailed("b"))
    }

    @Test
    fun `a tap means the nearest marker and those covering it`() {
        val markers = listOf(OnScreen("on", 0f, 0f), OnScreen("over", 10f, 0f), OnScreen("beside", 30f, 0f))
        assertEquals(listOf("on", "over"), underFinger(markers, 1f, 0f))
        assertEquals(listOf("beside"), underFinger(markers, 28f, 0f))
        assertEquals(emptyList<String>(), underFinger(markers, 100f, 0f))
    }

    @Test
    fun `tapping a group zooms until it splits, or lists what shares a spot`() {
        val madrid = Coordinates(40.4, -3.7)
        val toledo = Coordinates(39.86, -4.02)
        assertEquals(ClusterTap.Expand(5.5), clusterTap(5, listOf(madrid, toledo)))
        assertEquals(ClusterTap.ShowPlaces, clusterTap(7, listOf(madrid, toledo)))
        assertEquals(ClusterTap.ListPlaces, clusterTap(7, listOf(madrid, madrid)))
    }

    @Test
    fun `a marker and a group that overlap can both be tapped`() {
        val marker = listOf(OnScreen("space", 0f, 0f))
        val group = listOf(OnScreen("labs", 20f, 0f))
        assertEquals(Hit.Markers(listOf("space")), hit(marker, group, 2f, 0f))
        assertEquals(Hit.Group("labs"), hit(marker, group, 18f, 0f))
        // As near to both: the marker is the one drawn on top
        assertEquals(Hit.Markers(listOf("space")), hit(marker, group, 10f, 0f))
    }

    @Test
    fun `a group hidden under a marker is offered with it`() {
        val marker = listOf(OnScreen("space", 0f, 0f))
        val group = listOf(OnScreen("labs", 10f, 0f))
        assertEquals(Hit.Both(listOf("space"), "labs"), hit(marker, group, 0f, 0f))
    }

    @Test
    fun `a tap finds what is within reach`() {
        val marker = listOf(OnScreen("space", 100f, 0f))
        val group = listOf(OnScreen("labs", 0f, 0f))
        assertEquals(Hit.Group("labs"), hit(marker, group, 5f, 0f))
        assertEquals(Hit.Markers(listOf("space")), hit(marker, group, 95f, 0f))
        assertEquals(Hit.Nothing, hit(marker, group, 50f, 0f))
    }
}
