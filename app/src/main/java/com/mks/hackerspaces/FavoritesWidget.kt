package com.mks.hackerspaces

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.mks.hackerspaces.data.AppData
import com.mks.hackerspaces.data.labs.isLabRef
import kotlinx.coroutines.flow.first

/** The favourite spaces, open ones first. A row opens that space; the button refreshes them all. */
class FavoritesWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(NARROW, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = AppData.get(context).settings
        val initial = settings.favorites.first()
        provideSpaces(context) { spaces ->
            val favorites by settings.favorites.collectAsState(initial)
            val loadingSince = currentState<Preferences>()[WidgetStateKeys.LOADING_SINCE]
            val online = SpaceWidgets.isOnline(context)
            val now = System.currentTimeMillis()
            GlanceTheme {
                // A status board: fablabs that publish none are only counted
                val (unlisted, followed) = favorites.partition(::isLabRef)
                FavoritesList(
                    favoritesOrder(followed.map { spaceView(it, spaces[it], null, loadingSince, online, now) }),
                    withoutStatus = unlisted.size,
                )
            }
        }
    }

    private companion object {
        val NARROW = DpSize(180.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
    }
}

@Composable
private fun FavoritesList(views: List<SpaceView>, withoutStatus: Int) {
    val context = LocalContext.current
    Column(modifier = widgetSurface(actionStartActivity(SpaceWidgets.openIntent(context))).padding(horizontal = 8.dp)) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(GlanceModifier.width(4.dp))
            Text(
                context.getString(R.string.widget_favorites_name),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )
            if (views.isNotEmpty()) RefreshButton(40.dp) else Spacer(GlanceModifier.height(40.dp))
        }
        if (views.isEmpty()) {
            Box(modifier = GlanceModifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (withoutStatus == 0) context.getString(R.string.widget_favorites_empty)
                    else context.resources.getQuantityString(R.plurals.widget_without_status, withoutStatus, withoutStatus),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 4
                )
            }
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(views, itemId = { it.url.hashCode().toLong() }) { SpaceRow(it) }
                if (withoutStatus > 0) item {
                    Text(
                        context.resources.getQuantityString(R.plurals.widget_without_status, withoutStatus, withoutStatus),
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                        modifier = GlanceModifier.padding(horizontal = 4.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpaceRow(view: SpaceView) {
    val context = LocalContext.current
    val wide = LocalSize.current.width >= 250.dp
    val detail = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp)
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 5.dp)
            .clickable(actionStartActivity(SpaceWidgets.openIntent(context, view.url))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusShape(view, 20.dp)
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(view.name, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp), maxLines = 1)
            if (!wide) Text(shortLine(context, view), style = detail, maxLines = 1)
        }
        if (wide) {
            Spacer(GlanceModifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    statusText(context, view),
                    style = TextStyle(color = statusColor(view.status), fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(timeText(context, view), style = detail, maxLines = 1)
            }
        }
    }
}
