package com.mks.hackerspaces.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import android.net.Network
import android.net.ConnectivityManager
import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mks.hackerspaces.R
import com.mks.hackerspaces.data.SyncState
import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.data.model.Space

@get:StringRes
internal val MarkerState.label: Int
    get() = when (this) {
        MarkerState.OPEN -> R.string.status_open
        MarkerState.CLOSED -> R.string.status_closed
        MarkerState.UNKNOWN -> R.string.status_unknown
        MarkerState.STALE_OPEN -> R.string.status_stale_open
        MarkerState.STALE_CLOSED -> R.string.status_stale_closed
        MarkerState.NO_STATUS -> R.string.status_none
    }

/** What kind of place it is, by where it is registered. */
@get:StringRes
internal val Space.kindLabel: Int
    get() = when {
        !publishesStatus -> R.string.kind_fablab
        lab != null -> R.string.kind_both
        else -> R.string.kind_hackerspace
    }

/** "3 minutes ago", or "just now" rather than "0 minutes ago". */
@Composable
@ReadOnlyComposable
internal fun relativeTime(millis: Long): String {
    val now = System.currentTimeMillis()
    return if (now - millis in 0 until DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.just_now)
    // Always used inside a sentence; Spanish comes capitalised ("Hace 2 minutos")
    else DateUtils.getRelativeTimeSpanString(millis, now, DateUtils.MINUTE_IN_MILLIS).toString()
        .replaceFirstChar { it.lowercase() }
}

/** "since 2 hours ago", for a space whose status is current and says when it changed. */
@Composable
internal fun since(space: Space): String? {
    val seconds = space.data?.state?.lastChange?.takeIf { it > 0 } ?: return null
    if (space.markerState != MarkerState.OPEN && space.markerState != MarkerState.CLOSED) return null
    return stringResource(R.string.since, relativeTime(seconds * 1000))
}

/** How old what we show about a space is. */
@Composable
internal fun dataAge(space: Space): String {
    if (!space.publishesStatus) return stringResource(R.string.source_fablabs)
    if (space.freshness == Freshness.NO_DATA) {
        return stringResource(if (space.refreshFailed) R.string.data_none_unreachable else R.string.data_none)
    }
    val parts = mutableListOf(
        space.dataAt?.let { stringResource(R.string.data_from, relativeTime(it)) }
            ?: stringResource(R.string.data_unknown_age)
    )
    if (space.freshness == Freshness.STALE) parts += stringResource(R.string.data_stale)
    if (space.refreshFailed) parts += stringResource(R.string.data_unreachable)
    return parts.joinToString(" · ")
}

/** Shown only when the last synchronisation failed. */
@Composable
internal fun SyncBanner(sync: SyncState, modifier: Modifier = Modifier) {
    if (sync.error == null) return
    val text = sync.syncedAt?.let { stringResource(R.string.sync_error_saved, relativeTime(it)) }
        ?: stringResource(R.string.sync_error_nothing)
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
}

@Composable
internal fun rememberIsOnline(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager }
    var online by remember { mutableStateOf(manager.activeNetwork != null) }
    DisposableEffect(manager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = true }
            override fun onLost(network: Network) { online = false }
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    return online
}
