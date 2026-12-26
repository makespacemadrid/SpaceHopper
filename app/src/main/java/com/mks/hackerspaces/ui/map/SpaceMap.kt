package com.mks.hackerspaces.ui.map

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.PointF
import android.graphics.RectF
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mks.hackerspaces.ui.MarkerState
import com.mks.hackerspaces.ui.components.StateIconLoader
import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.data.catalog.distanceKm
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.FormatOption.formatFontScale
import org.maplibre.android.style.expressions.Expression.FormatOption.formatTextColor
import org.maplibre.android.style.expressions.Expression.any
import org.maplibre.android.style.expressions.Expression.concat
import org.maplibre.android.style.expressions.Expression.format
import org.maplibre.android.style.expressions.Expression.formatEntry
import org.maplibre.android.style.expressions.Expression.subtract
import org.maplibre.android.style.expressions.Expression.division
import org.maplibre.android.style.expressions.Expression.eq
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.has
import org.maplibre.android.style.expressions.Expression.interpolate
import org.maplibre.android.style.expressions.Expression.linear
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.not
import org.maplibre.android.style.expressions.Expression.step
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.switchCase
import org.maplibre.android.style.expressions.Expression.toString
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOffset
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.symbolSortKey
import org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.textOffset
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.Point
import kotlin.math.hypot

/* Sources: everything while seen from very far; closer, spaces and fablabs apart. */
private const val ALL = "all"
private const val SPACES = "spaces"
private const val LISTED = "listed"
private const val ME = "me"

private const val CLUSTERS_LAYER = "clusters"
private const val LISTED_CLUSTERS_LAYER = "listed-clusters"
private const val FAR_POINTS_LAYER = "far-points"
private const val LISTED_POINTS_LAYER = "listed-points"
private const val SPACE_POINTS_LAYER = "space-points"
/** The layers whose markers may show a logo or a state icon. */
internal val SPACE_LAYERS = arrayOf(FAR_POINTS_LAYER, SPACE_POINTS_LAYER)

/** A camera centred closer than this to the user is not remembered. */
private const val PRIVATE_KM = 30.0

/**
 * From this zoom (a whole country on screen) every space with a status has its own marker; further
 * out (a continent) they are grouped together with the fablabs.
 */
private const val SPACES_APART_ZOOM = 4f
/**
 * Fablabs, ten times as many, stay grouped longer: from the zoom after this one (regions, cities)
 * each has its own marker too.
 */
internal const val CLUSTER_MAX_ZOOM = 5
/** Markers closer than this, in dp, are one group while grouping. */
private const val CLUSTER_RADIUS = 36

/** Space markers grow from this share of their size, when they come apart, to the whole of it. */
private const val FAR_SCALE = 0.55f
private const val FULL_SCALE_ZOOM = 7
/** A group of fablabs says less than one with spaces: it is smaller, and drawn aside by this much
 * (down and right) so that a space in the same city doesn't hide it. */
private const val LISTED_SCALE = 0.75f
private const val LISTED_SHIFT_DP = 16f
private const val LISTED_TEXT_SP = 11f

/** How long to wait for the style before saying the map can't be loaded. */
private const val LOAD_TIMEOUT_MS = 15_000L

/** Lets the screen move the camera. */
class MapController {
    internal var map: MapLibreMap? = null
    /** The phone's position, if known. */
    internal var me: Coordinates? = null

    fun centerOn(position: Coordinates, zoom: Double) {
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(position.lat, position.lon), zoom))
    }

    fun zoomBy(delta: Double) {
        map?.animateCamera(CameraUpdateFactory.zoomBy(delta))
    }
}

/** The last camera, so the map opens where it was left. */
class CameraStore(context: Context) {
    private val prefs = context.getSharedPreferences("map_camera", Context.MODE_PRIVATE)

    fun load(): Framing.Camera? = if (!prefs.contains("zoom")) null else Framing.Camera(
        Double.fromBits(prefs.getLong("lat", 0)),
        Double.fromBits(prefs.getLong("lon", 0)),
        Double.fromBits(prefs.getLong("zoom", 0)),
    )

