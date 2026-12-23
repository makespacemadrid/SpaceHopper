package com.mks.hackerspaces.ui.map

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.explore.coordinates
import com.mks.hackerspaces.ui.markerState
import java.util.Locale

/** Property names used by the map layers. */
object MapProps {
    const val URL = "url"
    const val MARKER = "marker"
    /** 1 if open with current data: summed per cluster. */
    const val OPEN = "open"
    /** 1 if the status is current: a cluster without any is shown dimmed. */
    const val FRESH = "fresh"
}

fun markerImage(state: com.mks.hackerspaces.ui.MarkerState) = "marker-" + state.name.lowercase(Locale.ROOT)

/** The spaces that have a position, as a GeoJSON FeatureCollection. */
fun spacesGeoJson(spaces: Iterable<Space>): String {
    val features = JsonArray()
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
                addProperty(MapProps.OPEN, if (state.isOpenNow) 1 else 0)
                addProperty(MapProps.FRESH, if (state.isStale || state == com.mks.hackerspaces.ui.MarkerState.UNKNOWN) 0 else 1)
            })
        })
    }
    return JsonObject().apply {
        addProperty("type", "FeatureCollection")
        add("features", features)
    }.toString()
}
