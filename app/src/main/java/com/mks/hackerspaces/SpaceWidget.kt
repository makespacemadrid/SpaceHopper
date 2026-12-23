package com.mks.hackerspaces

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.mks.hackerspaces.data.model.SpaceStatus
import java.net.URI

class SpaceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            GlanceTheme {
                SpaceWidgetContent(
                    state = WidgetSpaceState.from(currentState<Preferences>()),
                    configureAction = actionStartActivity(SpaceWidgets.configureIntent(context, appWidgetId))
                )
            }
        }
    }
}

@Composable
private fun SpaceWidgetContent(state: WidgetSpaceState, configureAction: Action) {
    val context = LocalContext.current
    val primaryText = GlanceTheme.colors.onSurface
    val secondaryText = GlanceTheme.colors.onSurfaceVariant

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .clickable(if (state.isConfigured) actionRunCallback<RefreshSpaceWidgetAction>() else configureAction)
            .padding(12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        when {
            !state.isConfigured -> CenteredMessage("Tap to choose a space", null, primaryText, secondaryText)

            !state.hasData -> CenteredMessage(
                title = state.displayName,
                subtitle = when {
                    state.isLoading -> "Loading…"
                    state.hasError -> "Couldn't reach the space · tap to retry"
                    else -> "Tap to load"
                },
                primary = primaryText,
                secondary = secondaryText
            )

            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                StatusIcon(state, GlanceModifier.size(48.dp))
                Spacer(GlanceModifier.width(12.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = state.displayName,
                        style = TextStyle(color = primaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.height(2.dp))
                    Text(
                        text = state.status.label,
                        style = TextStyle(color = statusColor(state.status), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.height(2.dp))
                    Text(
                        text = footer(context, state),
                        style = TextStyle(color = secondaryText, fontSize = 11.sp),
                        maxLines = 2
                    )
                }
            }
        }
    }
}

private fun footer(context: Context, state: WidgetSpaceState): String {
    val updated = formatTime(context, state.updatedAt!!)
    return when {
        state.isLoading -> "Updating…"
        state.hasError -> "Offline · last seen $updated"
        state.lastChange != null -> "Since ${formatTime(context, state.lastChange)} · updated $updated"
        else -> "Updated $updated"
    }
}

@Composable
private fun CenteredMessage(title: String, subtitle: String?, primary: ColorProvider, secondary: ColorProvider) {
    Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = TextStyle(color = primary, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 2)
        if (subtitle != null) {
            Spacer(GlanceModifier.height(4.dp))
            Text(subtitle, style = TextStyle(color = secondary, fontSize = 11.sp), maxLines = 2)
        }
    }
}

/** The space's own status icon if it publishes one, a coloured dot otherwise. */
@Composable
internal fun StatusIcon(state: WidgetSpaceState, modifier: GlanceModifier) {
    val bitmap = rememberIcon(state)
    if (bitmap != null) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = state.status.label,
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Box(
                modifier = GlanceModifier
                    .size(24.dp)
                    .cornerRadius(12.dp)
                    .background(statusColor(state.status))
            ) {}
        }
    }
}

@Composable
private fun rememberIcon(state: WidgetSpaceState): Bitmap? =
    remember(state.iconPath, state.updatedAt) {
        state.iconPath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
    }

/** Space name, or its host while we don't know the name yet (e.g. it was never reached). */
private val WidgetSpaceState.displayName: String
    get() = name ?: url?.let { runCatching { URI(it).host }.getOrNull() } ?: "SpaceHopper"

internal val SpaceStatus.label: String
    get() = when (this) {
        SpaceStatus.OPEN -> "OPEN"
        SpaceStatus.CLOSED -> "CLOSED"
        SpaceStatus.UNKNOWN -> "UNKNOWN"
    }

internal fun statusColor(status: SpaceStatus): ColorProvider = when (status) {
    SpaceStatus.OPEN -> ColorProvider(day = Color(0xFF2E7D32), night = Color(0xFF81C784))
    SpaceStatus.CLOSED -> ColorProvider(day = Color(0xFFC62828), night = Color(0xFFE57373))
    SpaceStatus.UNKNOWN -> ColorProvider(day = Color(0xFF757575), night = Color(0xFFBDBDBD))
}

/** Time of day for today's timestamps, a short date otherwise. */
private fun formatTime(context: Context, millis: Long): String =
    if (DateUtils.isToday(millis)) DateFormat.getTimeFormat(context).format(millis)
    else DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
