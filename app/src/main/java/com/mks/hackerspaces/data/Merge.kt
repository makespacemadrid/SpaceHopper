package com.mks.hackerspaces.data

import com.google.gson.JsonObject
import com.mks.hackerspaces.data.local.Snapshot
import com.mks.hackerspaces.data.local.StoredSpace
import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.remote.AggregateResponse
import java.net.URI

/*
 * How data from the aggregator and from the spaces themselves is combined. Pure functions.
 * The rule is "the most recent observation wins", and nothing known is ever thrown away just
 * because a newer attempt came back empty.
 */

/** Data older than this is shown as stale. */
const val STALE_AFTER_MS = 15 * 60 * 1000L

/** Tolerance for timestamps ahead of the clock before we consider the clock was moved back. */
private const val CLOCK_SLACK_MS = 60_000L

/**
 * @param followed URLs the user follows: kept even if the directory drops them.
 * @param now local time the response was received.
 */
fun mergeAggregate(current: Snapshot, response: AggregateResponse, followed: Set<String>, now: Long): Snapshot {
    val fetched = response.entries.associate { entry ->
        val old = current.spaces[entry.url]
        val entryAt = entry.lastSeen?.let { seconds ->
            // Age according to the server, applied to our clock, so a wrong phone clock doesn't matter
            val age = (response.serverTime ?: now) - seconds * 1000
            now - age.coerceAtLeast(0)
        }
        val oldAt = old?.dataAt?.takeIf { it <= now + CLOCK_SLACK_MS }
        val useEntry = entry.data != null &&
            (old?.data == null || oldAt == null || (entryAt != null && entryAt >= oldAt))
        val data = if (useEntry) entry.data else old?.data
        val dataAt = if (useEntry) entryAt else old?.dataAt

        entry.url to StoredSpace(
            url = entry.url,
            name = nameOf(data) ?: old?.name,
            data = data,
            dataAt = dataAt,
            failedAt = old?.failedAt?.takeIf { dataAt == null || it > dataAt },
            listed = true,
        )
    }
    val unlisted = current.spaces
        .filterKeys { it !in fetched && it in followed }
        .mapValues { it.value.copy(listed = false) }
    return Snapshot(spaces = fetched + unlisted, fetchedAt = now)
}

/** A document just read from the space itself. [readAt] is when the request was made. */
fun mergeDirect(current: Snapshot, url: String, data: JsonObject, readAt: Long): Snapshot {
    val old = current.spaces[url] ?: StoredSpace(url, listed = false)
    // A slow request must not overwrite something observed after it was sent
    if (old.dataAt != null && old.dataAt > readAt && old.dataAt <= readAt + CLOCK_SLACK_MS) return current
    val space = old.copy(name = nameOf(data) ?: old.name, data = data, dataAt = readAt, failedAt = null)
    return current.copy(spaces = current.spaces + (url to space))
}

fun mergeDirectFailure(current: Snapshot, url: String, now: Long): Snapshot {
    val old = current.spaces[url] ?: StoredSpace(url, listed = false)
    return current.copy(spaces = current.spaces + (url to old.copy(failedAt = now)))
}

/** Adds the directory's names (and, on a first run without aggregator, its spaces). */
fun mergeDirectory(current: Snapshot, directory: Map<String, String>): Snapshot {
    val spaces = LinkedHashMap(current.spaces)
    directory.forEach { (name, url) ->
        val old = spaces[url]
        if (old == null) spaces[url] = StoredSpace(url, name = name)
        else spaces[url] = old.copy(name = old.name ?: name, listed = true)
    }
    return current.copy(spaces = spaces)
}

fun StoredSpace.toSpace(now: Long): Space {
    val parsed = parsed
    return Space(
        url = url,
        name = parsed?.space ?: name ?: hostOf(url),
        data = parsed,
        dataAt = dataAt.takeIf { parsed != null },
        freshness = when {
            parsed == null -> Freshness.NO_DATA
            dataAt == null || now - dataAt > STALE_AFTER_MS -> Freshness.STALE
            else -> Freshness.FRESH
        },
        refreshFailed = failedAt != null,
    )
}

/** Stand-in for a followed space we know nothing about. */
fun unknownSpace(url: String) = Space(url = url, name = hostOf(url))

private fun nameOf(data: JsonObject?): String? = data?.string("space")

private fun hostOf(url: String): String = runCatching { URI(url).host }.getOrNull() ?: url
