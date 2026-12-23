package com.mks.hackerspaces

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle

/**
 * One space. Tapping it opens its detail in the app; the button asks the space again.
 * Unconfigured, it opens the space chooser.
 */
class SpaceWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(
        setOf(TINY, SHORT, MEDIUM, WIDE, NARROW_TALL, TALL, NARROW_LARGE, LARGE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideSpaces(context) { spaces ->
            GlanceTheme {
                val space = singleSpace(context, spaces)
                if (space == null) Unconfigured(appWidgetId) else Card(context, space)
            }
        }
    }

    private companion object {
        /** Name and one line. */
        val TINY = DpSize(110.dp, 40.dp)
        val SHORT = DpSize(180.dp, 40.dp)
        /** Name, status and age. */
        val MEDIUM = DpSize(180.dp, 72.dp)
        /** The same, with the space's image beside them. */
        val WIDE = DpSize(250.dp, 72.dp)
        val NARROW_TALL = DpSize(110.dp, 100.dp)
        /** Adds the space's message. */
        val TALL = DpSize(180.dp, 130.dp)
        /** Room for a long name and a whole message, at either width. */
        val NARROW_LARGE = DpSize(180.dp, 180.dp)
        val LARGE = DpSize(250.dp, 180.dp)
    }
}

@Composable
private fun Unconfigured(appWidgetId: Int) {
    val context = LocalContext.current
    Box(
        modifier = widgetSurface(actionStartActivity(SpaceWidgets.configureIntent(context, appWidgetId)))
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            context.getString(R.string.widget_choose),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, textAlign = TextAlign.Center),
            maxLines = 2
        )
    }
}

@Composable
private fun Card(context: Context, space: SingleSpace) {
    val view = space.view
    val size = LocalSize.current
    val surface = widgetSurface(actionStartActivity(SpaceWidgets.openIntent(context, view.url)))
    val nameStyle = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    val statusStyle = TextStyle(color = statusColor(view.status), fontSize = 14.sp, fontWeight = FontWeight.Bold)
    val detailStyle = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp)

    when {
        // A single short row: everything in two lines
        size.height < 72.dp -> Row(
            modifier = surface.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusShape(view, if (size.width < 180.dp) 20.dp else 28.dp)
            Spacer(GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(view.name, style = nameStyle.copy(fontSize = 13.sp), maxLines = 1)
                Text(
                    shortLine(context, view),
                    style = detailStyle.copy(color = statusColor(view.status)),
                    maxLines = 1
                )
            }
            if (size.width >= 180.dp) RefreshButton(40.dp)
        }

        // Narrow but tall: stacked
        size.width < 180.dp -> Column(
            modifier = surface.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            StatusShape(view, 32.dp)
            Spacer(GlanceModifier.height(4.dp))
            Text(view.name, style = nameStyle.copy(fontSize = 13.sp, textAlign = TextAlign.Center), maxLines = 1)
            Text(statusText(context, view), style = statusStyle.copy(fontSize = 13.sp), maxLines = 1)
            Text(ageText(context, view), style = detailStyle.copy(textAlign = TextAlign.Center), maxLines = 2)
        }

        // The name takes the whole width: beside an image and a button it would not fit
        size.height < 130.dp && size.width < 250.dp -> Column(
            modifier = surface.padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(view.name, style = nameStyle.copy(fontSize = 14.sp), maxLines = 1)
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusShape(view, 16.dp)
                        Spacer(GlanceModifier.width(6.dp))
                        Text(statusText(context, view), style = statusStyle.copy(fontSize = 13.sp), maxLines = 1)
                    }
                    Text(ageText(context, view), style = detailStyle, maxLines = 1)
                }
                RefreshButton(36.dp)
            }
        }

        size.height < 130.dp -> Row(
            modifier = surface.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Emblem(space, 44)
            Spacer(GlanceModifier.width(12.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(view.name, style = nameStyle, maxLines = 1)
                Text(statusText(context, view), style = statusStyle, maxLines = 1)
                Text(ageText(context, view), style = detailStyle, maxLines = 1)
            }
            RefreshButton(44.dp)
        }

        else -> Column(modifier = surface.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    view.name,
                    style = nameStyle.copy(fontSize = 17.sp),
                    maxLines = if (size.height >= 180.dp) 2 else 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                RefreshButton(44.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Emblem(space, 40)
                Spacer(GlanceModifier.width(10.dp))
                Text(
                    statusText(context, view),
                    style = statusStyle.copy(fontSize = if (size.width < 250.dp) 16.sp else 20.sp),
                    maxLines = 2
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                view.message?.let {
                    Text(
                        it,
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp),
                        maxLines = if (size.height >= 180.dp) 5 else 1,
                        modifier = GlanceModifier.padding(end = 8.dp)
                    )
                }
            }
            Text(ageText(context, view, withSince = size.width >= 250.dp), style = detailStyle, maxLines = 1)
        }
    }
}

/** The space's own status image with our status shape on its corner, or just the shape. */
@Composable
private fun Emblem(space: SingleSpace, sizeDp: Int) {
    val icon = space.icon
    if (icon == null) {
        StatusShape(space.view, sizeDp.dp)
    } else {
        Box(modifier = GlanceModifier.size(sizeDp.dp), contentAlignment = Alignment.BottomEnd) {
            Image(
                provider = ImageProvider(icon),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = GlanceModifier.fillMaxSize()
            )
            StatusShape(space.view, (sizeDp * 2 / 5).dp)
        }
    }
}
