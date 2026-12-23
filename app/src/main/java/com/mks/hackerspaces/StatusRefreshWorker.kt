package com.mks.hackerspaces

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mks.hackerspaces.data.AppData
import com.mks.hackerspaces.data.SpaceRepository
import com.mks.hackerspaces.data.local.statusDataStore
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import com.mks.hackerspaces.SpaceWidgets.clearSpaceData

/**
 * Single background job that fetches the status of every space shown in a widget or watched
 * for notifications, then pushes the results into the widgets' Glance state.
 *
 * With [KEY_APP_WIDGET_ID] set only that widget is refreshed (user tap / configuration).
 */
class StatusRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val data = AppData.get(context)
        val repo = data.repository
        val glanceManager = GlanceAppWidgetManager(context)
        val onlyWidget = inputData.getInt(KEY_APP_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val fullRun = onlyWidget == AppWidgetManager.INVALID_APPWIDGET_ID

        val widgets = SpaceWidgets.placed(context)
            .filter { (_, id) -> fullRun || glanceManager.getAppWidgetId(id) == onlyWidget }
            .map { (widget, id) -> Triple(widget, id, SpaceWidgets.readState(context, id).url) }

        val watched = if (fullRun && data.settings.notificationsEnabled.first()) data.settings.notificationSpaces.first() else emptySet()
        val urls = widgets.mapNotNull { it.third }.toSet() + watched
        if (urls.isEmpty() && widgets.isEmpty()) return Result.success()

        val unsafe = data.settings.unsafeSsl.first()
        val spaces: Map<String, Space?> = coroutineScope {
            urls.map { url -> async { url to fetch(repo, url) } }.awaitAll().toMap()
        }
        val icons: Map<String, String?> = coroutineScope {
            widgets.mapNotNull { (_, _, url) -> spaces[url]?.currentIconUrl }
                .distinct()
                .map { iconUrl -> async { iconUrl to fetchIcon(iconUrl, unsafe) } }
                .awaitAll()
                .toMap()
        }

        val now = System.currentTimeMillis()
        for ((widget, glanceId, url) in widgets) {
            updateAppWidgetState(context, glanceId) { prefs ->
                prefs.remove(WidgetStateKeys.LOADING_SINCE)
                // Skip if the widget was reconfigured while we were fetching
                if (url == null || prefs[WidgetStateKeys.SPACE_URL] != url) return@updateAppWidgetState
                val space = spaces[url]
                if (space == null) {
                    // Keep the last known status, just flag it as stale
                    prefs[WidgetStateKeys.ERROR] = true
                    return@updateAppWidgetState
                }
                prefs.clearSpaceData()
                prefs[WidgetStateKeys.NAME] = space.name
                prefs[WidgetStateKeys.STATUS] = space.status.name
                space.data?.state?.lastChange?.let { prefs[WidgetStateKeys.LAST_CHANGE] = it * 1000 }
                prefs[WidgetStateKeys.UPDATED_AT] = now
                space.currentIconUrl?.let { icons[it] }?.let { prefs[WidgetStateKeys.ICON_PATH] = it }
            }
            widget.update(context, glanceId)
        }

        if (spaces.values.any { it == null } && !isOnline(context)) SpaceWidgets.retryWhenOnline(context)

        if (watched.isNotEmpty()) StatusNotifier.notifyChanges(context, watched.associateWith { spaces[it] })

        // Make sure periodic refreshes keep happening once a widget exists (e.g. after a restore)
        SpaceWidgets.schedulePeriodic(context)
        return Result.success()
    }

    private fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private suspend fun fetch(repo: SpaceRepository, url: String): Space? = repo.refresh(url)
        .onFailure { SpaceWidgets.logError("Could not fetch $url", it) }
        .getOrNull()

    private suspend fun fetchIcon(iconUrl: String, unsafe: Boolean): String? = try {
        WidgetIcons.get(applicationContext, iconUrl, unsafe)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SpaceWidgets.logError("Could not store icon $iconUrl", e)
        null
    }

    companion object {
        const val KEY_APP_WIDGET_ID = "app_widget_id"
    }
}

private val Space.currentIconUrl: String?
    get() = when (status) {
        SpaceStatus.OPEN -> data?.state?.icon?.open
        SpaceStatus.CLOSED -> data?.state?.icon?.closed
        SpaceStatus.UNKNOWN -> null
    }

object StatusNotifier {
    private const val CHANNEL_ID = "space_status_channel"

    suspend fun notifyChanges(context: Context, spaces: Map<String, Space?>) {
        for ((url, space) in spaces) {
            val status = space?.status?.takeIf { it != SpaceStatus.UNKNOWN } ?: continue
            val key = stringPreferencesKey("last_status_$url")
            val previous = context.statusDataStore.data.first()[key]
            val current = if (status == SpaceStatus.OPEN) "open" else "closed"
            if (previous != null && previous != current) {
                show(context, space.name, status, url.hashCode())
            }
            context.statusDataStore.edit { it[key] = current }
        }
    }

    private fun show(context: Context, spaceName: String, status: SpaceStatus, notificationId: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Space status updates", NotificationManager.IMPORTANCE_DEFAULT)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (status == SpaceStatus.OPEN) "$spaceName is now open" else "$spaceName is now closed"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(spaceName)
            .setContentText(text)
            .setContentIntent(openApp)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the call
        }
    }
}
