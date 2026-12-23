package com.mks.hackerspaces.data

import com.google.gson.JsonParser
import com.mks.hackerspaces.data.model.SpaceStatus
import com.mks.hackerspaces.data.model.status
import com.mks.hackerspaces.data.remote.AggregateParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
        assertTrue(space.sensors.humidity.isEmpty())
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

    @Test
    fun `root coordinates and ext variants are used as fallback`() {
        val space = parse(
            """
            {"space": "Ext", "lat": 1.5, "lon": "2.5", "lastchange": 5, "open": true,
             "contact": {"ext_discord": "https://discord.gg/x", "jabber": "room@example.org"},
             "sensors": {"ext_carbondioxide": [{"value": 400}], "door_locked": [{"value": true}]}}
            """
        )
        assertEquals(1.5, space.location!!.lat!!, 0.0)
        assertEquals(2.5, space.location.lon!!, 0.0)
        assertEquals(5L, space.state?.lastChange)
        assertEquals("https://discord.gg/x", space.contact?.discord)
        assertEquals("room@example.org", space.contact?.xmpp)
        assertEquals(400.0, space.sensors?.carbonDioxide?.single()?.value!!, 0.0)
        assertEquals(1.0, space.sensors.doorLocked?.single()?.value!!, 0.0)
    }

    @Test
    fun `wrong types in the newer fields are ignored`() {
        val space = parse(
            """
            {"space": "Broken", "state": {"open": true, "message": {"a": 1}},
             "feeds": [], "links": "nope", "projects": [1, {}, null, "https://p.example.org"],
             "membership_plans": [null, 3], "cam": {}, "events": [{"timestamp": "x"}],
             "location": {"areas": "big", "lat": 900}, "sensors": [1, 2]}
            """
        )
        assertEquals(SpaceStatus.OPEN, space.status)
        assertNull(space.state?.message)
        assertNull(space.feeds)
        assertNull(space.location)
        assertNull(space.sensors)
        assertTrue(space.links.isEmpty())
        assertEquals(listOf("1", "https://p.example.org"), space.projects)
    }

    /** Trimmed and anonymised copy of a real https://api.spaceapi.io/ response (2026-12-23). */
    @Test
    fun `parses the real aggregator sample`() {
        val json = javaClass.getResourceAsStream("/aggregate-sample.json")!!.reader().use(JsonParser::parseReader)
        val entries = AggregateParser.parse(json)
        assertEquals(json.asJsonArray.size(), entries.size)
        assertTrue(entries.all { it.lastSeen != null })
        assertTrue(entries.any { it.data == null })

        val spaces = entries.filter { it.data != null }.map { SpaceApiParser.parse(it.data!!, it.url) }
        assertEquals(entries.count { it.data != null }, spaces.size)
        fun published(what: String, block: (com.mks.hackerspaces.data.model.SpaceApi) -> Boolean) =
            assertTrue("$what was not parsed from the sample", spaces.any(block))

        published("state.message") { it.state?.message != null }
        published("trigger_person") { it.state?.triggerPerson != null }
        published("mastodon") { it.contact?.mastodon != null }
        published("matrix") { it.contact?.matrix != null }
        published("irc") { it.contact?.irc != null }
        published("ml") { it.contact?.mailingList != null }
        published("facebook") { it.contact?.facebook != null }
        published("telegram") { it.contact?.telegram != null }
        published("discord") { it.contact?.discord != null }
        published("xmpp") { it.contact?.xmpp != null }
        published("calendar") { it.feeds?.calendar != null }
        published("blog") { it.feeds?.blog != null }
        published("wiki") { it.feeds?.wiki != null }
        published("links") { it.links.isNotEmpty() }
        published("projects") { it.projects.isNotEmpty() }
        published("membership_plans") { it.membershipPlans.isNotEmpty() }
        published("linked_spaces") { it.linkedSpaces.isNotEmpty() }
        published("cam") { it.cams.isNotEmpty() }
        published("events") { it.events.isNotEmpty() }
        published("timezone") { it.location?.timezone != null }
        published("country_code") { it.location?.countryCode != null }
        published("hint") { it.location?.hint != null }
        published("areas") { it.location?.areas?.isNotEmpty() == true }
        published("people_now_present") { it.sensors?.peopleNowPresent?.isNotEmpty() == true }
        published("total_member_count") { it.sensors?.totalMemberCount?.isNotEmpty() == true }
        published("door_locked") { it.sensors?.doorLocked?.any { s -> s.value != null } == true }
        published("barometer") { it.sensors?.barometer?.isNotEmpty() == true }
        published("carbondioxide") { it.sensors?.carbonDioxide?.isNotEmpty() == true }
        published("beverage_supply") { it.sensors?.beverageSupply?.isNotEmpty() == true }
        published("network_connections") { it.sensors?.networkConnections?.isNotEmpty() == true }
        published("power_generation") { it.sensors?.powerGeneration?.isNotEmpty() == true }
        assertNotNull(spaces.first().space)
    }
}
