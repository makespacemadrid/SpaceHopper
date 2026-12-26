package com.mks.hackerspaces.ui.map

import android.graphics.Bitmap
import android.graphics.RectF
import com.mks.hackerspaces.ui.MarkerState
import com.mks.hackerspaces.ui.components.StateIconLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.match
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.SymbolLayer

/** Logos that arrive within this time are put on the map in one go. */
private const val BATCH_MS = 150L

/**
 * Puts logos on the markers in view. Each one adds an image to the style and only the space layers
 * are told about it: neither the style nor the data are loaded again.
 */
internal class LogoMarkers(
    private val scope: CoroutineScope,
    private val store: LogoStore,
    private val density: Float,
    private val icons: StateIconLoader,
) {
    private val queue = LogoQueue()
    private val logos = HashMap<String, Bitmap>()
    private var map: MapLibreMap? = null
    private var width = 0
    private var height = 0
    private var style: Style? = null
    private var palette: MapPalette? = null
    private val added = HashSet<String>()
    private val addedIcons = HashSet<String>()
    private var pending: Job? = null
    var unsafe = false

    /** A new style has none of the images. */
    fun attach(map: MapLibreMap, style: Style, palette: MapPalette) {
        this.map = map
        this.style = style
        this.palette = palette
        added.clear()
        addedIcons.clear()
    }

    fun detach() {
        icons.release(this)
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

    /** A state icon arrived or failed. */
    fun iconsChanged() = scheduleUpdate()

    private fun update() {
        val map = map ?: return
        val style = style?.takeIf { it.isFullyLoaded } ?: return
        val palette = palette ?: return
        val area = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val missing = ArrayList<String>()
        val missingIcons = ArrayList<String>()
        var changed = false
        for (feature in map.queryRenderedFeatures(area, *SPACE_LAYERS)) {
            // Its own icon of the state takes the marker; while it loads, the plain one stays
            val iconUrl = feature.getStringProperty(MapProps.ICON)
            if (iconUrl != null) {
                val image = feature.getStringProperty(MapProps.ICON_IMAGE)
                if (image in addedIcons) continue
                val icon = icons[iconUrl]
                if (icon != null) {
                    val state = MarkerState.valueOf(feature.getStringProperty(MapProps.STATE))
                    style.addImage(image, iconMarkerBitmap(icon, state, palette, density))
                    addedIcons += image
                    changed = true
                    continue
                }
                missingIcons += iconUrl
                // Only an icon that can't be had leaves the marker to the logo
                if (!icons.hasFailed(iconUrl)) continue
            }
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
            var images = byName(MapProps.LOGO_IMAGE, added, get(MapProps.MARKER))
            images = byName(MapProps.ICON_IMAGE, addedIcons, images)
            SPACE_LAYERS.forEach { style.getLayerAs<SymbolLayer>(it)?.setProperties(iconImage(images)) }
        }
        icons.want(this, missingIcons)
        start(queue.show(missing))
    }

    /** The image a feature names in [property] if it is one of [names], otherwise [other]. */
    private fun byName(property: String, names: Set<String>, other: Expression): Expression =
        if (names.isEmpty()) other
        else match(get(property), other, *names.map { stop(it, literal(it)) }.toTypedArray())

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
