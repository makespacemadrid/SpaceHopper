package com.mks.hackerspaces

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpaceApiParserTest {

    private fun parse(json: String, url: String = "https://example.org/spaceapi.json") =
        SpaceApiParser.parse(JsonParser.parseString(json), url)

    @Test
    fun `parses a spec compliant v14 endpoint`() {
        val space = parse(
            """
            {
              "api_compatibility": ["14"],
              "space": "Test Space",
              "logo": "https://example.org/logo.png",
              "location": {"address": "Street 1", "lat": 40.4, "lon": -3.7},
              "state": {
                "open": true,
                "lastchange": 1700000000,
                "icon": {"open": "https://example.org/open.png", "closed": "https://example.org/closed.png"}
              },
              "sensors": {"temperature": [{"value": 21.5, "unit": "°C", "location": "Lab"}]}
            }
            """
        )
        assertEquals("Test Space", space.space)
        assertEquals(SpaceStatus.OPEN, space.status)
        assertEquals(1700000000L, space.state?.lastChange)
        assertEquals("https://example.org/open.png", space.state?.icon?.open)
        assertEquals(40.4, space.location?.lat!!, 0.0)
        assertEquals(21.5, space.sensors?.temperature?.single()?.value!!, 0.0)
    }

    @Test
    fun `malformed optional fields do not break the status`() {
        val space = parse(
            """
            {
              "space": "Messy",
              "state": {"open": "false", "lastchange": "1700000000.0"},
              "location": {"lat": "not a number"},
              "sensors": {"temperature": {"value": 20}, "humidity": "broken"},
              "contact": []
            }
            """
        )
        assertEquals(SpaceStatus.CLOSED, space.status)
        assertEquals(1700000000L, space.state?.lastChange)
        assertNull(space.location?.lat)
        assertEquals(20.0, space.sensors?.temperature?.single()?.value!!, 0.0)
        assertNull(space.sensors.humidity)
        assertNull(space.contact)
    }

    @Test
    fun `legacy top level open and relative icons are supported`() {
        val space = parse(
            """{"space": "Old", "open": true, "icon": {"open": "img/open.png", "closed": "/img/closed.png"}}""",
            url = "http://old.example.org/api/status.json"
        )
        assertEquals(SpaceStatus.OPEN, space.status)
        assertEquals("http://old.example.org/api/img/open.png", space.state?.icon?.open)
        assertEquals("http://old.example.org/img/closed.png", space.state?.icon?.closed)
    }

    @Test
    fun `missing open flag means unknown status`() {
        assertEquals(SpaceStatus.UNKNOWN, parse("""{"space": "X", "state": {"open": null}}""").status)
        assertEquals(SpaceStatus.UNKNOWN, parse("""{"space": "X"}""").status)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `response without name is rejected`() {
        parse("""{"state": {"open": true}}""")
    }
}
