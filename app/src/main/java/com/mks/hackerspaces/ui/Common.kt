package com.mks.hackerspaces.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mks.hackerspaces.data.SyncState
import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceStatus

internal val SpaceStatus.displayName: String
    get() = when (this) {
        SpaceStatus.OPEN -> "Open"
        SpaceStatus.CLOSED -> "Closed"
        SpaceStatus.UNKNOWN -> "Unknown"
    }

internal val SpaceStatus.color: Color
    get() = when (this) {
        SpaceStatus.OPEN -> Color(0xFF43A047)
        SpaceStatus.CLOSED -> Color(0xFFE53935)
        SpaceStatus.UNKNOWN -> Color.Gray
    }

private fun relativeTime(millis: Long): CharSequence =
    DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)

/** How old what we show about a space is. */
internal fun dataAge(space: Space): String {
    if (space.freshness == Freshness.NO_DATA) {
        return if (space.refreshFailed) "Couldn't reach the space" else "No data yet"
    }
    return buildString {
        append(space.dataAt?.let { "Data from ${relativeTime(it)}" } ?: "Data of unknown age")
        if (space.freshness == Freshness.STALE) append(" · may be out of date")
        if (space.refreshFailed) append(" · couldn't reach the space")
    }
}

/** Shown only when the last synchronisation failed. */
@Composable
internal fun SyncBanner(sync: SyncState, modifier: Modifier = Modifier) {
    val error = sync.error ?: return
    val saved = sync.syncedAt?.let { "Showing data saved ${relativeTime(it)}." } ?: "Check your connection."
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = modifier.fillMaxWidth()) {
        Text(
            "Couldn't update the space list ($error). $saved",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(8.dp)
        )
    }
}
