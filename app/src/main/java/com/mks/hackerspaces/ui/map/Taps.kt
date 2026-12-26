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

sealed interface Hit<out M, out C> {
    data object Nothing : Hit<kotlin.Nothing, kotlin.Nothing>
    /** The nearest marker and those on top of it. */
    data class Markers<M>(val markers: List<M>) : Hit<M, kotlin.Nothing>
    data class Group<C>(val cluster: C) : Hit<kotlin.Nothing, C>
    /** A marker hides the middle of a group: both are offered. */
    data class Both<M, C>(val markers: List<M>, val cluster: C) : Hit<M, C>
}

/**
 * Markers and groups may overlap: each is tapped where it can be seen, the nearer of the two to
 * the finger, the marker (drawn on top) when as near. Positions are those drawn.
 */
fun <M, C> hit(markers: List<OnScreen<M>>, clusters: List<OnScreen<C>>, x: Float, y: Float): Hit<M, C> {
    fun toFinger(at: OnScreen<*>) = hypot(at.x - x, at.y - y)
    val under = underFinger(markers, x, y)
    val marker = markers.minByOrNull(::toFinger)?.takeIf { under.isNotEmpty() }
    val cluster = clusters.minByOrNull(::toFinger)?.takeIf { toFinger(it) <= TAP_REACH }
    return when {
        marker == null && cluster == null -> Hit.Nothing
        cluster == null -> Hit.Markers(under)
        marker == null -> Hit.Group(cluster.item)
        hypot(marker.x - cluster.x, marker.y - cluster.y) <= SAME_SPOT -> Hit.Both(under, cluster.item)
        toFinger(cluster) < toFinger(marker) -> Hit.Group(cluster.item)
        else -> Hit.Markers(under)
    }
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
