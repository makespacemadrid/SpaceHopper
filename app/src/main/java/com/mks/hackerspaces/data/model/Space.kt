package com.mks.hackerspaces.data.model

import com.mks.hackerspaces.data.catalog.cityKey
import com.mks.hackerspaces.data.catalog.countryOf
import com.mks.hackerspaces.data.catalog.searchTextOf
import com.mks.hackerspaces.data.labs.Lab
import com.mks.hackerspaces.data.labs.isLabRef

enum class SpaceStatus { OPEN, CLOSED, UNKNOWN }

val SpaceApi.status: SpaceStatus
    get() = when (state?.open) {
        true -> SpaceStatus.OPEN
        false -> SpaceStatus.CLOSED
        null -> SpaceStatus.UNKNOWN
    }

enum class Freshness {
    /** Nothing was ever obtained from this space. */
    NO_DATA,
    FRESH,
    /** Still worth showing, but its status may no longer be true. */
    STALE,
}

/** A space as the app knows it right now: who it is, the last document we got and how old it is. */
data class Space(
    /**
     * The space's ID everywhere (favorites, notifications, widgets): its SpaceAPI endpoint URL,
     * or a [Lab.ref] for a place only fablabs.io knows.
     */
    val url: String,
    val name: String,
    val data: SpaceApi? = null,
    /** When [data] was read from the space, epoch millis. */
    val dataAt: Long? = null,
    val freshness: Freshness = Freshness.NO_DATA,
    /** The last attempt to query the space itself failed. */
    val refreshFailed: Boolean = false,
    /** Its fablabs.io record, if it has one. */
    val lab: Lab? = null,
    /** As published or safely deduced from the address. */
    val city: String? = null,
    /** A SpaceAPI space shown only as the fablab it also is, because SpaceAPI is turned off. */
    val listedOnly: Boolean = false,
) {
    val status: SpaceStatus get() = data?.status ?: SpaceStatus.UNKNOWN

    /** Whether it is a SpaceAPI space, which says if it is open. A fablab only listed does not. */
    val publishesStatus: Boolean get() = !listedOnly && !isLabRef(url)

    val country: String? by lazy { countryOf(this) }
    val cityKey: String? by lazy { city?.let(::cityKey) }
    /** What the search looks in: computed once per instance, on the first search. */
    val searchText: String by lazy { searchTextOf(this) }
}
