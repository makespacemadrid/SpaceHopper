package com.mks.hackerspaces.ui.map

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.catalog.coordinates
import com.mks.hackerspaces.ui.MarkerState
import com.mks.hackerspaces.ui.markerState
import com.mks.hackerspaces.ui.stateIconUrl
import java.util.Locale

/** Property names used by the map layers. */
object MapProps {
    const val URL = "url"
    const val MARKER = "marker"
    const val STATE = "state"
    /** Only on spaces with a logo: its URL, and the name of the marker that shows it. */
    const val LOGO = "logo"
    const val LOGO_IMAGE = "logoImage"
    /** Only on spaces showing their own state icon: its URL, and the name of that marker. */
    const val ICON = "icon"
    const val ICON_IMAGE = "iconImage"
    /** 1 if open with current data: summed per cluster. */
    const val OPEN = "open"
    /** 1 if the status is current: a cluster without any is shown dimmed. */
    const val FRESH = "fresh"
    /** 1 if it publishes a status: the total a cluster's "open" is out of. */
    const val STATUS = "status"
    /** Drawing order: higher is drawn on top. */
    const val RANK = "rank"
}

private fun rank(state: MarkerState) = when (state) {
    MarkerState.OPEN -> 3
    MarkerState.STALE_OPEN -> 2
    MarkerState.NO_STATUS -> 0
    else -> 1
}

fun markerImage(state: MarkerState) = "marker-" + state.name.lowercase(Locale.ROOT)

/**
 * What each source of the map holds: [all] while seen from very far; closer, the [spaces] that
 * publish a status and the [listed] places (fablabs), grouped apart.
 */
data class MapData(val all: String, val spaces: String, val listed: String)

fun mapData(spaces: Iterable<Space>): MapData {
    val (publishing, listed) = spaces.partition { it.publishesStatus }
    val own = features(publishing)
    val others = features(listed)
    return MapData(collection(own + others), collection(own), collection(others))
}

private fun collection(features: List<JsonObject>) = JsonObject().apply {
    addProperty("type", "FeatureCollection")
    add("features", JsonArray().apply { features.forEach(::add) })
}.toString()

/** The spaces that have a position, as a GeoJSON FeatureCollection. */
fun spacesGeoJson(spaces: Iterable<Space>): String = collection(features(spaces))

private fun features(spaces: Iterable<Space>): List<JsonObject> {
    val features = ArrayList<JsonObject>()
    spaces.forEach { space ->
        val position = space.coordinates ?: return@forEach
        val state = space.markerState
        features.add(JsonObject().apply {
            addProperty("type", "Feature")
            add("geometry", JsonObject().apply {
                addProperty("type", "Point")
                add("coordinates", JsonArray().apply { add(position.lon); add(position.lat) })
            })
            add("properties", JsonObject().apply {
                addProperty(MapProps.URL, space.url)
                addProperty(MapProps.MARKER, markerImage(state))
                val logo = mapLogo(space)
                val icon = stateIconUrl(space)
                if (logo != null || icon != null) addProperty(MapProps.STATE, state.name)
                if (icon != null) {
                    addProperty(MapProps.ICON, icon)
                    addProperty(MapProps.ICON_IMAGE, stateIconImage(icon, state))
                }
                if (logo != null) {
                    addProperty(MapProps.LOGO, logo)
                    addProperty(MapProps.LOGO_IMAGE, logoImage(logo, state))
                }
                addProperty(MapProps.OPEN, if (state.isOpenNow) 1 else 0)
                val current = state == MarkerState.OPEN || state == MarkerState.CLOSED
                addProperty(MapProps.FRESH, if (current) 1 else 0)
                addProperty(MapProps.STATUS, if (space.publishesStatus) 1 else 0)
                addProperty(MapProps.RANK, rank(state))
            })
        })
    }
    return features
}
