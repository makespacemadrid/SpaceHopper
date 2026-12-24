package com.mks.hackerspaces.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mks.hackerspaces.R
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.Bell
import com.mks.hackerspaces.ui.MarkerState
import com.mks.hackerspaces.ui.SpaceViewModel
import com.mks.hackerspaces.ui.SyncBanner
import com.mks.hackerspaces.ui.components.BellButton
import com.mks.hackerspaces.ui.components.FavoriteButton
import com.mks.hackerspaces.ui.components.StateMessage
import com.mks.hackerspaces.ui.components.SpaceStatusIcon
import com.mks.hackerspaces.ui.dataAge
import com.mks.hackerspaces.ui.label
import com.mks.hackerspaces.ui.markerState
import com.mks.hackerspaces.ui.rememberBell
import com.mks.hackerspaces.ui.since
import com.mks.hackerspaces.ui.theme.PanelShape
import com.mks.hackerspaces.ui.theme.Space4
import com.mks.hackerspaces.ui.theme.statusColors

/** Open ones first, then closed, then the rest; current data before old. */
internal fun homeOrder(spaces: List<Space>): List<Space> {
    val rank = listOf(MarkerState.OPEN, MarkerState.STALE_OPEN, MarkerState.CLOSED, MarkerState.STALE_CLOSED, MarkerState.UNKNOWN, MarkerState.NO_STATUS)
    return spaces.sortedWith(compareBy<Space> { rank.indexOf(it.markerState) }.thenBy { it.name.lowercase() })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: SpaceViewModel, onExplore: () -> Unit, onSettings: () -> Unit) {
    val mySpaces by viewModel.mySpaces.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val sync by viewModel.sync.collectAsState()
    val bell = rememberBell(viewModel)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = viewModel::refreshMySpaces) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SyncBanner(sync)
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = viewModel::refreshMySpaces,
                modifier = Modifier.fillMaxSize(),
            ) {
                val spaces = mySpaces
                when {
                    spaces == null -> StateMessage(stringResource(R.string.loading), loading = true)
                    spaces.isEmpty() -> StateMessage(
                        title = stringResource(R.string.home_empty_title),
                        text = stringResource(R.string.home_empty_text),
                        action = stringResource(R.string.home_empty_action),
                        onAction = onExplore,
                    )
                    else -> SpaceGrid(homeOrder(spaces), bell, viewModel)
                }
            }
        }
    }
}

@Composable
private fun SpaceGrid(spaces: List<Space>, bell: Bell, viewModel: SpaceViewModel) {
    val open = spaces.count { it.markerState.isOpenNow }
    // Only those that say whether they are open can be counted as open or not
    val withStatus = spaces.count { it.publishesStatus }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(320.dp),
        contentPadding = PaddingValues(start = Space4.l, end = Space4.l, bottom = Space4.xl),
        verticalArrangement = Arrangement.spacedBy(Space4.m),
        horizontalArrangement = Arrangement.spacedBy(Space4.m),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                when {
                    withStatus == 0 -> pluralStringResource(R.plurals.home_summary_no_status, spaces.size, spaces.size)
                    open == 0 -> stringResource(R.string.home_summary_none)
                    else -> stringResource(R.string.home_summary, open, withStatus)
                },
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(vertical = Space4.s).semantics { heading() },
            )
        }
        items(spaces, key = { it.url }) { space ->
            SpacePanel(
                space = space,
                bellOn = bell.isOn(space.url),
                onClick = { viewModel.selectSpace(space.url) },
                onBell = { bell.toggle(space.url) },
                onRemove = { viewModel.toggleFavorite(space.url) },
            )
        }
    }
}

@Composable
private fun SpacePanel(space: Space, bellOn: Boolean, onClick: () -> Unit, onBell: () -> Unit, onRemove: () -> Unit) {
    val state = space.markerState
    val colors = MaterialTheme.statusColors
    // Only a space that is open right now lights up
    val container = if (state.isOpenNow) colors.open.container else MaterialTheme.colorScheme.surfaceContainerLow
    val content = if (state.isOpenNow) colors.open.onContainer else MaterialTheme.colorScheme.onSurface
    val people = space.data?.sensors?.peopleNowPresent?.mapNotNull { it.value }?.takeIf { it.isNotEmpty() }?.sum()?.toInt()

    Card(
        onClick = onClick,
        shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = Space4.l, top = Space4.l, end = Space4.s, bottom = Space4.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpaceStatusIcon(space, size = 40.dp)
                Spacer(Modifier.width(Space4.m))
                Column(Modifier.weight(1f).padding(end = Space4.s)) {
                    Text(space.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(stringResource(state.label), since(space)).joinToString(" "),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            space.data?.state?.message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = Space4.s, end = Space4.s),
                )
            }
            if (people != null && state.isOpenNow) {
                Text(
                    "${stringResource(R.string.people_here)}: $people",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = Space4.s),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dataAge(space), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                if (space.publishesStatus) BellButton(space.name, bellOn, onBell)
                FavoriteButton(space.name, isFavorite = true, onToggle = onRemove)
            }
        }
    }
}
