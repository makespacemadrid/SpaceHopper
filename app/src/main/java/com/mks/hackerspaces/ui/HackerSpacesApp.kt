package com.mks.hackerspaces.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
fun HackerSpacesApp(viewModel: SpaceViewModel) {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestinations.MY_SPACES) }
    val selectedSpace by viewModel.selectedSpace.collectAsState()

    if (selectedSpace != null) {
        BackHandler { viewModel.clearSelectedSpace() }
        SpaceDetailScreen(
            space = selectedSpace!!,
            viewModel = viewModel,
            onBack = { viewModel.clearSelectedSpace() }
        )
    } else {
        NavigationSuiteScaffold(
            navigationSuiteItems = {
                AppDestinations.entries.forEach {
                    item(
                        icon = {
                            Icon(
                                it.icon,
                                contentDescription = it.label
                            )
                        },
                        label = { Text(it.label) },
                        selected = it == currentDestination,
                        onClick = { currentDestination = it }
                    )
                }
            }
        ) {
            Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    when (currentDestination) {
                        AppDestinations.MY_SPACES -> MySpacesScreen(viewModel)
                        AppDestinations.DIRECTORY -> DirectoryScreen(viewModel)
                        AppDestinations.MAP -> MapScreen(viewModel)
                        AppDestinations.SETTINGS -> SettingsScreen(viewModel)
                    }
                }
            }
        }
    }
}

enum class AppDestinations(
    val label: String,
    val icon: ImageVector,
) {
    MY_SPACES("MySpaces", Icons.Default.Favorite),
    DIRECTORY("Directory", Icons.AutoMirrored.Filled.List),
    MAP("Map", Icons.Default.LocationOn),
    SETTINGS("Settings", Icons.Default.Settings)
}
