package com.mks.hackerspaces

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.unit.ColorProvider
import com.mks.hackerspaces.data.model.SpaceStatus
import com.mks.hackerspaces.ui.theme.DarkStatusColors
import com.mks.hackerspaces.ui.theme.LightStatusColors

/*
 * Pieces shared by the widgets. Status is never told by colour alone: each one has its own shape
 * (circle with a tick, square with a cross, diamond with a question mark), hollow when doubtful,
 * and wherever there is room it is also written.
 */

/** Background, rounded corners and what tapping anywhere on the widget does. */
@Composable
internal fun widgetSurface(onClick: Action): GlanceModifier = GlanceModifier
    .fillMaxSize()
    .appWidgetBackground()
    .background(GlanceTheme.colors.widgetBackground)
    .cornerRadius(20.dp)
    .clickable(onClick)

@DrawableRes
internal fun statusShape(status: SpaceStatus, doubtful: Boolean): Int = when (status) {
    SpaceStatus.OPEN -> if (doubtful) R.drawable.ic_status_open_old else R.drawable.ic_status_open
    SpaceStatus.CLOSED -> if (doubtful) R.drawable.ic_status_closed_old else R.drawable.ic_status_closed
    SpaceStatus.UNKNOWN -> R.drawable.ic_status_unknown
}

internal fun statusColor(status: SpaceStatus): ColorProvider = when (status) {
    SpaceStatus.OPEN -> ColorProvider(day = LightStatusColors.open.main, night = DarkStatusColors.open.main)
    SpaceStatus.CLOSED -> ColorProvider(day = LightStatusColors.closed.main, night = DarkStatusColors.closed.main)
    SpaceStatus.UNKNOWN -> ColorProvider(day = LightStatusColors.unknown.main, night = DarkStatusColors.unknown.main)
}

@Composable
internal fun StatusShape(view: SpaceView, size: Dp) {
    Image(
        provider = ImageProvider(statusShape(view.status, view.doubtful)),
        contentDescription = statusText(LocalContext.current, view),
        colorFilter = ColorFilter.tint(statusColor(view.status)),
        modifier = GlanceModifier.size(size)
    )
}

@Composable
internal fun RefreshButton(size: Dp) {
    Box(
        modifier = GlanceModifier
            .size(size)
            .cornerRadius(size / 2)
            .clickable(actionRunCallback<RefreshSpaceWidgetAction>()),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_refresh),
            contentDescription = LocalContext.current.getString(R.string.widget_refresh),
            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            modifier = GlanceModifier.size(22.dp)
        )
    }
}

internal fun statusText(context: Context, view: SpaceView): String = context.getString(
    when (view.status) {
        SpaceStatus.OPEN -> if (view.doubtful) R.string.widget_status_was_open else R.string.widget_status_open
        SpaceStatus.CLOSED -> if (view.doubtful) R.string.widget_status_was_closed else R.string.widget_status_closed
        SpaceStatus.UNKNOWN -> R.string.widget_status_unknown
    }
)

/** Status in the few characters an icon widget has: what went wrong, or the status in doubt. */
internal fun tinyText(context: Context, view: SpaceView): String = when {
    view.refreshing -> context.getString(R.string.widget_updating)
    view.problem == Problem.OFFLINE -> context.getString(R.string.widget_offline)
    view.problem == Problem.UNREACHABLE -> context.getString(R.string.widget_unreachable)
    view.doubtful && view.status == SpaceStatus.OPEN -> context.getString(R.string.widget_status_open_doubt)
    view.doubtful && view.status == SpaceStatus.CLOSED -> context.getString(R.string.widget_status_closed_doubt)
    else -> statusText(context, view)
}

/** When the data is from and, if the space could not be reached, why. */
internal fun timeText(context: Context, view: SpaceView): String {
    val dataAt = view.dataAt
    return when {
        view.refreshing || dataAt == null -> ageText(context, view)
        view.problem != Problem.NONE -> context.getString(
            R.string.widget_problem_short,
            context.getString(if (view.problem == Problem.OFFLINE) R.string.widget_offline else R.string.widget_unreachable),
            formatTime(context, dataAt)
        )
        else -> formatTime(context, dataAt)
    }
}

/** How old the data is, or what is going on instead. */
internal fun ageText(context: Context, view: SpaceView, withSince: Boolean = false): String {
    val problem = when (view.problem) {
        Problem.OFFLINE -> context.getString(R.string.widget_offline)
        Problem.UNREACHABLE -> context.getString(R.string.widget_unreachable)
        Problem.NONE -> null
    }
    val dataAt = view.dataAt
    return when {
        view.refreshing -> context.getString(if (dataAt == null) R.string.widget_loading else R.string.widget_updating)
        dataAt == null -> problem ?: context.getString(R.string.widget_tap_refresh)
        problem != null -> context.getString(R.string.widget_problem_at, problem, formatTime(context, dataAt))
        view.doubtful -> context.getString(R.string.widget_old_at, formatTime(context, dataAt))
        withSince && view.since != null ->
            context.getString(R.string.widget_updated_since, formatTime(context, view.since), formatTime(context, dataAt))
        else -> context.getString(R.string.widget_updated, formatTime(context, dataAt))
    }
}

/** Status and time in one short line. */
internal fun shortLine(context: Context, view: SpaceView): String {
    val dataAt = view.dataAt ?: return ageText(context, view)
    val detail = if (view.refreshing) context.getString(R.string.widget_updating) else formatTime(context, dataAt)
    return "${statusText(context, view)} · $detail"
}

/** Time of day for today's timestamps, a short date otherwise. */
internal fun formatTime(context: Context, millis: Long): String =
    if (DateUtils.isToday(millis)) DateFormat.getTimeFormat(context).format(millis)
    else DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
