package com.mks.hackerspaces.ui

import com.mks.hackerspaces.data.model.SensorValue
import com.mks.hackerspaces.data.model.Sensors
import com.mks.hackerspaces.ui.detail.ContactKind
import com.mks.hackerspaces.ui.detail.SensorKind
import com.mks.hackerspaces.ui.detail.contactUri
import com.mks.hackerspaces.ui.detail.geoUri
import com.mks.hackerspaces.ui.detail.safeUri
import com.mks.hackerspaces.ui.detail.sensorReadings
import com.mks.hackerspaces.ui.detail.tel
import com.mks.hackerspaces.ui.detail.webImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class SafeLinksTest {
    @Test
    fun `only harmless schemes are opened`() {
        listOf(
            "javascript:alert(1)", "JavaScript:alert(1)", "intent://x#Intent;scheme=y;end", "file:///data/data/x",
            "content://sms", "data:text/html,x", "market://details?id=x", "sms:123", "http:foo", "https://", "https:///etc",
            "ht tp://x.org", "https://x.org/\nfoo", "", "just words", "/relative/path",
        ).forEach { assertNull(it, safeUri(it)) }
        assertEquals("https://x.org/a?b=1", safeUri(" HTTPS://x.org/a?b=1 "))
        assertEquals("https://x.org/e.ics", safeUri("webcal://x.org/e.ics"))
        assertEquals("https://dc.wak-lab.org", safeUri("dc.wak-lab.org"))
        assertEquals("irc://irc.libera.chat/luxeria", safeUri("irc://irc.libera.chat/luxeria"))
        assertEquals("mailto:a@b.de", safeUri("mailto:a@b.de?body=hi&attach=/sdcard/x"))
    }

    @Test
    fun `phone numbers can't carry dialler codes`() {
        assertEquals("tel:+4122566018", tel("+41 22 566 018"))
        assertNull(tel("*#06#"))
        assertNull(tel("+1 555;ext=1"))
        assertNull(safeUri("tel:*21*123#"))
    }

    @Test
    fun `contacts become links whatever way they are published`() {
        assertEquals("https://chaos.social/@cccfr", contactUri(ContactKind.MASTODON, "@cccfr@chaos.social"))
        assertEquals("https://chaos.social/@cccfr", contactUri(ContactKind.MASTODON, "https://chaos.social/@cccfr"))
        assertEquals("https://matrix.to/#/%23space:matrix.org", contactUri(ContactKind.MATRIX, "#space:matrix.org"))
        assertEquals("https://x.com/LuXeria_Luzern", contactUri(ContactKind.TWITTER, "@LuXeria_Luzern"))
        assertEquals("https://t.me/garoahc", contactUri(ContactKind.TELEGRAM, "@garoahc"))
        assertEquals("https://t.me/moztw_general", contactUri(ContactKind.TELEGRAM, "https://t.me/moztw_general"))
        assertEquals("https://www.instagram.com/segvaultspace", contactUri(ContactKind.INSTAGRAM, "segvaultspace"))
        assertEquals("mailto:list@lists.c3d2.de", contactUri(ContactKind.MAILING_LIST, "list@lists.c3d2.de"))
        assertEquals("xmpp:c3d2@chat.c3d2.de", contactUri(ContactKind.XMPP, "c3d2@chat.c3d2.de"))
        assertNull(contactUri(ContactKind.EMAIL, "ask at the door"))
        assertNull(contactUri(ContactKind.TWITTER, "javascript:alert(1)"))
        assertNull(contactUri(ContactKind.IRC, "#channel"))
    }

    @Test
    fun `a space name can't break the geo uri, and images only come from the web`() {
        assertEquals("geo:1.5,2.0?q=1.5,2.0(A%20%26%20B%20x%20)", geoUri(1.5, 2.0, "A & B(x)"))
        assertNull(webImage("file:///etc/hosts"))
        assertNull(webImage("content://media/1"))
        assertEquals("https://x.org/l.png", webImage("https://x.org/l.png"))
    }

    @Test
    fun `sensors get readable units`() {
        val readings = sensorReadings(
            Sensors(
                temperature = listOf(SensorValue(21.46, unit = "C", location = "Lab")),
                barometer = listOf(SensorValue(1000.0, unit = "hPA")),
                doorLocked = listOf(SensorValue(1.0, location = "Front")),
                peopleNowPresent = listOf(SensorValue(2.0, unit = "device(s)", names = listOf("ada"))),
                humidity = listOf(SensorValue(value = null)),
            ),
            Locale.US,
        )
        assertEquals(
            listOf(SensorKind.PEOPLE, SensorKind.DOOR, SensorKind.TEMPERATURE, SensorKind.PRESSURE),
            readings.map { it.kind },
        )
        assertEquals(listOf("2", null, "21.5 °C", "1,000 hPa"), readings.map { it.value })
        assertEquals(true, readings[1].locked)
        assertEquals("Lab", readings[2].where)
    }
}
