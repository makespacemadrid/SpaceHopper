package com.mks.hackerspaces.ui

import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.detail.webImage

/**
 * The image a space publishes for its current state (`state.icon`), to show instead of the status
 * glyph. Null when the glyph has to stay: the status is not current open or closed (a picture that
 * says "open" must not contradict old data), one of the two is missing or not on the web, or both
 * are the same picture.
 */
fun stateIconUrl(space: Space): String? {
    val state = space.markerState
    if (state != MarkerState.OPEN && state != MarkerState.CLOSED) return null
    val icon = space.data?.state?.icon ?: return null
    val open = webImage(icon.open) ?: return null
    val closed = webImage(icon.closed) ?: return null
    if (open == closed) return null
    return if (state == MarkerState.OPEN) open else closed
}
