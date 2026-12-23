package com.mks.hackerspaces

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle

/**
 * Icon only. There is room for one thing to tap, so it does the thing a glance at it asks for:
 * check again. Long-pressing it reconfigures it, as with any widget.
 */
class SpaceWidgetMinimal : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(ICON, LABELLED))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideSpaces(context) { spaces ->
            GlanceTheme {
                val space = singleSpace(context, spaces)
                if (space == null) {
                    Message(
                        context.getString(R.string.widget_choose_short),
                        actionStartActivity(SpaceWidgets.configureIntent(context, appWidgetId))
                    )
                } else {
                    Icon(space)
                }
            }
        }
    }

    private companion object {
        val ICON = DpSize(40.dp, 40.dp)
        /** Room to write the status and the name too. */
        val LABELLED = DpSize(80.dp, 90.dp)
    }
}

@Composable
private fun Message(text: String, onClick: Action) {
    Box(modifier = widgetSurface(onClick).padding(2.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 11.sp, textAlign = TextAlign.Center),
            maxLines = 2
        )
    }
}

@Composable
private fun Icon(space: SingleSpace) {
    val context = LocalContext.current
    val view = space.view
    val size = LocalSize.current
    val labelled = size.height >= 90.dp
    val surface = widgetSurface(actionRunCallback<RefreshSpaceWidgetAction>()).padding(4.dp)
    val small = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp, textAlign = TextAlign.Center)

    // While fetching, the icon gives way to the refresh symbol: the tap was heard
    val symbol: @Composable () -> Unit = {
        val edge = min(min(size.width, size.height) - 12.dp, if (labelled) 40.dp else 64.dp)
        val icon = space.icon
        when {
            view.refreshing -> Image(
                provider = ImageProvider(R.drawable.ic_widget_refresh),
                contentDescription = context.getString(R.string.widget_updating),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(edge)
            )
            icon != null -> Box(modifier = GlanceModifier.size(edge), contentAlignment = Alignment.BottomEnd) {
                Image(
                    provider = ImageProvider(icon),
                    contentDescription = view.name,
                    contentScale = ContentScale.Fit,
                    modifier = GlanceModifier.fillMaxSize()
                )
                StatusShape(view, edge * 0.45f)
            }
            else -> StatusShape(view, edge)
        }
    }

    if (!labelled) {
        Box(modifier = surface, contentAlignment = Alignment.Center) { symbol() }
    } else {
        Column(
            modifier = surface,
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            symbol()
            Text(
                statusText(context, view),
                style = small.copy(color = statusColor(view.status), fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Text(view.name, style = small, maxLines = 1)
            Text(
                view.dataAt?.let { formatTime(context, it) } ?: ageText(context, view),
                style = small,
                maxLines = 1
            )
        }
    }
}