    fun save(position: CameraPosition) {
        val target = position.target ?: return
        prefs.edit {
            putLong("lat", target.latitude.toBits())
            putLong("lon", target.longitude.toBits())
            putLong("zoom", position.zoom.toBits())
        }
    }
}

private fun MapLibreMap.frame(framing: Framing, padding: Int) {
    when (framing) {
        is Framing.Camera -> moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(framing.lat, framing.lon), framing.zoom))
        is Framing.Bounds -> moveCamera(
            CameraUpdateFactory.newLatLngBounds(
                LatLngBounds.from(framing.north, framing.east, framing.south, framing.west), padding,
            )
        )
    }
}

private fun clustered(id: String, geoJson: String): GeoJsonSource {
    fun sum(property: String) = literal("+")
    return GeoJsonSource(
        id, geoJson,
        GeoJsonOptions()
            .withCluster(true)
            .withClusterRadius(CLUSTER_RADIUS)
            .withClusterMaxZoom(CLUSTER_MAX_ZOOM)
            .withClusterProperty(MapProps.OPEN, sum(MapProps.OPEN), get(MapProps.OPEN))
            .withClusterProperty(MapProps.FRESH, sum(MapProps.FRESH), get(MapProps.FRESH))
            .withClusterProperty(MapProps.STATUS, sum(MapProps.STATUS), get(MapProps.STATUS)),
    )
}

private fun markers(layer: String, source: String) = SymbolLayer(layer, source).withProperties(
    iconImage(get(MapProps.MARKER)),
    iconAllowOverlap(true), iconIgnorePlacement(true),
    symbolSortKey(get(MapProps.RANK)),
)

private fun Style.addSpaces(data: MapData, palette: MapPalette, density: Float) {
    MarkerState.entries.forEach { addImage(markerImage(it), markerBitmap(it, palette, density)) }
    (0..RING_STEPS).forEach { addImage(ringImage(it), ringBitmap(it, palette, density)) }
    addImage(RING_DIM, ringBitmap(null, palette, density))
    addImage(RING_LISTED, listedRingBitmap(palette, density))

    addSource(clustered(ALL, data.all))
    addSource(clustered(LISTED, data.listed))
    addSource(GeoJsonSource(SPACES, data.spaces))

    // Share of open spaces rounded to the ring's steps; never empty or full unless it really is
    // Only of those that publish a status; a group without any just says how many places it has
    val share = division(get(MapProps.OPEN), get(MapProps.STATUS))
    val noStatus = eq(get(MapProps.STATUS), literal(0))
    val others = subtract(get("point_count"), get(MapProps.STATUS))
    val stops = buildList {
        add(stop(0.0001, ringImage(1)))
        (2 until RING_STEPS).forEach { add(stop((it - 0.5) / RING_STEPS, ringImage(it))) }
        add(stop(1.0, ringImage(RING_STEPS)))
    }
    val noCurrentData = eq(get(MapProps.FRESH), literal(0))
    addLayer(
        SymbolLayer(CLUSTERS_LAYER, ALL).withProperties(
            iconImage(
                switchCase(
                    noStatus, literal(RING_LISTED),
                    noCurrentData, literal(RING_DIM),
                    step(share, literal(ringImage(0)), *stops.toTypedArray()),
                )
            ),
            // "open/total"; "?/total" when nothing is known to be current. A mixed group adds, on a
            // smaller line of the fablab colour, "+N" places that publish no status
            textField(
                format(
                    formatEntry(
                        switchCase(
                            noStatus, toString(get("point_count")),
                            concat(
                                switchCase(noCurrentData, literal("?"), toString(get(MapProps.OPEN))),
                                literal("/"),
                                toString(get(MapProps.STATUS)),
                            ),
                        )
                    ),
                    formatEntry(
                        switchCase(
                            any(noStatus, eq(others, literal(0))), literal(""),
                            concat(literal("\n+"), toString(others)),
                        ),
                        formatFontScale(0.9),
                        formatTextColor(palette.status.listed.main.toArgb()),
                    ),
                )
            ),
            textFont(arrayOf(MapStyles.FONT)),
            textSize(12f),
            textColor(palette.onSurface),
            iconAllowOverlap(true), iconIgnorePlacement(true), textAllowOverlap(true), textIgnorePlacement(true),
        ).withFilter(has("point_count")).apply { maxZoom = SPACES_APART_ZOOM }
    )
    addLayer(markers(FAR_POINTS_LAYER, ALL).withFilter(not(has("point_count"))).apply { maxZoom = SPACES_APART_ZOOM })

    // Closer: fablabs below, spaces on top of them
    val shift = LISTED_SHIFT_DP / LISTED_SCALE
    val textShift = LISTED_SHIFT_DP / LISTED_TEXT_SP
    addLayer(
        SymbolLayer(LISTED_CLUSTERS_LAYER, LISTED).withProperties(
            iconImage(RING_LISTED), iconSize(LISTED_SCALE), iconOffset(arrayOf(shift, shift)),
            textField(toString(get("point_count"))), textOffset(arrayOf(textShift, textShift)),
            textFont(arrayOf(MapStyles.FONT)), textSize(LISTED_TEXT_SP), textColor(palette.onSurface),
            iconAllowOverlap(true), iconIgnorePlacement(true), textAllowOverlap(true), textIgnorePlacement(true),
        ).withFilter(has("point_count")).apply { minZoom = SPACES_APART_ZOOM }
    )
    addLayer(markers(LISTED_POINTS_LAYER, LISTED).withFilter(not(has("point_count"))).apply { minZoom = SPACES_APART_ZOOM })
    addLayer(
        markers(SPACE_POINTS_LAYER, SPACES).withProperties(
            iconSize(
                interpolate(
                    linear(), zoom(),
                    stop(SPACES_APART_ZOOM, FAR_SCALE), stop(FULL_SCALE_ZOOM, 1f),
                )
            )
        ).apply { minZoom = SPACES_APART_ZOOM }
    )
    addSource(GeoJsonSource(ME))
    addLayer(
        CircleLayer(ME, ME).withProperties(
            circleColor(palette.accent), circleRadius(8f), circleStrokeWidth(3f), circleStrokeColor(palette.surface),
        )
    )
}

