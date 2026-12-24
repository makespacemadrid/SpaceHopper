package com.mks.hackerspaces.data.labs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

private const val HOUR = 60 * 60 * 1000L
private const val DAY = 24 * HOUR

class LabsTest {
    @get:Rule val folder = TemporaryFolder()

    private fun sample() = parseLabs(javaClass.getResourceAsStream("/labs-sample.json")!!.reader())

    private var now = 100 * DAY
    private var response: LabResponse? = null
    private val etags = mutableListOf<String?>()
    private var followed = emptySet<String>()
    private val file by lazy { File(folder.root, "fablabs.json") }

    /** A new instance is what a restart of the app sees. */
    private fun store() = LabStore(file, Dispatchers.Unconfined)
    private fun repository(store: LabStore = store()) = LabRepository(
        store = store,
        remote = { etag -> etags += etag; response ?: throw IOException("offline") },
        followed = { followed },
        clock = { now },
    )

    @Test
    fun `keeps what the app uses and leaves out closed and planned labs`() {
        val labs = sample()
        assertEquals(listOf(1L, 4L, 5L), labs.map { it.id })
        val madrid = labs.first()
        assertEquals("fablabs:1", madrid.ref)
        assertEquals("https://www.fablabs.io/labs/makespacemadrid", madrid.page)
        assertEquals("ES", madrid.countryCode)
        assertEquals("Calle Falsa 1", madrid.address)
        assertEquals(40.46172, madrid.lat!!, 1e-9)
        assertEquals(listOf("https://twitter.com/example", "http://makespacemadrid.org"), madrid.links)
        // No position: still searchable
        assertNull(labs[1].lat)
        assertNull(labs[2].lat)
        assertNull(labs[2].city)
    }

    @Test
    fun `descriptions become plain text`() {
        val madrid = sample().first()
        assertEquals("Espacio maker & taller", madrid.blurb)
        assertEquals("Quiénes somos\nUn taller con web y alert(1)\n\ncita", madrid.description)
        assertNull(plainText("<br/>  "))
        assertEquals("a < b", plainText("a &lt; b"))
        assertEquals("abcde…", plainText("abcdefgh", maxLength = 5))
    }

    @Test
    fun `the list survives a restart and is not asked for again in a week`() = runBlocking {
        response = LabResponse.Labs(sample(), "W/\"1\"")
        repository().refreshIfDue()
        assertEquals(sample(), store().read().labs)

        response = null
        now += 6 * DAY
        repository().refreshIfDue()
        assertEquals(listOf<String?>(null), etags)

        now += 2 * DAY
        response = LabResponse.NotModified
        repository().refreshIfDue()
        assertEquals(listOf(null, "W/\"1\""), etags)
        assertEquals(now, store().read().checkedAt)
        assertEquals(3, repository().labs.first().size)
    }

    @Test
    fun `with fablabs turned off nothing is downloaded and what is stored stays`() = runBlocking {
        response = LabResponse.Labs(sample(), null)
        repository().refreshIfDue()
        now += 30 * DAY
        LabRepository(store(), { error("asked") }, { emptySet() }, { now }, enabled = { false }).refreshIfDue()
        assertEquals(3, store().read().labs.size)
    }

    @Test
    fun `a failure keeps what there was and waits before trying again`() = runBlocking {
        response = LabResponse.Labs(sample(), null)
        repository().refreshIfDue()
        response = null
        now += 8 * DAY
        val store = store()
        repository(store).refreshIfDue()
        repository(store).refreshIfDue()
        assertEquals(2, etags.size)
        assertEquals(3, store.read().labs.size)
        now += 2 * HOUR
        repository(store).refreshIfDue()
        assertEquals(3, etags.size)
    }

    @Test
    fun `with nothing stored it tries again as soon as the network may be back`() = runBlocking {
        repository().refreshIfDue()
        response = LabResponse.Labs(sample(), null)
        now += 2 * 60 * 1000L
        repository().refreshIfDue()
        assertEquals(3, store().read().labs.size)
    }

    @Test
    fun `a truncated list is rejected`() = runBlocking {
        response = LabResponse.Labs(sample(), null)
        repository().refreshIfDue()
        response = LabResponse.Labs(sample().take(0), null)
        now += 8 * DAY
        repository().refreshIfDue()
        assertEquals(3, store().read().labs.size)
    }

    @Test
    fun `a favorite stays when fablabs_io drops it`() = runBlocking {
        response = LabResponse.Labs(sample(), null)
        repository().refreshIfDue()
        followed = setOf("fablabs:4")
        response = LabResponse.Labs(sample().filter { it.id == 1L || it.id == 5L }, null)
        now += 8 * DAY
        repository().refreshIfDue()
        assertEquals(setOf(1L, 4L, 5L), store().read().labs.map { it.id }.toSet())
    }

    @Test
    fun `a damaged file is downloaded again, without its etag`() = runBlocking {
        file.writeText("{\"version\": 1, \"labs\": [{")
        response = LabResponse.Labs(sample(), null)
        repository().refreshIfDue()
        assertEquals(3, store().read().labs.size)
        assertTrue(isLabRef("fablabs:1"))
        assertFalse(isLabRef("https://example.org/fablabs:1"))
    }
}
