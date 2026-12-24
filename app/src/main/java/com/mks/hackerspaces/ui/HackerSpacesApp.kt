package com.mks.hackerspaces.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mks.hackerspaces.R
import com.mks.hackerspaces.ui.components.StateIconLoader
import com.mks.hackerspaces.ui.detail.SpaceDetailScreen
import com.mks.hackerspaces.ui.explore.ExploreScreen
import com.mks.hackerspaces.ui.home.HomeScreen
import com.mks.hackerspaces.ui.near.NearScreen
import com.mks.hackerspaces.ui.welcome.StartScreen
import com.mks.hackerspaces.ui.welcome.WelcomeScreen
import com.mks.hackerspaces.ui.welcome.startScreen
import kotlinx.coroutines.delay

private enum class Destination(val label: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Icons.Default.Favorite),
    EXPLORE(R.string.nav_explore, Icons.Default.Search),
    NEAR(R.string.nav_near, Icons.Default.NearMe),
}

/** From this width the detail sits next to the lists instead of covering them. */
private val TWO_PANE_WIDTH = 840.dp

@Composable
fun HackerSpacesApp(viewModel: SpaceViewModel) {
    var destination by rememberSaveable { mutableStateOf(Destination.HOME) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val selectedSpace by viewModel.selectedSpace.collectAsState()
    // Keeps scroll positions and open sheets while another screen covers them
    val saved = rememberSaveableStateHolder()

    // Catch up as soon as there is a network again (at startup onStart already does)
    val online = rememberIsOnline()
    var wasOffline by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(online) {
        if (online && wasOffline) viewModel.onForeground()
        wasOffline = !online
    }

    // State icons that failed are asked for again with a network or another certificate setting
    val context = LocalContext.current
    val stateIcons = remember(context) { StateIconLoader.get(context) }
    val unsafeSsl by viewModel.unsafeSsl.collectAsState(initial = false)
    stateIcons.unsafe = unsafeSsl
    LaunchedEffect(online, unsafeSsl) { if (online) stateIcons.retry() }

    // While the app stays on screen, don't let what it shows grow old
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(5 * 60 * 1000L + 1000)
                viewModel.onForeground()
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoPane = maxWidth >= TWO_PANE_WIDTH
        // A side rail from tablet width, which includes a phone on its side: height is what it lacks
        val navigation = if (maxWidth >= 600.dp) NavigationSuiteType.NavigationRail else NavigationSuiteType.NavigationBar
        val space = selectedSpace
        val main: @Composable () -> Unit = {
            saved.SaveableStateProvider("main") {
                NavigationSuiteScaffold(
                    layoutType = navigation,
                    navigationSuiteItems = {
                        Destination.entries.forEach {
                            item(
                                icon = { Icon(it.icon, contentDescription = null) },
                                label = { Text(stringResource(it.label)) },
                                selected = it == destination,
                                onClick = { destination = it },
                            )
                        }
                    }
                ) {
                    saved.SaveableStateProvider(destination) {
                        when (destination) {
                            Destination.HOME -> HomeScreen(
                                viewModel,
                                onExplore = { destination = Destination.EXPLORE },
                                onSettings = { settingsOpen = true },
                            )
                            Destination.EXPLORE -> ExploreScreen(viewModel, onSettings = { settingsOpen = true })
                            Destination.NEAR -> NearScreen(
                                viewModel,
                                onShowMap = { destination = Destination.EXPLORE },
                                onSettings = { settingsOpen = true },
                            )
                        }
                    }
                }
            }
        }

        val choice by viewModel.sourceChoice.collectAsState()
        val opening by viewModel.isOpening.collectAsState()
        val requested by viewModel.hasSelection.collectAsState()
        val start = startScreen(choice, opening, requested, available = space != null)

        when {
            start == StartScreen.WAIT -> Surface(Modifier.fillMaxSize()) {}
            start == StartScreen.WELCOME -> WelcomeScreen(choice!!.sources, viewModel::chooseSources)
            start == StartScreen.REQUESTED_SPACE && space != null -> {
                BackHandler { viewModel.clearSelectedSpace() }
                SpaceDetailScreen(space, viewModel, viewModel::clearSelectedSpace)
            }
            settingsOpen -> SettingsPage(viewModel, onBack = { settingsOpen = false })
            space == null -> main()
            twoPane -> Row(Modifier.fillMaxSize()) {
                BackHandler { viewModel.clearSelectedSpace() }
                Box(Modifier.weight(1f)) { main() }
                VerticalDivider()
                // Its start edge is not the screen's: a notch or bar there is not its problem
                SpaceDetailScreen(
                    space, viewModel, viewModel::clearSelectedSpace,
                    Modifier.width(440.dp).consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)),
                )
            }
            else -> {
                BackHandler { viewModel.clearSelectedSpace() }
                SpaceDetailScreen(space, viewModel, viewModel::clearSelectedSpace)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPage(viewModel: SpaceViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding)) { SettingsScreen(viewModel) }
    }
}