/** A group on screen: the source that made it and its feature. */
private data class Cluster(val source: String, val feature: Feature)

/** Handles a tap: zooms into a group, or reports the spaces under the finger. */
private fun MapLibreMap.onTap(point: LatLng, density: Float, onSpaces: (List<String>) -> Unit): Boolean {
    val screen = projection.toScreenLocation(point)
    val half = TAP_REACH * density
    val area = RectF(screen.x - half, screen.y - half, screen.x + half, screen.y + half)
    fun <T> onScreen(layer: String, shift: Float = 0f, item: (Feature) -> T) =
        queryRenderedFeatures(area, layer).mapNotNull { feature ->
            val geometry = feature.geometry() as? Point ?: return@mapNotNull null
            val at: PointF = projection.toScreenLocation(LatLng(geometry.latitude(), geometry.longitude()))
            OnScreen(item(feature), at.x / density + shift, at.y / density + shift)
        }
    val markers = listOf(FAR_POINTS_LAYER, LISTED_POINTS_LAYER, SPACE_POINTS_LAYER)
        .flatMap { layer -> onScreen(layer) { it } }
    val clusters = onScreen(CLUSTERS_LAYER) { Cluster(ALL, it) } +
        onScreen(LISTED_CLUSTERS_LAYER, LISTED_SHIFT_DP) { Cluster(LISTED, it) }
    fun urls(features: List<Feature>) = features.mapNotNull { it.getStringProperty(MapProps.URL) }.distinct()
    return when (val hit = hit(markers, clusters, screen.x / density, screen.y / density)) {
        Hit.Nothing -> false
        is Hit.Group -> openCluster(hit.cluster, density, onSpaces)
        is Hit.Markers -> urls(hit.markers).also { if (it.isNotEmpty()) onSpaces(it) }.isNotEmpty()
        is Hit.Both -> {
            onSpaces((urls(hit.markers) + urls(leaves(hit.cluster))).distinct())
            true
        }
    }
}

