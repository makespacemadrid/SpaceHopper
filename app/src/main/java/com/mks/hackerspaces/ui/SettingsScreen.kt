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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
        Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(24.dp))

        Text("Background refresh", style = MaterialTheme.typography.titleMedium)
        Text("How often widgets and notifications check the spaces.", style = MaterialTheme.typography.bodySmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            REFRESH_OPTIONS.forEach { minutes ->
                FilterChip(
                    selected = refreshInterval.coerceAtLeast(Settings.MIN_REFRESH_MINUTES) == minutes,
                    onClick = { viewModel.updateRefreshInterval(minutes) },
                    label = { Text(if (minutes < 60) "$minutes min" else "${minutes / 60} h") }
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        SettingSwitch(
            title = "Enable notifications",
            description = "Get notified when the spaces you follow (bell icon) open or close.",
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
            title = "Allow unsafe SSL",
            description = "Accept invalid or self-signed certificates. Only enable it if a space you follow " +
                "fails to load: connections to every space will no longer be verified.",
            checked = unsafeSsl,
            onCheckedChange = { viewModel.updateUnsafeSsl(it) }
        )
    }
}

@Composable
private fun SettingSwitch(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
