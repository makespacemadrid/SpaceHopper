package com.mks.hackerspaces.data.model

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
    /** SpaceAPI endpoint URL; the space's ID everywhere (favorites, notifications, widgets). */
    val url: String,
    val name: String,
    val data: SpaceApi? = null,
    /** When [data] was read from the space, epoch millis. */
    val dataAt: Long? = null,
    val freshness: Freshness = Freshness.NO_DATA,
    /** The last attempt to query the space itself failed. */
    val refreshFailed: Boolean = false,
) {
    val status: SpaceStatus get() = data?.status ?: SpaceStatus.UNKNOWN
}
