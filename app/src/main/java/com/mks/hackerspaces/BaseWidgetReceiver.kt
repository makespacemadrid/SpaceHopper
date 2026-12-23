package com.mks.hackerspaces

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * Tells [BackgroundReceiver] when widgets come and go. It is a separate broadcast because Glance
 * already holds this one open (`goAsync` can only be used once).
 */
abstract class BaseWidgetReceiver : GlanceAppWidgetReceiver() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        SpaceWidgets.log("onUpdate ${javaClass.simpleName} ${appWidgetIds.joinToString()}")
        BackgroundReceiver.send(context, BackgroundReceiver.ACTION_WIDGETS_UPDATED)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        BackgroundReceiver.send(context, BackgroundReceiver.ACTION_WIDGETS_REMOVED)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        BackgroundReceiver.send(context, BackgroundReceiver.ACTION_WIDGETS_REMOVED)
    }
}
