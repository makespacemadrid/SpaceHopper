package com.mks.hackerspaces.data

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.mks.hackerspaces.data.local.SnapshotStore
import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.data.model.SpaceStatus
import com.mks.hackerspaces.data.remote.AggregateResponse
import com.mks.hackerspaces.data.remote.SpaceRemote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

private class FakeRemote : SpaceRemote {
    /** Null means that server is down (or there is no network at all). */
    var aggregate: AggregateResponse? = null
    var directory: Map<String, String>? = null
    val spaces = mutableMapOf<String, JsonElement>()
    var aggregateCalls = 0
    val spaceCalls = mutableListOf<String>()

    override suspend fun aggregate(): AggregateResponse {
        aggregateCalls++
        return aggregate ?: throw IOException("offline")
    }

    override suspend fun directory() = directory ?: throw IOException("offline")

    override suspend fun space(url: String, unsafeSsl: Boolean): JsonElement {
        spaceCalls += url
        return spaces[url] ?: throw IOException("offline")
    }
}

class SpaceRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private val remote = FakeRemote()
    private var now = NOW

    private val file: File by lazy { File(folder.root, "spaces.json") }

    /** A new instance is what a restart of the app sees. */
    private fun repository() = SpaceRepository(
        store = SnapshotStore(file, Dispatchers.Unconfined),
        remote = remote,
        unsafeSsl = { false },
        followed = { emptySet() },
        clock = { now },
        compute = Dispatchers.Unconfined,
    )

    private fun online() {
        remote.aggregate = response(entry(A, doc("Alpha", true), NOW), entry(B, doc("Beta", false), NOW))
    }

    private fun offline() {
        remote.aggregate = null
        remote.directory = null
        remote.spaces.clear()
    }

    @Test
    fun `after a restart without network the last data is there, with its age`() = runBlocking {
        online()
        repository().sync()
        offline()
        now += 2 * 60 * MINUTE

        val restarted = repository()
        val before = restarted.directory.first()
        assertEquals(listOf("Alpha", "Beta"), before.map { it.name })
        assertEquals(SpaceStatus.OPEN, before.first().status)
        assertEquals(NOW, before.first().dataAt)
        assertEquals(Freshness.STALE, before.first().freshness)
        assertNotNull(before.first().data?.location)

        restarted.sync()
        assertEquals("offline", restarted.sync.value.error)
        assertEquals(NOW, restarted.sync.value.syncedAt)
        assertEquals(2, restarted.directory.first().size)

        assertTrue(restarted.refresh(A).isFailure)
        val failed = restarted.spaces.first().getValue(A)
        assertTrue(failed.refreshFailed)
        assertEquals(SpaceStatus.OPEN, failed.status)
    }

    @Test
    fun `a failed query counts as an attempt, also after a restart`() = runBlocking {
        val repository = repository()
        assertNull(repository.lastAttempt(A))
        repository.refresh(A)
        now += MINUTE
        assertEquals(NOW, repository().lastAttempt(A))
    }

    @Test
    fun `first run with nothing at all reports the error`() = runBlocking {
        val repository = repository()
        repository.sync()
        assertEquals("offline", repository.sync.value.error)
        assertNull(repository.sync.value.syncedAt)
        assertTrue(repository.directory.first().isEmpty())
    }

    @Test
    fun `first run with the aggregator down still lists the directory`() = runBlocking {
        remote.directory = mapOf("Alpha" to A)
        val repository = repository()
        repository.sync()
        assertEquals("offline", repository.sync.value.error)
        assertEquals(listOf("Alpha"), repository.directory.first().map { it.name })
    }

    @Test
    fun `an empty aggregate does not wipe the stored data`() = runBlocking {
        online()
        val repository = repository()
        repository.sync()
        remote.aggregate = response()
        repository.sync(force = true)
        assertNotNull(repository.sync.value.error)
        assertEquals(2, repository.directory.first().size)
    }

    @Test
    fun `the aggregate is only downloaded again when old or forced`() = runBlocking {
        online()
        val repository = repository()
        repository.sync()
        repository.sync()
        assertEquals(1, remote.aggregateCalls)
        repository.sync(force = true)
        now += 6 * MINUTE
        repository.sync()
        assertEquals(3, remote.aggregateCalls)
    }

    @Test
    fun `recent data spares the direct request, old or forced does not`() = runBlocking {
        online()
        remote.spaces[A] = doc("Alpha", false)
        val repository = repository()
        repository.sync()

        repository.refresh(A, maxAgeMs = 3 * MINUTE)
        assertTrue(remote.spaceCalls.isEmpty())

        now += 4 * MINUTE
        val space = repository.refresh(A, maxAgeMs = 3 * MINUTE).getOrThrow()
        assertEquals(listOf(A), remote.spaceCalls)
        assertEquals(SpaceStatus.CLOSED, space.status)
        // The same flow the screens observe, detail included, carries the new data
        assertEquals(SpaceStatus.CLOSED, repository.spaces.first().getValue(A).status)
    }

    @Test
    fun `a page that is not SpaceAPI counts as a failure`() = runBlocking {
        online()
        remote.spaces[A] = JsonParser.parseString("""{"error": "maintenance"}""")
        val repository = repository()
        repository.sync()
        assertTrue(repository.refresh(A).isFailure)
        assertEquals("Alpha", repository.spaces.first().getValue(A).name)
    }

    @Test
    fun `a favorite fablab is never queried nor stored`() = runBlocking {
        online()
        val repository = repository()
        repository.sync()
        assertTrue(repository.refresh("fablabs:1").isFailure)
        repository.refreshAll(listOf("fablabs:1", "fablabs:2"))
        assertTrue(remote.spaceCalls.isEmpty())
        assertNull(repository.lastAttempt("fablabs:1"))
        assertEquals(setOf(A, B), repository.spaces.first().keys)
    }

    @Test
    fun `with SpaceAPI turned off the lists are not downloaded but followed spaces are`() = runBlocking {
        online()
        remote.spaces[A] = doc("Alpha", true)
        val repository = SpaceRepository(
            store = SnapshotStore(file, Dispatchers.Unconfined), remote = remote, unsafeSsl = { false },
            followed = { emptySet() }, clock = { now }, compute = Dispatchers.Unconfined, enabled = { false },
        )
        repository.sync(force = true)
        assertEquals(0, remote.aggregateCalls)
        assertNull(repository.sync.value.error)
        assertTrue(repository.refresh(A).isSuccess)
    }

    @Test
    fun `a damaged cache file is ignored and rewritten`() = runBlocking {
        file.writeText("""{"version": 1, "spaces": [{"url""")
        online()
        repository().sync()
        assertEquals(2, repository().directory.first().size)
    }
}
