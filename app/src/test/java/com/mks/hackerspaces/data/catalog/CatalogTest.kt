package com.mks.hackerspaces.data.catalog

import com.mks.hackerspaces.data.labs.Lab
import com.mks.hackerspaces.data.model.Contact
import com.mks.hackerspaces.data.model.Feed
import com.mks.hackerspaces.data.model.Feeds
import com.mks.hackerspaces.ui.space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {
    private val api = space(
        "MakeSpace Madrid", url = "https://api.example/madrid", open = true, lat = 40.4617, lon = -3.7043,
        website = "https://makespacemadrid.org",
    )
    private val same = Lab(
        1, "makespacemadrid", "Makespace Madrid", city = "Madrid", countryCode = "ES", postalCode = "28000",
        address = "Calle Falsa 1", lat = 40.4617, lon = -3.7043, email = "info@example.org",
        links = listOf("http://makespacemadrid.org", "http://wiki.example.org"),
    )
    private val other = Lab(2, "other", "Other lab", city = "BARCELONA", countryCode = "ES", links = listOf("https://facebook.com/x"))

    @Test
    fun `a place in both sources appears once, SpaceAPI first and completed`() {
        val catalog = CatalogBuilder().build(listOf(api), listOf(same, other))
        assertEquals(listOf("https://api.example/madrid", "fablabs:2"), catalog.places.map { it.url })
        val merged = catalog.places.first()
        assertEquals("MakeSpace Madrid", merged.name)
        assertTrue(merged.publishesStatus)
        assertEquals(api.status, merged.status)
        assertEquals(same, merged.lab)
        assertEquals("Madrid", merged.city)
        assertEquals("ES", merged.country)
        assertEquals("Calle Falsa 1, 28000 Madrid", merged.data?.location?.address)
        assertEquals("info@example.org", merged.data?.contact?.email)
        assertEquals("https://makespacemadrid.org", merged.data?.website)
        assertEquals(listOf("http://wiki.example.org"), merged.data?.links?.map { it.url })
        // The lab's identity leads to the space
        assertEquals(mapOf("fablabs:1" to "https://api.example/madrid"), catalog.merged)
        assertEquals(merged, catalog["fablabs:1"])
    }

    @Test
    fun `a profile already given as contact or feed is not repeated as a link`() {
        val published = api.copy(
            data = api.data!!.copy(
                contact = Contact(twitter = "@Make", instagram = "https://instagram.com/make/"),
                feeds = Feeds(wiki = Feed(null, "https://wiki.example.org/")),
            ),
        )
        val lab = same.copy(
            links = listOf(
                "https://twitter.com/@Make", "http://www.instagram.com/make", "http://wiki.example.org",
                "https://facebook.com/make",
            ),
        )
        val merged = CatalogBuilder().build(listOf(published.copy(data = published.data!!)), listOf(lab.copy(name = api.name)))
        assertEquals(listOf("https://facebook.com/make"), merged.places.single().data?.links?.map { it.url })
    }

    @Test
    fun `what SpaceAPI publishes is not replaced`() {
        val published = api.copy(data = api.data!!.copy(location = api.data.location!!.copy(address = "Other street, Madrid")))
        val merged = CatalogBuilder().build(listOf(published), listOf(same)).places.single()
        assertEquals("Other street, Madrid", merged.data?.location?.address)
    }

    @Test
    fun `a fablab only listed has no status and no homepage made of a profile`() {
        val catalog = CatalogBuilder().build(emptyList(), listOf(other))
        val lab = catalog.places.single()
        assertEquals(false, lab.publishesStatus)
        assertEquals("Barcelona", lab.city)
        assertNull(lab.data?.website)
        assertEquals(listOf("https://facebook.com/x"), lab.data?.links?.map { it.url })
    }

    @Test
    fun `without labs, or while they load, SpaceAPI is all there`() {
        val builder = CatalogBuilder()
        assertEquals(false, builder.build(listOf(api), null).labsLoaded)
        assertEquals(listOf(api.url), builder.build(listOf(api), null).places.map { it.url })
        assertEquals(listOf(api.url), builder.build(listOf(api), emptyList()).places.map { it.url })
        // And the labs arrive later
        assertEquals(2, builder.build(listOf(api), listOf(same, other)).places.size)
    }
}
