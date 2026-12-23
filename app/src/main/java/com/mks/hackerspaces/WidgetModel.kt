package com.mks.hackerspaces

import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceStatus

/**
 * A widget's data is at least this old before it is presented as no longer true. Longer than the
 * app's own threshold: the refresh alarm fires 15 to 25 minutes after the last attempt, and data
 * must not look old while it is simply waiting for its turn.
 */
const val WIDGET_STALE_AFTER_MS = 30 * 60 * 1000L

/** A worker killed mid-flight must not leave a widget saying "updating" forever. */
const val LOADING_TIMEOUT_MS = 60 * 1000L

enum class Problem { NONE, OFFLINE, UNREACHABLE }

/** Everything a widget says about one space. */
data class SpaceView(
    val url: String,
    val name: String,
    val status: SpaceStatus,
    /** When the shown status was read, epoch millis; null if we never got anything. */
    val dataAt: Long?,
    /** Last open/close change reported by the space, epoch millis. */
    val since: Long?,
    val message: String?,
    val refreshing: Boolean,
    /** Why the last attempt to reach the space failed. */
    val problem: Problem,
    /** The status is too old, or could not be confirmed: it may no longer be true. */
    val doubtful: Boolean,
) {
    val hasData: Boolean get() = dataAt != null
}

fun spaceView(
    url: String,
    space: Space?,
    /** Name remembered by the widget, for spaces the app knows nothing about yet. */
    fallbackName: String?,
    loadingSince: Long?,
    online: Boolean,
    now: Long,
): SpaceView {
    val data = space?.data
    val dataAt = space?.dataAt?.takeIf { data != null }
    val problem = when {
        space?.refreshFailed != true -> Problem.NONE
        online -> Problem.UNREACHABLE
        else -> Problem.OFFLINE
    }
    return SpaceView(
        url = url,
        name = data?.space ?: fallbackName ?: space?.name ?: hostName(url),
        status = space?.status ?: SpaceStatus.UNKNOWN,
        dataAt = dataAt,
        since = data?.state?.lastChange?.takeIf { it > 0 }?.times(1000),
        message = data?.state?.message?.trim()?.takeIf { it.isNotEmpty() },
        refreshing = loadingSince != null && now - loadingSince in 0 until LOADING_TIMEOUT_MS,
        problem = problem,
        doubtful = dataAt != null && (problem != Problem.NONE || now - dataAt > WIDGET_STALE_AFTER_MS),
    )
}

/** Open spaces first, then by name. */
fun favoritesOrder(views: List<SpaceView>): List<SpaceView> = views.sortedWith(
    compareBy<SpaceView> {
        when {
            it.status == SpaceStatus.OPEN && !it.doubtful -> 0
            it.status == SpaceStatus.OPEN -> 1
            it.status == SpaceStatus.CLOSED -> 2
            else -> 3
        }
    }.thenBy { it.name.lowercase() }
)

private fun hostName(url: String): String =
    runCatching { java.net.URI(url).host }.getOrNull() ?: url
