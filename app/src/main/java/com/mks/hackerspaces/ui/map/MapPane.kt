package com.mks.hackerspaces.ui.map

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mks.hackerspaces.R
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.SpaceViewModel
import com.mks.hackerspaces.ui.components.BellButton
import com.mks.hackerspaces.ui.components.FavoriteButton
import com.mks.hackerspaces.ui.components.StatusGlyph
import com.mks.hackerspaces.ui.dataAge
import com.mks.hackerspaces.ui.detail.geoUri
import com.mks.hackerspaces.ui.detail.openUri
import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.ui.explore.SpaceRow
import com.mks.hackerspaces.data.catalog.coordinates
import com.mks.hackerspaces.ui.explore.nearest
import com.mks.hackerspaces.ui.label
import com.mks.hackerspaces.ui.rememberIsOnline
import com.mks.hackerspaces.ui.markerState
import com.mks.hackerspaces.ui.rememberBell
import com.mks.hackerspaces.ui.since
import com.mks.hackerspaces.ui.theme.Space4
import com.mks.hackerspaces.ui.theme.statusColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val EMPTY_GEOJSON = spacesGeoJson(emptyList())

/** osmdroid, the previous map library, left its tiles behind on upgraded phones. */
private suspend fun forgetOldMapCache(context: Context) = withContext(Dispatchers.IO) {
    File(context.filesDir, "osmdroid").deleteRecursively()
    context.deleteSharedPreferences("osmdroid")
}

/** The map view of Explore: the same spaces as the list, after the same filters. */
@Composable
fun MapPane(viewModel: SpaceViewModel, spaces: List<Space>, noMatches: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { MapController() }
    val favorites by viewModel.favorites.collectAsState(initial = null)
    val mySpaces by viewModel.mySpaces.collectAsState()
    val all by viewModel.allSpaces.collectAsState()
    val online = rememberIsOnline()
    val target by viewModel.mapTarget.collectAsState()

    val scheme = MaterialTheme.colorScheme
    val status = MaterialTheme.statusColors
    val dark = scheme.background.luminance() < 0.5f
    val palette = remember(scheme, status) {
        MapPalette(
            status = status,
            surface = scheme.surfaceContainerLowest.toArgb(),
            onSurface = scheme.onSurface.toArgb(),
            track = scheme.outlineVariant.toArgb(),
            accent = scheme.primary.toArgb(),
            open = status.open.main.toArgb(),
            unknown = status.unknown.main.toArgb(),
        )
    }
    // Thousands of points: not on the main thread
    val geoJson by produceState<String?>(null, spaces) {
        value = withContext(Dispatchers.Default) { spacesGeoJson(spaces) }
    }
    val saved = remember { CameraStore(context).load() }
    // Without a saved camera, wait for the favorites before choosing where to open
    val framing = saved ?: mySpaces?.let { mine -> initialFraming(null, mine.mapNotNull { it.coordinates }) }

    var sheet by rememberSaveable { mutableStateOf(listOf<String>()) }
    var nearbyOpen by rememberSaveable { mutableStateOf(false) }
    var myPosition by remember { mutableStateOf<Coordinates?>(null) }
    var locating by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { forgetOldMapCache(context.applicationContext) }
    // Try again by itself when the network comes back
    LaunchedEffect(online) { if (online && failed) retry++ }

    fun locate() {
        scope.launch {
            locating = true
            val position = approximatePosition(context)
            locating = false
            if (position == null) {
                Toast.makeText(context, R.string.map_location_unavailable, Toast.LENGTH_LONG).show()
            } else {
                myPosition = position
                controller.centerOn(position, 8.0)
                nearbyOpen = true
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate() else Toast.makeText(context, R.string.map_location_denied, Toast.LENGTH_LONG).show()
    }
    fun nearMe() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) locate() else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(top = Space4.s)) {
        SpaceMap(
            geoJson = geoJson ?: EMPTY_GEOJSON,
            palette = palette,
            dark = dark,
            framing = framing,
            target = target,
            onTargetShown = viewModel::mapTargetShown,
            myPosition = myPosition,
            retry = retry,
            controller = controller,
            description = stringResource(R.string.map_description),
            onSpaces = { sheet = it },
            onLoadFailed = { failed = it },
            modifier = Modifier.fillMaxSize(),
        )

        Column(Modifier.align(Alignment.TopCenter).padding(Space4.s), verticalArrangement = Arrangement.spacedBy(Space4.s)) {
            when {
                failed -> Notice(stringResource(R.string.map_unavailable), stringResource(R.string.map_show_list)) {
                    viewModel.setShowMap(false)
                }
                !online -> Notice(stringResource(R.string.map_offline))
            }
            if (noMatches) Notice(stringResource(R.string.no_matches_title))
            if (locating) Notice(stringResource(R.string.map_locating))
        }

        val controls: @Composable () -> Unit = {
            SmallFloatingActionButton(onClick = { controller.zoomBy(1.0) }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.map_zoom_in))
            }
            SmallFloatingActionButton(onClick = { controller.zoomBy(-1.0) }) {
                Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.map_zoom_out))
            }
            FloatingActionButton(onClick = ::nearMe) {
                Icon(Icons.Default.MyLocation, contentDescription = stringResource(R.string.map_near_me))
            }
        }
        val controlsAt = Modifier.align(Alignment.BottomEnd).padding(end = Space4.m, bottom = Space4.xxl)
        // In a short map the three buttons don't fit on top of each other
        if (this@BoxWithConstraints.maxHeight < 240.dp) {
            Row(controlsAt, Arrangement.spacedBy(Space4.s), Alignment.CenterVertically) { controls() }
        } else {
            Column(controlsAt, Arrangement.spacedBy(Space4.s), Alignment.CenterHorizontally) { controls() }
        }

        // Next to MapLibre's own "i" button, which links to the licences
        Surface(
            color = scheme.surface.copy(alpha = 0.85f),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 40.dp, end = 88.dp, bottom = Space4.xs),
        ) {
            Text(
                stringResource(R.string.map_attribution),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = Space4.xs),
            )
        }
    }

    val byUrl = remember(all) { all.orEmpty().associateBy { it.url } }
    val selected = sheet.mapNotNull { byUrl[it] }
    val favoriteUrls = favorites.orEmpty()
    when {
        selected.size == 1 -> Sheet(onDismiss = { sheet = emptyList() }) {
            SpaceSummary(selected.single(), selected.single().url in favoriteUrls, viewModel)
        }
        selected.size > 1 -> Sheet(onDismiss = { sheet = emptyList() }) {
            SheetList(stringResource(R.string.map_same_place, selected.size), selected) { sheet = listOf(it.url) }
        }
        nearbyOpen -> myPosition?.let { position ->
            Sheet(onDismiss = { nearbyOpen = false }) {
                val near = nearest(spaces, position, 15)
                val distances = near.associate { (space, km) ->
                    space.url to stringResource(R.string.map_distance_km, "%,.0f".format(km))
                }
                SheetList(stringResource(R.string.map_nearby_title), near.map { it.first }, distances) { space ->
                    nearbyOpen = false
                    space.coordinates?.let { controller.centerOn(it, 13.0) }
                    sheet = listOf(space.url)
                }
            }
        }
    }
}