private fun MapLibreMap.leaves(cluster: Cluster): List<Feature> =
    style?.getSourceAs<GeoJsonSource>(cluster.source)?.getClusterLeaves(cluster.feature, 100, 0)?.features().orEmpty()

private fun MapLibreMap.openCluster(cluster: Cluster, density: Float, onSpaces: (List<String>) -> Unit): Boolean {
    val source = style?.getSourceAs<GeoJsonSource>(cluster.source) ?: return false
    val leaves = leaves(cluster)
    val places = leaves.mapNotNull { leaf -> (leaf.geometry() as? Point)?.let { Coordinates(it.latitude(), it.longitude()) } }
    val center = cluster.feature.geometry() as Point
    val at = LatLng(center.latitude(), center.longitude())
    when (val tap = clusterTap(source.getClusterExpansionZoom(cluster.feature), places)) {
        is ClusterTap.Expand -> animateCamera(CameraUpdateFactory.newLatLngZoom(at, tap.zoom))
        ClusterTap.ListPlaces -> onSpaces(leaves.mapNotNull { it.getStringProperty(MapProps.URL) })
        ClusterTap.ShowPlaces -> {
            val bounds = LatLngBounds.Builder().includes(places.map { LatLng(it.lat, it.lon) }).build()
            val fit = getCameraForLatLngBounds(bounds, IntArray(4) { (64 * density).toInt() })
            // At least where nothing is grouped any more
            val zoom = (fit?.zoom ?: 0.0).coerceIn(CLUSTER_MAX_ZOOM + 1.2, 16.0)
            animateCamera(CameraUpdateFactory.newLatLngZoom(fit?.target ?: at, zoom))
        }
    }
    return true
}

/**
 * The MapLibre view. Data changes only replace the GeoJSON of its sources; a new style (light or
 * dark, or a [retry]) rebuilds the layers.
 *
 * @param framing where to open, null while unknown.
 */
