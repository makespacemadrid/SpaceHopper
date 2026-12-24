package com.mks.hackerspaces.ui.explore

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material3.InputChip
import androidx.compose.material3.SuggestionChip
import androidx.compose.runtime.produceState
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mks.hackerspaces.R
import com.mks.hackerspaces.data.catalog.Sources
import com.mks.hackerspaces.data.catalog.countryName
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.ListState
import com.mks.hackerspaces.ui.SpaceViewModel
import com.mks.hackerspaces.ui.SyncBanner
import com.mks.hackerspaces.ui.components.FavoriteButton
import com.mks.hackerspaces.ui.components.StateMessage
import com.mks.hackerspaces.ui.components.StatusGlyph
import com.mks.hackerspaces.ui.label
import com.mks.hackerspaces.ui.listState
import com.mks.hackerspaces.ui.map.MapPane
import com.mks.hackerspaces.ui.markerState
import com.mks.hackerspaces.ui.since
import com.mks.hackerspaces.ui.theme.Space4

/** The list and the map are two views of the same search and filters. */
@Composable
fun ExploreScreen(viewModel: SpaceViewModel, onSettings: () -> Unit) {
    val sources by viewModel.sources.collectAsState()
    val filter by viewModel.exploreFilter.collectAsState()
    val showMap by viewModel.showMap.collectAsState()
    val all by viewModel.allSpaces.collectAsState()
    val filtered by viewModel.exploreSpaces.collectAsState()
    val matching = filtered.orEmpty()
    val favorites by viewModel.favorites.collectAsState(initial = emptySet<String>())
    val sync by viewModel.sync.collectAsState()
    // Not "no matches" while the filter is still being applied
    val state = listState(all?.size.takeIf { filtered != null }, matching.size, sync)

    // The navigation bar below already takes its own inset
    Scaffold { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BoxWithConstraints {
                val search: @Composable (Modifier) -> Unit = {
                    SearchRow(filter.query, { query -> viewModel.setFilter(filter.copy(query = query)) }, viewModel::refreshDirectory, it)
                }
                // Wide screens, a phone on its side among them, have no height to spare
                if (maxWidth >= 600.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        search(Modifier.weight(1f))
                        ViewSwitch(showMap, viewModel::setShowMap, Modifier.width(260.dp).padding(end = Space4.l))
                    }
                } else {
                    Column {
                        search(Modifier.fillMaxWidth())
                        ViewSwitch(
                            showMap, viewModel::setShowMap,
                            Modifier.fillMaxWidth().padding(horizontal = Space4.l, vertical = Space4.s),
                        )
                    }
                }
            }
            // While typing, the cities and countries that start like that, with how many places each has
            val index by produceState<PlaceIndex?>(null, all) {
                value = withContext(Dispatchers.Default) { PlaceIndex(all.orEmpty()) }
            }
            val suggestions = remember(index, filter.query) { index?.suggest(filter.query).orEmpty() }
            if (suggestions.isNotEmpty()) {
                val focus = LocalFocusManager.current
                SuggestionRow(suggestions) {
                    focus.clearFocus()
                    viewModel.setFilter(filter.copy(query = "", place = it))
                }
            }
            FilterRow(filter, sources, all.orEmpty(), viewModel::setFilter)
            SyncBanner(sync)
            when {
                state == ListState.LOADING -> StateMessage(stringResource(R.string.loading), loading = true)
                state == ListState.ERROR -> StateMessage(
                    title = stringResource(R.string.error_title),
                    text = stringResource(R.string.sync_error_nothing),
                    action = stringResource(R.string.retry),
                    onAction = viewModel::refreshDirectory,
                )
                // The map stays up with no matches: it is still a map
                showMap -> MapPane(viewModel, matching, noMatches = state == ListState.NO_MATCHES)
                state == ListState.EMPTY -> StateMessage(stringResource(R.string.empty_title))
                state == ListState.NO_MATCHES -> StateMessage(
                    title = stringResource(R.string.no_matches_title),
                    text = sourceOffText(sources) ?: stringResource(R.string.no_matches_text),
                    action = stringResource(R.string.clear_filters),
                    onAction = { viewModel.setFilter(ExploreFilter()) },
                    secondAction = if (sources.both) null else stringResource(R.string.open_settings),
                    onSecondAction = onSettings,
                )
                else -> SpaceList(matching, favorites, sync.isLoading, viewModel)
            }
        }
    }
}

@Composable
private fun SuggestionRow(suggestions: List<Suggestion>, onPick: (PlaceFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space4.l),
        horizontalArrangement = Arrangement.spacedBy(Space4.s),
    ) {
        suggestions.forEach { suggestion ->
            SuggestionChip(
                onClick = { onPick(suggestion.place) },
                label = { Text(stringResource(R.string.country_count, suggestion.place.label(), suggestion.count)) },
                icon = {
                    val icon = if (suggestion.place is PlaceFilter.City) Icons.Default.LocationCity else Icons.Default.Public
                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                },
            )
        }
    }
}