@Composable
private fun Notice(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shadowElevation = 2.dp,
        modifier = Modifier.widthIn(max = 480.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(Modifier.padding(horizontal = Space4.m, vertical = Space4.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false).padding(vertical = Space4.xs))
            if (action != null) TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) { content() }
}

@Composable
private fun SheetList(title: String, spaces: List<Space>, details: Map<String, String> = emptyMap(), onPick: (Space) -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(horizontal = Space4.l, vertical = Space4.s).semantics { heading() },
    )
    LazyColumn(Modifier.fillMaxWidth()) {
        items(spaces, key = { it.url }) { space ->
            SpaceRow(space, onClick = { onPick(space) }, detail = details[space.url])
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpaceSummary(space: Space, isFavorite: Boolean, viewModel: SpaceViewModel) {
    val context = LocalContext.current
    val bell = rememberBell(viewModel)
    val state = space.markerState
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = Space4.l, end = Space4.l, bottom = Space4.xl),
        verticalArrangement = Arrangement.spacedBy(Space4.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusGlyph(state, size = 40.dp)
            Spacer(Modifier.width(Space4.m))
            Column(Modifier.weight(1f)) {
                Text(space.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(
                    listOfNotNull(stringResource(state.label), since(space)).joinToString(" "),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            FavoriteButton(space.name, isFavorite) { viewModel.toggleFavorite(space.url) }
            if (space.publishesStatus) BellButton(space.name, bell.isOn(space.url)) { bell.toggle(space.url) }
        }
        space.data?.state?.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        space.data?.location?.address?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Text(dataAge(space), style = MaterialTheme.typography.labelSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space4.s),
            verticalArrangement = Arrangement.spacedBy(Space4.s),
        ) {
            Button(onClick = { viewModel.selectSpace(space.url) }) { Text(stringResource(R.string.details)) }
            space.coordinates?.let { position ->
                FilledTonalButton(onClick = { openUri(context, geoUri(position.lat, position.lon, space.name)) }) {
                    Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.padding(end = Space4.s))
                    Text(stringResource(R.string.directions))
                }
            }
        }
    }
}
