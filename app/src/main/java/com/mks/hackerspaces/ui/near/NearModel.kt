package com.mks.hackerspaces.ui.near

import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.explore.ExploreFilter
import com.mks.hackerspaces.ui.explore.filtered
import com.mks.hackerspaces.ui.explore.nearest
import kotlin.math.roundToInt

/** A list sorted by distance stops being "near" long before this. */
const val NEAR_LIMIT = 100

/** The places around [from] that pass the filters, closest first, with their distance in km. */
fun nearList(spaces: List<Space>, from: Coordinates, filter: ExploreFilter): List<Pair<Space, Double>> =
    nearest(spaces.filtered(filter, emptySet()), from, NEAR_LIMIT)

/** A distance as precise as an approximate position allows. */
data class Distance(
    val km: Int,
    /** Closer than [km]: there is no telling how close. */
    val under: Boolean = false,
)

fun roundDistance(km: Double): Distance {
    fun toNearest(step: Int) = Distance((km / step).roundToInt() * step)
    return when {
        km < 2 -> Distance(2, under = true)
        km < 20 -> toNearest(1)
        km < 100 -> toNearest(5)
        else -> toNearest(10)
    }
}

/** Where "near me" stands. Anything but [FOUND] also offers to choose a city by hand. */
enum class LocationState { NEEDS_PERMISSION, DENIED, LOCATION_OFF, LOCATING, NO_POSITION, FOUND }

/**
 * @param deniedForGood the system will not show the permission dialog again.
 * @param hasPosition a position was obtained earlier: it stays while a newer one is looked for.
 */
fun locationState(
    granted: Boolean,
    deniedForGood: Boolean,
    enabled: Boolean,
    locating: Boolean,
    hasPosition: Boolean,
): LocationState = when {
    !granted -> if (deniedForGood) LocationState.DENIED else LocationState.NEEDS_PERMISSION
    !enabled -> LocationState.LOCATION_OFF
    hasPosition -> LocationState.FOUND
    locating -> LocationState.LOCATING
    else -> LocationState.NO_POSITION
}
