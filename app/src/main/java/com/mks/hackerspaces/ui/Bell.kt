package com.mks.hackerspaces.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mks.hackerspaces.data.isBellOn

internal class Bell(val isOn: (url: String) -> Boolean, val toggle: (url: String) -> Unit)

/**
 * The per-space bell. Turning it on makes sure notifications can actually arrive: asks for the
 * permission if needed and turns the global switch on.
 */
@Composable
internal fun rememberBell(viewModel: SpaceViewModel): Bell {
    val context = LocalContext.current
    val watched by viewModel.notificationSpaces.collectAsState(initial = emptySet<String>())
    val enabled by viewModel.notificationsEnabled.collectAsState(initial = false)
    val notifications = remember(context) { NotificationManagerCompat.from(context) }
    var canNotify by remember { mutableStateOf(notifications.areNotificationsEnabled()) }
    var pendingUrl by rememberSaveable { mutableStateOf<String?>(null) }

    // The user may have changed it in the system settings meanwhile
    LifecycleResumeEffect(Unit) {
        canNotify = notifications.areNotificationsEnabled()
        onPauseOrDispose { }
    }

    fun turnOn(url: String) {
        canNotify = notifications.areNotificationsEnabled()
        if (canNotify) {
            viewModel.watch(url)
        } else {
            Toast.makeText(context, "Notifications are blocked for SpaceHopper in the system settings", Toast.LENGTH_LONG).show()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingUrl?.let(::turnOn)
        pendingUrl = null
    }

    return Bell(
        isOn = { isBellOn(it, watched, enabled, canNotify) },
        toggle = { url ->
            when {
                isBellOn(url, watched, enabled, canNotify) -> viewModel.unwatch(url)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED -> {
                    pendingUrl = url
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                else -> turnOn(url)
            }
        }
    )
}