@Composable
private fun SearchRow(query: String, onQuery: (String) -> Unit, onRefresh: () -> Unit, modifier: Modifier) {
    val focus = LocalFocusManager.current
    Row(
        modifier.padding(start = Space4.l, end = Space4.s, top = Space4.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_search))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            shape = androidx.compose.foundation.shape.CircleShape,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewSwitch(showMap: Boolean, onShowMap: (Boolean) -> Unit, modifier: Modifier) {
    SingleChoiceSegmentedButtonRow(modifier) {
        listOf(false to R.string.view_list, true to R.string.view_map).forEachIndexed { index, (map, label) ->
            SegmentedButton(
                selected = showMap == map,
                onClick = { onShowMap(map) },
                shape = SegmentedButtonDefaults.itemShape(index, 2),
            ) { Text(stringResource(label)) }
        }
    }
}

@Composable
private fun FilterRow(filter: ExploreFilter, sources: Sources, all: List<Space>, onFilter: (ExploreFilter) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val countries = remember(all) { countriesOf(all) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space4.l),
        horizontalArrangement = Arrangement.spacedBy(Space4.s),
    ) {
        @Composable
        fun chip(selected: Boolean, label: String, onClick: () -> Unit) = FilterChip(
            selected = selected,
            onClick = onClick,
            label = { Text(label) },
            leadingIcon = if (selected) ({ Icon(Icons.Default.Check, contentDescription = null) }) else null,
        )
        (filter.place as? PlaceFilter.City)?.let { city ->
            InputChip(
                selected = true,
                onClick = { onFilter(filter.copy(place = null)) },
                label = { Text(city.label()) },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.filter_remove_place)) },
            )
        }
        if (sources.both) KindChip(filter.kind) { onFilter(filter.copy(kind = it)) }
        chip(filter.openNow, stringResource(R.string.filter_open)) { onFilter(filter.copy(openNow = !filter.openNow)) }
        chip(filter.favoritesOnly, stringResource(R.string.filter_favorites)) {
            onFilter(filter.copy(favoritesOnly = !filter.favoritesOnly))
        }
        Box {
            val country = (filter.place as? PlaceFilter.Country)?.code
            FilterChip(
                selected = country != null,
                onClick = { menuOpen = true },
                label = { Text(country?.let { countryName(it) } ?: stringResource(R.string.filter_country)) },
                trailingIcon = {
                    Icon(
                        if (country == null) Icons.Default.ArrowDropDown else Icons.Default.Close,
                        contentDescription = country?.let { stringResource(R.string.filter_remove_place) },
                        modifier = if (country == null) Modifier else Modifier.clickable { onFilter(filter.copy(place = null)) },
                    )
                },
            )
            DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.heightIn(max = 400.dp)) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.filter_all_countries)) },
                    onClick = { menuOpen = false; onFilter(filter.copy(place = null)) },
                )
                countries.forEach { (code, count) ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.country_count, countryName(code), count)) },
                        onClick = { menuOpen = false; onFilter(filter.copy(place = PlaceFilter.Country(code))) },
                    )
                }
            }
        }
    }
}

/** Why a list may be empty besides the filters; null with both sources on. */
@Composable
internal fun sourceOffText(sources: Sources): String? = when {
    sources.both -> null
    sources.spaceApi -> stringResource(R.string.source_off_fablabs)
    else -> stringResource(R.string.source_off_spaceapi)
}

@get:StringRes
internal val PlaceKind?.filterLabel: Int
    get() = when (this) {
        null -> R.string.filter_all_kinds
        PlaceKind.HACKERSPACE -> R.string.filter_hackerspaces
        PlaceKind.FABLAB -> R.string.filter_fablabs
    }

/** Hackerspaces, fablabs or everything. */
@Composable
internal fun KindChip(kind: PlaceKind?, onKind: (PlaceKind?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = kind != null,
            onClick = { open = true },
            label = { Text(stringResource(if (kind == null) R.string.filter_kind else kind.filterLabel)) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
        )
        DropdownMenu(open, onDismissRequest = { open = false }) {
            (listOf(null) + PlaceKind.entries).forEach {
                DropdownMenuItem(
                    text = { Text(stringResource(it.filterLabel)) },
                    onClick = { open = false; onKind(it) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpaceList(spaces: List<Space>, favorites: Set<String>, isLoading: Boolean, viewModel: SpaceViewModel) {
    PullToRefreshBox(isRefreshing = isLoading, onRefresh = viewModel::refreshDirectory, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                items(spaces, key = { it.url }) { space ->
                    SpaceRow(
                        space = space,
                        isFavorite = space.url in favorites,
                        onClick = { viewModel.selectSpace(space.url) },
                        onFavorite = { viewModel.toggleFavorite(space.url) },
                    )
                    HorizontalDivider(Modifier.padding(start = 64.dp))
                }
            }
        }
    }
}

/** One space in a list: status at a glance, name, and where and since when. */
@Composable
fun SpaceRow(space: Space, onClick: () -> Unit, modifier: Modifier = Modifier, isFavorite: Boolean = false, onFavorite: (() -> Unit)? = null, detail: String? = null) {
    val state = space.markerState
    val where = detail ?: listOfNotNull(space.city, space.country?.let { countryName(it) })
        .joinToString(", ").ifEmpty { null }
    ListItem(
        headlineContent = { Text(space.name) },
        supportingContent = {
            Text(listOfNotNull(stringResource(state.label), since(space), where).joinToString(" · "))
        },
        leadingContent = { StatusGlyph(state, size = 32.dp) },
        trailingContent = onFavorite?.let { { FavoriteButton(space.name, isFavorite, it) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(onClick = onClick),
    )
}
