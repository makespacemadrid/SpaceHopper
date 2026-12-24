package com.mks.hackerspaces.ui.map

import android.graphics.Bitmap
import android.graphics.RectF
import com.mks.hackerspaces.ui.MarkerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.match
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.SymbolLayer

/** Logos that arrive within this time are put on the map in one go. */
private const val BATCH_MS = 150L

/**
 * Puts logos on the markers in view. Each one adds an image to the style and only the points layer
 * is told about it: neither the style nor the data are loaded again.
 */
internal class LogoMarkers(
    private val scope: CoroutineScope,
    private val store: LogoStore,
    private val density: Float,
) {
    private val queue = LogoQueue()
    private val logos = HashMap<String, Bitmap>()
    private var map: MapLibreMap? = null
    private var width = 0
    private var height = 0
    private var style: Style? = null
    private var palette: MapPalette? = null
    private val added = HashSet<String>()
    private var pending: Job? = null
    var unsafe = false

    /** A new style has none of the images. */
    fun attach(map: MapLibreMap, style: Style, palette: MapPalette) {
        this.map = map
        this.style = style
        this.palette = palette
        added.clear()
    }

    fun detach() {
        style = null
    }

    /** Looks at what is on screen: called when the map comes to rest. */
    fun refresh(width: Int, height: Int) {
        this.width = width
        this.height = height
        update()
    }

    /** Whatever failed gets another chance, for instance when the network is back. */
    fun retry() = start(queue.retry())

    private fun update() {
        val map = map ?: return
        val style = style?.takeIf { it.isFullyLoaded } ?: return
        val palette = palette ?: return
        val area = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val missing = ArrayList<String>()
        var changed = false
        for (feature in map.queryRenderedFeatures(area, POINTS_LAYER)) {
            val url = feature.getStringProperty(MapProps.LOGO) ?: continue
            val image = feature.getStringProperty(MapProps.LOGO_IMAGE)
            if (image in added) continue
            val logo = logos[url]
            if (logo == null) {
                missing += url
                continue
            }
            val state = MarkerState.valueOf(feature.getStringProperty(MapProps.STATE))
            val marker = logoMarkerBitmap(logo, state, palette, density) ?: continue
            style.addImage(image, marker)
            added += image
            changed = true
        }
        if (changed) {
            val stops = added.map { stop(it, literal(it)) }.toTypedArray()
            style.getLayerAs<SymbolLayer>(POINTS_LAYER)
                ?.setProperties(iconImage(match(get(MapProps.LOGO_IMAGE), get(MapProps.MARKER), *stops)))
        }
        start(queue.show(missing))
    }

    private fun start(urls: List<String>) {
        urls.forEach { url ->
            scope.launch {
                val logo = store.load(url, unsafe)
                if (logo != null) {
                    logos[url] = logo
                    scheduleUpdate()
                }
                start(queue.finished(url, logo != null))
            }
        }
    }

    private fun scheduleUpdate() {
        if (pending?.isActive == true) return
        pending = scope.launch {
            delay(BATCH_MS)
            pending = null
            update()
        }
    }
}
