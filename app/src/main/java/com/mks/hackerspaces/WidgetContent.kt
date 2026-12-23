package com.mks.hackerspaces

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.datastore.preferences.core.Preferences
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import com.mks.hackerspaces.data.AppData
import com.mks.hackerspaces.data.model.Space
import kotlinx.coroutines.flow.first

/** What a single-space widget has to draw: nothing until it is configured. */
internal data class SingleSpace(val view: SpaceView, val icon: Bitmap?)

/**
 * Composes a widget from the repository's data, the same the app shows. It keeps following it
 * while Glance keeps the widget's session alive; `update()` wakes a finished one.
 */
internal suspend fun GlanceAppWidget.provideSpaces(
    context: Context,
    content: @Composable (spaces: Map<String, Space>) -> Unit,
) {
    val repository = AppData.get(context).repository
    val initial = repository.spaces.first()
    provideContent {
        val spaces by repository.spaces.collectAsState(initial)
        content(spaces)
    }
}

@Composable
internal fun singleSpace(context: Context, spaces: Map<String, Space>): SingleSpace? {
    val prefs = currentState<Preferences>()
    val url = prefs[WidgetStateKeys.SPACE_URL] ?: return null
    val space = spaces[url]
    val view = spaceView(
        url = url,
        space = space,
        fallbackName = prefs[WidgetStateKeys.NAME],
        loadingSince = prefs[WidgetStateKeys.LOADING_SINCE],
        online = SpaceWidgets.isOnline(context),
        now = System.currentTimeMillis(),
    )
    val file = space?.iconUrl?.let { WidgetIcons.cached(context, it) }
    val icon = remember(file?.path, file?.lastModified()) {
        file?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }
    }
    return SingleSpace(view, icon)
}
