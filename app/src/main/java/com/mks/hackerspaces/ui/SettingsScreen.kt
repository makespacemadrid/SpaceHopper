package com.mks.hackerspaces.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mks.hackerspaces.R
import com.mks.hackerspaces.data.catalog.Sources
import com.mks.hackerspaces.data.local.Settings

private val REFRESH_OPTIONS = listOf(15L, 30L, 60L, 120L, 240L)

@Composable
fun SettingsScreen(viewModel: SpaceViewModel) {
    val context = LocalContext.current
    val refreshInterval by viewModel.refreshInterval.collectAsState(initial = Settings.DEFAULT_REFRESH_MINUTES)
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState(initial = false)
    val unsafeSsl by viewModel.unsafeSsl.collectAsState(initial = false)

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.updateNotificationsEnabled(granted)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        SourceSettings(viewModel)
        Spacer(modifier = Modifier.height(16.dp))

        Text(stringResource(R.string.settings_check_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.settings_check_description), style = MaterialTheme.typography.bodySmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            REFRESH_OPTIONS.forEach { minutes ->
                FilterChip(
                    selected = refreshInterval.coerceAtLeast(Settings.MIN_REFRESH_MINUTES) == minutes,
                    onClick = { viewModel.updateRefreshInterval(minutes) },
                    label = {
                        Text(
                            if (minutes < 60) stringResource(R.string.settings_minutes, minutes.toInt())
                            else stringResource(R.string.settings_hours, (minutes / 60).toInt())
                        )
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        SettingSwitch(
            title = stringResource(R.string.settings_notifications_title),
            description = stringResource(R.string.settings_notifications_text),
            checked = notificationsEnabled,
            onCheckedChange = { enabled ->
                val needsPermission = enabled &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                if (needsPermission) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.updateNotificationsEnabled(enabled)
                }
            }
        )
        Spacer(modifier = Modifier.height(16.dp))

        SettingSwitch(
            title = stringResource(R.string.settings_ssl_title),
            description = stringResource(R.string.settings_ssl_text),
            checked = unsafeSsl,
            onCheckedChange = { viewModel.updateUnsafeSsl(it) }
        )
    }
}

@Composable
private fun SourceSettings(viewModel: SpaceViewModel) {
    val sources by viewModel.sources.collectAsState()
    Text(stringResource(R.string.settings_sources_title), style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(8.dp))
    SourceSwitches(sources, onChange = { next -> viewModel.updateSources { next } })
}

/** One switch per source, never both off. Shared with the first run selector. */
@Composable
internal fun SourceSwitches(sources: Sources, onChange: (Sources) -> Unit, fablabsNote: String? = null) {
    SettingSwitch(
        title = "SpaceAPI",
        description = stringResource(R.string.settings_source_spaceapi),
        checked = sources.spaceApi,
        enabled = !sources.spaceApi || sources.fablabs,
        onCheckedChange = { on -> onChange(sources.with(spaceApi = on)) },
    )
    Spacer(modifier = Modifier.height(8.dp))
    SettingSwitch(
        title = "fablabs.io",
        description = listOfNotNull(stringResource(R.string.settings_source_fablabs), fablabsNote).joinToString(" "),
        checked = sources.fablabs,
        enabled = !sources.fablabs || sources.spaceApi,
        onCheckedChange = { on -> onChange(sources.with(fablabs = on)) },
    )
    if (!sources.both) {
        Text(
            stringResource(R.string.settings_source_last),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
