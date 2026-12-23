package com.mks.hackerspaces

import androidx.glance.appwidget.GlanceAppWidget

class SpaceWidgetMinimalReceiver : BaseWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpaceWidgetMinimal()
}
