package com.mks.hackerspaces

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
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
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle

/** Icon-only widget: just the space's open/closed icon (or a coloured dot). */
class SpaceWidgetMinimal : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            GlanceTheme {
                MinimalContent(
                    state = WidgetSpaceState.from(currentState<Preferences>()),
                    configureAction = actionStartActivity(SpaceWidgets.configureIntent(context, appWidgetId))
                )
            }
        }
    }
}

@Composable
private fun MinimalContent(state: WidgetSpaceState, configureAction: Action) {
    val textStyle = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 11.sp, textAlign = TextAlign.Center)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .clickable(if (state.isConfigured) actionRunCallback<RefreshSpaceWidgetAction>() else configureAction)
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            !state.isConfigured -> Text("Tap to set up", style = textStyle)
            !state.hasData -> Text(
                text = when {
                    state.isLoading -> "…"
                    state.hasError -> "Offline"
                    else -> "Tap"
                },
                style = textStyle
            )
            else -> StatusIcon(state, GlanceModifier.fillMaxSize())
        }
    }
}
