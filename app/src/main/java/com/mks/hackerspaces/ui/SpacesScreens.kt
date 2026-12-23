package com.mks.hackerspaces.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceStatus

@Composable
fun MySpacesScreen(viewModel: SpaceViewModel) {
    val mySpaces by viewModel.mySpaces.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val sync by viewModel.sync.collectAsState()
    val bell = rememberBell(viewModel)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            SyncBanner(sync)
            val spaces = mySpaces
            if (spaces != null && spaces.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No favorite spaces yet. Add some from the Directory!")
                }
            } else {
                LazyColumn {
                    items(spaces.orEmpty(), key = { it.url }) { space ->
                        SpaceItem(
                            space = space,
                            onClick = { viewModel.selectSpace(space.url) },
                            onRemove = { viewModel.toggleFavorite(space.url) },
                            isNotify = bell.isOn(space.url),
                            onToggleNotify = { bell.toggle(space.url) }
                        )
                    }
                }
            }
        }
        if (isRefreshing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }

        FloatingActionButton(
            onClick = { viewModel.refreshMySpaces() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh Status")
        }
    }
}

@Composable
fun DirectoryScreen(viewModel: SpaceViewModel) {
    val directory by viewModel.directory.collectAsState()
    val favorites by viewModel.favorites.collectAsState(initial = emptySet<String>())
    val sync by viewModel.sync.collectAsState()
    var searchQuery by rememberSaveable { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                placeholder = { Text("Search spaces...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                singleLine = true
            )
            SyncBanner(sync)
            if (sync.isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            LazyColumn {
                val filteredItems = directory.orEmpty().filter { it.name.contains(searchQuery, ignoreCase = true) }

                items(filteredItems, key = { it.url }) { space ->
                    DirectoryItem(
                        name = space.name,
                        isFavorite = favorites.contains(space.url),
                        onToggleFavorite = { viewModel.toggleFavorite(space.url) }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { viewModel.refreshDirectory() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh Directory")
        }
    }
}

@Composable
fun SpaceItem(
    space: Space,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    isNotify: Boolean,
    onToggleNotify: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp)
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val status = space.status
            val isOpen = status == SpaceStatus.OPEN
            val iconUrl = when (status) {
                SpaceStatus.OPEN -> space.data?.state?.icon?.open
                SpaceStatus.CLOSED -> space.data?.state?.icon?.closed
                SpaceStatus.UNKNOWN -> null
            }

            if (iconUrl != null) {
                Image(
                    painter = rememberAsyncImagePainter(iconUrl),
                    contentDescription = null,
                    modifier = Modifier.size(40.dp)
                )
            } else {
                 Icon(
                     if (isOpen) Icons.Default.Home else Icons.Default.Info, // Placeholder if no icon
                     contentDescription = null,
                     tint = status.color,
                     modifier = Modifier.size(40.dp)
                 )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = space.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(text = status.displayName, color = status.color)
                Text(text = dataAge(space), style = MaterialTheme.typography.bodySmall)
            }
            
            IconButton(onClick = onToggleNotify) {
                 Icon(
                    imageVector = if (isNotify) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                    contentDescription = if (isNotify) "Disable notifications" else "Enable notifications",
                    tint = if (isNotify) MaterialTheme.colorScheme.primary else LocalContentColor.current.copy(alpha = 0.3f)
                )
            }

            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Delete, contentDescription = "Remove")
            }
        }
    }
}


@Composable
fun DirectoryItem(
    name: String,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.Add,
                    contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                    tint = if (isFavorite) Color.Red else LocalContentColor.current
                )
            }
        }
    }
}
