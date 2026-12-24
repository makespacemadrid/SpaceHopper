package com.mks.hackerspaces.ui.map

import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.data.catalog.distanceKm
import kotlin.math.hypot

/* What a tap on the map means. Screen positions are in dp. No Android here. */

/** A marker farther than this from the finger was not tapped. */
const val TAP_REACH = 26f

/** Markers this close to the tapped one cover each other: they are offered as a list. */
private const val SAME_SPOT = 16f

/** Places all this close together never come apart by zooming. */
private const val SAME_PLACE_KM = 0.05

data class OnScreen<T>(val item: T, val x: Float, val y: Float)

/**
 * The markers meant by a tap at [x], [y]: the nearest one, and those lying on top of it, nearest
 * first. A neighbour that can be seen apart is left to its own tap.
 */
fun <T> underFinger(markers: List<OnScreen<T>>, x: Float, y: Float): List<T> {
    fun toFinger(marker: OnScreen<T>) = hypot(marker.x - x, marker.y - y)
    val near = markers.filter { toFinger(it) <= TAP_REACH }.sortedBy(::toFinger)
    val nearest = near.firstOrNull() ?: return emptyList()
    return near.filter { hypot(it.x - nearest.x, it.y - nearest.y) <= SAME_SPOT }.map { it.item }
}

sealed interface ClusterTap {
    /** Zoom in to where the group first splits. */
    data class Expand(val zoom: Double) : ClusterTap
    /** It only splits where grouping ends: zoom to show its places. */
    data object ShowPlaces : ClusterTap
    /** They are all in one spot. */
    data object ListPlaces : ClusterTap
}

fun clusterTap(expansionZoom: Int, places: List<Coordinates>): ClusterTap {
    val first = places.firstOrNull()
    return when {
        first != null && places.all { distanceKm(first, it) <= SAME_PLACE_KM } -> ClusterTap.ListPlaces
        expansionZoom <= CLUSTER_MAX_ZOOM -> ClusterTap.Expand(expansionZoom + 0.5)
        else -> ClusterTap.ShowPlaces
    }
}
