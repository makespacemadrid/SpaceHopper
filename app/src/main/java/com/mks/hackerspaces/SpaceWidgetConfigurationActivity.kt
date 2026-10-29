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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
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
            HackerSpacesTheme {
                WidgetConfigScreen(onSpaceSelected = ::saveAndFinish)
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
                Toast.makeText(this@SpaceWidgetConfigurationActivity, "Error configuring widget", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

private sealed interface DirectoryState {
    data object Loading : DirectoryState
    data class Loaded(val directory: Map<String, String>) : DirectoryState
    data object Failed : DirectoryState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetConfigScreen(onSpaceSelected: (url: String, name: String?) -> Unit) {
    val context = LocalContext.current
    val repo = remember { SpaceRepository(context) }
    val favorites by repo.favorites.collectAsState(initial = emptySet())
    val directoryState by produceState<DirectoryState>(DirectoryState.Loading) {
        value = try {
            DirectoryState.Loaded(repo.getDirectory())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DirectoryState.Failed
        }
    }
    var query by rememberSaveable { mutableStateOf("") }

    val directory = (directoryState as? DirectoryState.Loaded)?.directory.orEmpty()
    val urlToName = remember(directory) { directory.entries.associate { (name, url) -> url to name } }
    // Favorites first (they work even when the directory can't be loaded), then everything else
    val entries = remember(favorites, directory, query) {
        val favoriteEntries = favorites.map { url -> Triple(url, urlToName[url], true) }
        val others = directory.entries
            .filter { it.value !in favorites }
            .sortedBy { it.key.lowercase() }
            .map { (name, url) -> Triple(url, name, false) }
        (favoriteEntries + others).filter { (url, name, _) ->
            query.isBlank() || (name ?: url).contains(query, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Choose a space") }) }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                placeholder = { Text("Search spaces…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true
            )

            when {
                entries.isNotEmpty() -> LazyColumn {
                    items(entries, key = { it.first }) { (url, name, isFavorite) ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .clickable { onSpaceSelected(url, name) },
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            ListItem(
                                headlineContent = { Text(name ?: url) },
                                supportingContent = if (name != null) {
                                    { Text(url, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
                                } else null,
                                trailingContent = if (isFavorite) {
                                    { Icon(Icons.Default.Favorite, contentDescription = "Favorite", tint = Color.Red) }
                                } else null
                            )
                        }
                    }
                }

                directoryState == DirectoryState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                else -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (directoryState == DirectoryState.Failed) "Couldn't load the SpaceAPI directory. Check your connection."
                        else "No spaces match your search."
                    )
                }
            }
        }
    }
}
