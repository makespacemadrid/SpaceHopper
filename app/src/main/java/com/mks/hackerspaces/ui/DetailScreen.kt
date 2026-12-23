package com.mks.hackerspaces.ui

import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import com.mks.hackerspaces.WidgetPinnedReceiver
import com.mks.hackerspaces.data.model.Space

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaceDetailScreen(space: Space, viewModel: SpaceViewModel, onBack: () -> Unit) {
    val bell = rememberBell(viewModel)
    val isNotify = bell.isOn(space.url)
    val data = space.data

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(space.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val context = LocalContext.current
                    var showWidgetMenu by remember { mutableStateOf(false) }
                    if (WidgetPinnedReceiver.isPinningSupported(context)) {
                        Box {
                            IconButton(onClick = { showWidgetMenu = true }) {
                                Icon(Icons.Default.Widgets, contentDescription = "Add widget to home screen")
                            }
                            DropdownMenu(expanded = showWidgetMenu, onDismissRequest = { showWidgetMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Status widget") },
                                    onClick = {
                                        showWidgetMenu = false
                                        WidgetPinnedReceiver.requestPin(context, space, minimal = false)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Icon widget") },
                                    onClick = {
                                        showWidgetMenu = false
                                        WidgetPinnedReceiver.requestPin(context, space, minimal = true)
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = { bell.toggle(space.url) }) {
                        Icon(
                            imageVector = if (isNotify) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                            contentDescription = if (isNotify) "Disable notifications" else "Enable notifications",
                            tint = if (isNotify) MaterialTheme.colorScheme.primary else LocalContentColor.current.copy(alpha = 0.3f)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (data?.logo != null) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(data.logo),
                        contentDescription = "Space Logo",
                        modifier = Modifier
                            .size(120.dp)
                            .padding(bottom = 16.dp)
                    )
                }
            }

            Text("Address: ${data?.location?.address ?: "Unknown"}")
            Spacer(modifier = Modifier.height(8.dp))
            Text("Status: ${space.status.displayName}", color = space.status.color)
            data?.state?.message?.let { Text(it) }
            data?.state?.lastChange?.let { seconds ->
                Text(
                    "Since: " + DateUtils.getRelativeTimeSpanString(
                        seconds * 1000, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
                    )
                )
            }
            Text(dataAge(space), style = MaterialTheme.typography.bodySmall)

            data?.contact?.let { contact ->
                Spacer(modifier = Modifier.height(16.dp))
                Text("Contact", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                contact.phone?.let { Text("Phone: $it") }
                contact.email?.let { Text("Email: $it") }
                contact.twitter?.let { Text("Twitter: $it") }
                contact.instagram?.let { Text("Instagram: $it") }
            }

            data?.sensors?.let { sensors ->
                Spacer(modifier = Modifier.height(16.dp))
                Text("Sensors", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                
                sensors.temperature.forEach { sensor ->
                    Text("Temperature (${sensor.location ?: "Unknown"}): ${sensor.value ?: "?"} ${sensor.unit.orEmpty()}")
                }
                sensors.humidity.forEach { sensor ->
                    Text("Humidity (${sensor.location ?: "Unknown"}): ${sensor.value ?: "?"} ${sensor.unit.orEmpty()}")
                }
                sensors.powerConsumption.forEach { sensor ->
                    Text("Power (${sensor.location ?: "Unknown"}): ${sensor.value ?: "?"} ${sensor.unit.orEmpty()}")
                }
            }
        }
    }
}
