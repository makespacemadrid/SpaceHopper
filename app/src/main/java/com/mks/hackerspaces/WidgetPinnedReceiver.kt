package com.mks.hackerspaces

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.os.Build
import com.mks.hackerspaces.data.model.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Receives the launcher callback after a widget was pinned from the app and binds it to its space. */
class WidgetPinnedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val url = intent.getStringExtra(EXTRA_SPACE_URL)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || url == null) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                SpaceWidgets.configure(context.applicationContext, appWidgetId, url, intent.getStringExtra(EXTRA_SPACE_NAME))
            } catch (e: Exception) {
                SpaceWidgets.logError("Could not configure pinned widget $appWidgetId", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_SPACE_URL = "space_url"
        private const val EXTRA_SPACE_NAME = "space_name"

        fun isPinningSupported(context: Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

        /** Asks the launcher to place a widget already showing [space]. */
        fun requestPin(context: Context, space: Space, minimal: Boolean): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !isPinningSupported(context)) return false
            val provider = ComponentName(
                context,
                if (minimal) SpaceWidgetMinimalReceiver::class.java else SpaceWidgetReceiver::class.java
            )
            val callback = Intent(context, WidgetPinnedReceiver::class.java)
                .putExtra(EXTRA_SPACE_URL, space.url)
                .putExtra(EXTRA_SPACE_NAME, space.name)
            // Mutable: the launcher fills in EXTRA_APPWIDGET_ID
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pendingIntent = PendingIntent.getBroadcast(context, space.url.hashCode(), callback, flags)
            return AppWidgetManager.getInstance(context).requestPinAppWidget(provider, null, pendingIntent)
        }
    }
}
