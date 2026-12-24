package com.mks.hackerspaces.ui.near

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mks.hackerspaces.R
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.SpaceViewModel
import com.mks.hackerspaces.ui.components.StateMessage
import com.mks.hackerspaces.ui.components.SpaceStatusIcon
import com.mks.hackerspaces.ui.explore.ExploreFilter
import com.mks.hackerspaces.ui.explore.KindChip
import com.mks.hackerspaces.ui.explore.PlaceFilter
import com.mks.hackerspaces.ui.explore.PlaceIndex
import com.mks.hackerspaces.ui.explore.forSources
import com.mks.hackerspaces.ui.explore.label
import com.mks.hackerspaces.ui.explore.sourceOffText
import com.mks.hackerspaces.ui.kindLabel
import com.mks.hackerspaces.ui.label
import com.mks.hackerspaces.ui.markerState
import com.mks.hackerspaces.ui.since
import com.mks.hackerspaces.ui.theme.Space4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION

private fun Context.findActivity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }
    .filterIsInstance<Activity>().firstOrNull()

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // Nothing to open it with: the city picker is still there
    }
}

/** Places sorted by distance to the phone, or to a city chosen by hand. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearScreen(viewModel: SpaceViewModel, onShowMap: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val sources by viewModel.sources.collectAsState()
    val all by viewModel.allSpaces.collectAsState()
    val position by viewModel.myPosition.collectAsState()
    val locating by viewModel.isLocating.collectAsState()
    val city by viewModel.nearCity.collectAsState()
    val chosenFilter by viewModel.nearFilter.collectAsState()
    val filter = chosenFilter.forSources(sources)

    fun hasPermission() = ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED
    fun locationOn() = context.getSystemService(LocationManager::class.java)
        ?.let(LocationManagerCompat::isLocationEnabled) ?: false

    var granted by remember { mutableStateOf(hasPermission()) }
    var enabled by remember { mutableStateOf(locationOn()) }
    var deniedForGood by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }

    // Also on coming back from the system settings
    LifecycleResumeEffect(Unit) {
        granted = hasPermission()
        enabled = locationOn()
        onPauseOrDispose { }
    }
    // With the permission already given, look again every time the section is entered
    LaunchedEffect(granted, enabled) { if (granted && enabled) viewModel.locate() }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        val activity = context.findActivity()
        deniedForGood = !allowed && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, PERMISSION)
    }
    fun useMyLocation() {
        viewModel.chooseNearCity(null)
        if (!hasPermission()) permission.launch(PERMISSION) else viewModel.locate()
    }

    val state = locationState(granted, deniedForGood, enabled, locating, position != null)
    val chosen = city
    val from = chosen?.let { it.center } ?: position.takeIf { state == LocationState.FOUND }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_near), style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = { choosing = true }) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.near_choose_city))
                    }
                    IconButton(onClick = ::useMyLocation) {
                        Icon(Icons.Default.MyLocation, contentDescription = stringResource(R.string.near_use_location))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val choose = stringResource(R.string.near_choose_city)
            when {
                from != null -> {
                    Text(
                        chosen?.let { stringResource(R.string.near_from_city, it.place.label()) }
                            ?: stringResource(R.string.near_from_position),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Space4.l),
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space4.l),
                        horizontalArrangement = Arrangement.spacedBy(Space4.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (sources.both) KindChip(filter.kind) { viewModel.setNearFilter(filter.copy(kind = it)) }
                        FilterChip(
                            selected = filter.openNow,
                            onClick = { viewModel.setNearFilter(filter.copy(openNow = !filter.openNow)) },
                            label = { Text(stringResource(R.string.filter_open)) },
                            leadingIcon = if (filter.openNow) ({ Icon(Icons.Default.Check, contentDescription = null) }) else null,
                        )
                        FilledTonalButton(onClick = { viewModel.showNearOnMap(from); onShowMap() }) {
                            Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.padding(end = Space4.s))
                            Text(stringResource(R.string.near_see_map))
                        }
                    }
                    // Thousands of distances: not on the main thread
                    val near by produceState<List<Pair<Space, Double>>?>(null, all, from, filter) {
                        value = all?.let { withContext(Dispatchers.Default) { nearList(it, from, filter) } }
                    }
                    val list = near
                    when {
                        list == null -> StateMessage(stringResource(R.string.loading), loading = true)
                        list.isEmpty() -> StateMessage(
                            title = stringResource(R.string.no_matches_title),
                            text = sourceOffText(sources) ?: stringResource(R.string.no_matches_text),
                            action = stringResource(R.string.clear_filters),
                            onAction = { viewModel.setNearFilter(ExploreFilter()) },
                            secondAction = if (sources.both) null else stringResource(R.string.open_settings),
                            onSecondAction = onSettings,
                        )
                        else -> NearPlaces(list) { viewModel.selectSpace(it.url) }
                    }
                }
                state == LocationState.NEEDS_PERMISSION -> StateMessage(
                    title = stringResource(R.string.near_permission_title),
                    text = stringResource(R.string.near_permission_text),
                    action = stringResource(R.string.near_use_location),
                    onAction = ::useMyLocation,
                    secondAction = choose,
                    onSecondAction = { choosing = true },
                )
                state == LocationState.DENIED -> StateMessage(
                    title = stringResource(R.string.near_denied_title),
                    text = stringResource(R.string.near_denied_text),
                    action = stringResource(R.string.open_settings),
                    onAction = {
                        context.open(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        )
                    },
                    secondAction = choose,
                    onSecondAction = { choosing = true },
                )
                state == LocationState.LOCATION_OFF -> StateMessage(
                    title = stringResource(R.string.near_off_title),
                    text = stringResource(R.string.near_off_text),
                    action = stringResource(R.string.near_turn_on),
                    onAction = { context.open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                    secondAction = choose,
                    onSecondAction = { choosing = true },
                )
                state == LocationState.LOCATING -> StateMessage(
                    stringResource(R.string.map_locating),
                    loading = true,
                    action = choose,
                    onAction = { choosing = true },
                )
                else -> StateMessage(
                    title = stringResource(R.string.near_none_title),
                    text = stringResource(R.string.near_none_text),
                    action = stringResource(R.string.retry),
                    onAction = ::useMyLocation,
                    secondAction = choose,
                    onSecondAction = { choosing = true },
                )
            }
        }
    }

    if (choosing) {
        CityPicker(all.orEmpty(), onDismiss = { choosing = false }) {
            choosing = false
            viewModel.chooseNearCity(it)
        }
    }
}

@Composable
private fun NearPlaces(near: List<Pair<Space, Double>>, onClick: (Space) -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            items(near, key = { it.first.url }) { (space, km) ->
                val state = space.markerState
                val distance = roundDistance(km)
                ListItem(
                    headlineContent = { Text(space.name) },
                    supportingContent = {
                        // "Fablab · no live status" already says the kind
                        val kind = if (space.publishesStatus) stringResource(space.kindLabel) else null
                        Text(listOfNotNull(stringResource(state.label), since(space), kind, space.city).joinToString(" · "))
                    },
                    leadingContent = { SpaceStatusIcon(space, size = 32.dp) },
                    trailingContent = {
                        Text(
                            stringResource(
                                if (distance.under) R.string.near_distance_under else R.string.near_distance, distance.km,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onClick(space) },
                )
                HorizontalDivider(Modifier.padding(start = 64.dp))
            }
        }
    }
}

/** The same cities the search suggests, to stand somewhere without giving a position. */
@Composable
private fun CityPicker(spaces: List<Space>, onDismiss: () -> Unit, onPick: (NearCity) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val index by produceState<PlaceIndex?>(null, spaces) {
        value = withContext(Dispatchers.Default) { PlaceIndex(spaces) }
    }
    val cities = remember(index, query) { index?.cities(query).orEmpty() }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.near_choose_city), Modifier.semantics { heading() }) },
        text = {
            Column {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.near_city_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(cities, key = { it.place.toString() }) { suggestion ->
                        val place = suggestion.place as PlaceFilter.City
                        Text(
                            stringResource(R.string.country_count, place.label(), suggestion.count),
                            modifier = Modifier.fillMaxWidth()
                                .clickable { NearCity.of(place, spaces)?.let(onPick) }
                                .padding(vertical = Space4.m),
                        )
                    }
                }
            }
        },
    )
}