@Composable
fun SpaceMap(
    data: MapData,
    palette: MapPalette,
    dark: Boolean,
    framing: Framing?,
    /** Somewhere asked for after opening; [onTargetShown] once the camera is there. */
    target: Framing?,
    onTargetShown: () -> Unit,
    myPosition: Coordinates?,
    retry: Int,
    /** Logos that failed are asked for again when it becomes true. */
    online: Boolean,
    /** The setting that accepts invalid certificates. */
    unsafeSsl: Boolean,
    controller: MapController,
    description: String,
    onSpaces: (List<String>) -> Unit,
    onLoadFailed: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val cameraStore = remember(context) { CameraStore(context) }
    val currentData by rememberUpdatedState(data)
    val currentOnSpaces by rememberUpdatedState(onSpaces)
    val currentOnFailed by rememberUpdatedState(onLoadFailed)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var framed by remember { mutableStateOf(false) }

    val mapView = remember {
        MapLibre.getInstance(context)
        // A TextureView composes properly with sheets and screen changes; the logo is not required
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true).logoEnabled(false)
            .rotateGesturesEnabled(false).tiltGesturesEnabled(false)
        // In the corner, where the screen leaves room for it next to the written attribution
        val margin = (8 * density).toInt()
        options.attributionMargins(intArrayOf(margin, 0, 0, margin))
        MapView(context, options)
    }
    MapViewLifecycle(mapView)

    val scope = rememberCoroutineScope()
    val icons = remember(context) { StateIconLoader.get(context) }
    val logos = remember {
        LogoMarkers(scope, LogoStore(context.applicationContext, (LOGO_DP * density).toInt()), density, icons)
    }
    logos.unsafe = unsafeSsl
    LaunchedEffect(online) { if (online) logos.retry() }
    LaunchedEffect(logos) { snapshotFlow { icons.version }.collect { logos.iconsChanged() } }
    DisposableEffect(mapView) {
        // Once everything is drawn, it is known which markers are in view
        val idle = MapView.OnDidBecomeIdleListener { logos.refresh(mapView.width, mapView.height) }
        mapView.addOnDidBecomeIdleListener(idle)
        onDispose {
            mapView.removeOnDidBecomeIdleListener(idle)
            logos.detach()
        }
    }

    DisposableEffect(mapView) {
        val failed = MapView.OnDidFailLoadingMapListener { currentOnFailed(true) }
        mapView.addOnDidFailLoadingMapListener(failed)
        mapView.getMapAsync { loaded ->
            loaded.addOnCameraIdleListener {
                // The position is never written to disk: nor is a camera looking at it
                val target = loaded.cameraPosition.target
                val me = controller.me
                val showsMe = me != null && target != null &&
                    distanceKm(me, Coordinates(target.latitude, target.longitude)) < PRIVATE_KM
                if (framed && !showsMe) cameraStore.save(loaded.cameraPosition)
            }
            loaded.addOnMapClickListener { loaded.onTap(it, density, currentOnSpaces) }
            controller.map = loaded
            map = loaded
        }
        onDispose {
            mapView.removeOnDidFailLoadingMapListener(failed)
            controller.map = null
        }
    }

    LaunchedEffect(map, target) {
        val loaded = map ?: return@LaunchedEffect
        if (target == null) return@LaunchedEffect
        while (mapView.width == 0) delay(16)
        loaded.frame(target, (48 * density).toInt())
        framed = true
        onTargetShown()
    }

    LaunchedEffect(map, framing) {
        val loaded = map ?: return@LaunchedEffect
        if (framed || framing == null || target != null) return@LaunchedEffect
        // Bounds can only be computed once the view has a size
        while (mapView.width == 0) delay(16)
        loaded.frame(framing, (48 * density).toInt())
        framed = true
    }

    LaunchedEffect(map, dark, retry) {
        val loaded = map ?: return@LaunchedEffect
        style = null
        logos.detach()
        loaded.setStyle(Style.Builder().fromUri(MapStyles.url(dark))) {
            it.addSpaces(currentData, palette, density)
            logos.attach(loaded, it, palette)
            style = it
            currentOnFailed(false)
        }
        delay(LOAD_TIMEOUT_MS)
        if (style == null) currentOnFailed(true)
    }

    LaunchedEffect(style, data) {
        val loaded = style?.takeIf { it.isFullyLoaded } ?: return@LaunchedEffect
        loaded.getSourceAs<GeoJsonSource>(ALL)?.setGeoJson(data.all)
        loaded.getSourceAs<GeoJsonSource>(SPACES)?.setGeoJson(data.spaces)
        loaded.getSourceAs<GeoJsonSource>(LISTED)?.setGeoJson(data.listed)
    }
    controller.me = myPosition
    LaunchedEffect(style, myPosition) {
        val position = myPosition ?: return@LaunchedEffect
        style?.takeIf { it.isFullyLoaded }?.getSourceAs<GeoJsonSource>(ME)
            ?.setGeoJson(Feature.fromGeometry(Point.fromLngLat(position.lon, position.lat)))
    }

    AndroidView(factory = { mapView }, modifier = modifier.semantics { contentDescription = description })
}

/** Forwards to the MapView the lifecycle events it needs, including leaving the composition. */
@Composable
private fun MapViewLifecycle(mapView: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    DisposableEffect(mapView, lifecycle) {
        var started = false
        var resumed = false
        mapView.onCreate(Bundle())
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> { mapView.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> { mapView.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> { mapView.onPause(); resumed = false }
                Lifecycle.Event.ON_STOP -> { mapView.onStop(); started = false }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer) // Replays the events up to the current state
        val memory = object : ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = mapView.onLowMemory()
            override fun onTrimMemory(level: Int) {
                @Suppress("DEPRECATION")
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) mapView.onLowMemory()
            }
        }
        context.registerComponentCallbacks(memory)
        onDispose {
            context.unregisterComponentCallbacks(memory)
            lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }
}
