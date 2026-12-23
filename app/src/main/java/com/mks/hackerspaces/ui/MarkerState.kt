package com.mks.hackerspaces.ui

import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceStatus

/**
 * What the app claims about a space, everywhere it is drawn. Old data keeps its last status but
 * is told apart from both a current one and from not knowing.
 */
enum class MarkerState {
    OPEN, CLOSED, UNKNOWN, STALE_OPEN, STALE_CLOSED;

    val isOpenNow get() = this == OPEN
    val isStale get() = this == STALE_OPEN || this == STALE_CLOSED
}

val Space.markerState: MarkerState
    get() {
        val stale = freshness != Freshness.FRESH
        return when (status) {
            SpaceStatus.OPEN -> if (stale) MarkerState.STALE_OPEN else MarkerState.OPEN
            SpaceStatus.CLOSED -> if (stale) MarkerState.STALE_CLOSED else MarkerState.CLOSED
            SpaceStatus.UNKNOWN -> MarkerState.UNKNOWN
        }
    }
