package com.mks.hackerspaces

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Everything the system (or our own widget receivers) has to tell the app about the background:
 * the refresh alarm, a reboot, an update of the app, widgets added or removed.
 */
class BackgroundReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext
        SpaceWidgets.log("Background event: ${action.substringAfterLast('.')}")

        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // Alarms don't survive a reboot; this also arms the next one after each firing
                SpaceWidgets.schedulePeriodic(app)
                when (action) {
                    ACTION_ALARM -> if (SpaceWidgets.hasWidgets(app)) {
                        // So that data which has grown old says so even if the refresh has to wait
                        SpaceWidgets.updateAll(app)
                        SpaceWidgets.refreshWidgets(app)
                    }
                    ACTION_WIDGETS_UPDATED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                        SpaceWidgets.updateAll(app)
                        SpaceWidgets.refreshWidgetsIfOld(app)
                    }
                    Intent.ACTION_LOCALE_CHANGED -> SpaceWidgets.updateAll(app)
                }
            } catch (e: Exception) {
                SpaceWidgets.logError("Could not handle $action", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_ALARM = "com.mks.hackerspaces.REFRESH_ALARM"
        const val ACTION_WIDGETS_UPDATED = "com.mks.hackerspaces.WIDGETS_UPDATED"
        const val ACTION_WIDGETS_REMOVED = "com.mks.hackerspaces.WIDGETS_REMOVED"

        fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, BackgroundReceiver::class.java).setAction(ACTION_ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun send(context: Context, action: String) {
            context.sendBroadcast(Intent(context, BackgroundReceiver::class.java).setAction(action))
        }
    }
}
