package com.mks.hackerspaces

import androidx.glance.appwidget.GlanceAppWidget

class SpaceWidgetReceiver : BaseWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpaceWidget()
}
