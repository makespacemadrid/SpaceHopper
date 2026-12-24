package com.mks.hackerspaces

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.mks.hackerspaces.data.AppData
import com.mks.hackerspaces.data.catalog.Sources
import com.mks.hackerspaces.data.labs.isLabRef
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceStatus
import com.mks.hackerspaces.data.unknownSpace
import com.mks.hackerspaces.ui.theme.HackerSpacesTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class SpaceWidgetConfigurationActivity : ComponentActivity() {
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        // If the user backs out the launcher must not place the widget
        setResult(RESULT_CANCELED, resultIntent())

        setContent {
            var current by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(Unit) {
                current = SpaceWidgets.placed(applicationContext).firstOrNull { it.appWidgetId == appWidgetId }?.url
            }
            HackerSpacesTheme {
                WidgetConfigScreen(current, onSpaceSelected = ::saveAndFinish, onCancel = ::finish)
            }
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)

    private fun saveAndFinish(url: String, name: String?) {
        lifecycleScope.launch {
            try {
                SpaceWidgets.configure(applicationContext, appWidgetId, url, name)
                setResult(RESULT_OK, resultIntent())
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SpaceWidgetConfig", "Error configuring widget $appWidgetId", e)
                Toast.makeText(this@SpaceWidgetConfigurationActivity, R.string.config_error, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetConfigScreen(
    current: String?,
    onSpaceSelected: (url: String, name: String?) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val data = remember { AppData.get(context) }
    val favorites by data.settings.favorites.collectAsState(initial = emptySet())
    // Stored spaces show up at once; the sync only brings them up to date
    val spaces by data.repository.spaces.collectAsState(initial = null)
    val directory by data.repository.directory.collectAsState(initial = null)
    val sync by data.repository.sync.collectAsState()
    LaunchedEffect(Unit) { data.repository.sync() }
    var query by rememberSaveable { mutableStateOf("") }

    fun matches(space: Space) = query.isBlank() ||
        listOfNotNull(space.name, space.data?.location?.address).any { it.contains(query.trim(), ignoreCase = true) }

    // Favourites first (they work even when nothing could be loaded), then everything else
    val mine = remember(favorites, spaces, query) {
        favorites.filterNot(::isLabRef).map { spaces?.get(it) ?: unknownSpace(it) }.filter(::matches).sortedBy { it.name.lowercase() }
    }
    val sources by data.settings.sources.collectAsState(initial = Sources())
    val others = remember(favorites, directory, query, sources) {
        directory.orEmpty().takeIf { sources.spaceApi }.orEmpty().filter { it.url !in favorites && matches(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.config_title)) },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.config_cancel))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text(stringResource(R.string.config_search)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true
            )
            if (sync.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            if (sync.error != null) {
                Text(
                    stringResource(R.string.config_sync_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            if (mine.isEmpty() && others.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(
                            if (directory == null || sync.isLoading) R.string.config_loading else R.string.config_no_match
                        )
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    if (mine.isNotEmpty()) {
                        item(key = "favorites") { SectionTitle(stringResource(R.string.config_favorites)) }
                        items(mine, key = { it.url }) { SpaceRow(it, it.url == current, onSpaceSelected) }
                    }
                    if (others.isNotEmpty()) {
                        item(key = "all") { SectionTitle(stringResource(R.string.config_all)) }
                        items(others, key = { it.url }) { SpaceRow(it, it.url == current, onSpaceSelected) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}

/** A space with the status it would show in the widget right now. */
@Composable
private fun SpaceRow(space: Space, selected: Boolean, onClick: (url: String, name: String?) -> Unit) {
    val context = LocalContext.current
    val view = spaceView(space.url, space, null, null, online = true, now = System.currentTimeMillis())
    val detail = listOfNotNull(
        statusText(context, view).takeIf { view.status != SpaceStatus.UNKNOWN },
        space.data?.location?.address,
    ).joinToString(" · ").ifEmpty { space.url }

    ListItem(
        headlineContent = { Text(space.name) },
        supportingContent = { Text(detail, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            Icon(
                painterResource(statusShape(view.status, view.doubtful)),
                contentDescription = statusText(context, view),
                tint = statusTint(view.status),
                modifier = Modifier.size(24.dp)
            )
        },
        trailingContent = if (selected) {
            { Icon(Icons.Default.Check, contentDescription = stringResource(R.string.config_selected)) }
        } else null,
        colors = if (selected) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else ListItemDefaults.colors(),
        modifier = Modifier.clickable { onClick(space.url, space.name.takeIf { space.data != null }) }
    )
}

@Composable
private fun statusTint(status: SpaceStatus): Color {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    return when (status) {
        SpaceStatus.OPEN -> if (dark) Color(0xFF8BD88F) else Color(0xFF1B6E23)
        SpaceStatus.CLOSED -> if (dark) Color(0xFFFFB4AB) else Color(0xFFB3261E)
        SpaceStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
