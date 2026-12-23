package com.mks.hackerspaces.data

import com.mks.hackerspaces.data.local.Snapshot
import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.data.model.SpaceStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the aggregate and the spaces' own endpoints are combined. */
class MergeTest {

    private fun Snapshot.space(url: String, now: Long = NOW) = spaces.getValue(url).toSpace(now)

    private fun aggregate(
        current: Snapshot,
        open: Boolean?,
        seenAt: Long,
        now: Long = NOW,
        serverTime: Long = now,
        followed: Set<String> = emptySet(),
    ) = mergeAggregate(
        current,
        response(entry(A, open?.let { doc("A", it) }, seenAt), serverTime = serverTime),
        followed,
        now,
    )

    @Test
    fun `the aggregate fills an empty snapshot`() {
        val space = aggregate(Snapshot(), open = true, seenAt = NOW - MINUTE).space(A)
        assertEquals("A", space.name)
        assertEquals(SpaceStatus.OPEN, space.status)
        assertEquals(NOW - MINUTE, space.dataAt)
        assertEquals(Freshness.FRESH, space.freshness)
    }

    @Test
    fun `a newer direct answer wins over an older aggregate`() {
        val direct = mergeDirect(Snapshot(), A, doc("A", false), readAt = NOW - MINUTE)
        val merged = aggregate(direct, open = true, seenAt = NOW - 2 * MINUTE)
        assertEquals(SpaceStatus.CLOSED, merged.space(A).status)
        assertEquals(NOW - MINUTE, merged.space(A).dataAt)
    }

    @Test
    fun `a newer aggregate replaces an older direct answer`() {
        val direct = mergeDirect(Snapshot(), A, doc("A", false), readAt = NOW - 10 * MINUTE)
        val merged = aggregate(direct, open = true, seenAt = NOW - MINUTE)
        assertEquals(SpaceStatus.OPEN, merged.space(A).status)
    }

    @Test
    fun `an entry without data keeps what we had, with its own age`() {
        val first = aggregate(Snapshot(), open = true, seenAt = NOW - 40 * MINUTE)
        // lastSeen is recent although the space did not answer: it must not refresh the age
        val merged = aggregate(first, open = null, seenAt = NOW)
        val space = merged.space(A)
        assertEquals(SpaceStatus.OPEN, space.status)
        assertEquals(NOW - 40 * MINUTE, space.dataAt)
        assertEquals(Freshness.STALE, space.freshness)
    }

    @Test
    fun `a space never read has no data but is listed`() {
        val space = aggregate(Snapshot(), open = null, seenAt = NOW).space(A)
        assertEquals(Freshness.NO_DATA, space.freshness)
        assertEquals(SpaceStatus.UNKNOWN, space.status)
        assertEquals("a.example.org", space.name)
    }

    @Test
    fun `a wrong phone clock does not change the age of aggregate data`() {
        val phone = NOW + 3 * 60 * MINUTE
        val merged = aggregate(Snapshot(), open = true, seenAt = NOW - MINUTE, now = phone, serverTime = NOW)
        assertEquals(phone - MINUTE, merged.space(A, phone).dataAt)
    }

    @Test
    fun `data stamped in the future after a clock change is replaced`() {
        val future = mergeDirect(Snapshot(), A, doc("A", false), readAt = NOW + 60 * MINUTE)
        assertEquals(SpaceStatus.OPEN, aggregate(future, open = true, seenAt = NOW).space(A).status)
    }

    @Test
    fun `dropped spaces are removed unless the user follows them`() {
        var current = mergeDirect(Snapshot(), B, doc("B", true), readAt = NOW)
        assertFalse(aggregate(current, open = true, seenAt = NOW).spaces.containsKey(B))
        current = aggregate(current, open = true, seenAt = NOW, followed = setOf(B))
        assertFalse(current.spaces.getValue(B).listed)
        assertTrue(current.spaces.getValue(A).listed)
    }

    @Test
    fun `a direct failure keeps the data and is cleared by newer data`() {
        var current = aggregate(Snapshot(), open = true, seenAt = NOW - 5 * MINUTE)
        current = mergeDirectFailure(current, A, NOW - 2 * MINUTE)
        assertTrue(current.space(A).refreshFailed)
        assertEquals(SpaceStatus.OPEN, current.space(A).status)
        // Aggregate data older than the failure does not hide it
        assertTrue(aggregate(current, open = true, seenAt = NOW - 3 * MINUTE).space(A).refreshFailed)
        assertFalse(aggregate(current, open = true, seenAt = NOW).space(A).refreshFailed)
    }

    @Test
    fun `a late direct answer does not overwrite something newer`() {
        val current = aggregate(Snapshot(), open = true, seenAt = NOW)
        val merged = mergeDirect(current, A, doc("A", false), readAt = NOW - 10_000)
        assertEquals(SpaceStatus.OPEN, merged.space(A).status)
    }

    @Test
    fun `the directory names spaces and lists them without touching data`() {
        val current = aggregate(Snapshot(), open = null, seenAt = NOW)
        val merged = mergeDirectory(current, mapOf("Alpha" to A, "Beta" to B))
        assertEquals("Alpha", merged.space(A).name)
        assertEquals("Beta", merged.space(B).name)
        assertNull(merged.space(B).data)
    }
}
