package com.mks.hackerspaces

import androidx.glance.appwidget.GlanceAppWidget

class FavoritesWidgetReceiver : BaseWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FavoritesWidget()
}
