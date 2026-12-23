package com.mks.hackerspaces

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mks.hackerspaces.SpaceWidgets.removeLegacy
import com.mks.hackerspaces.data.AppData
import com.mks.hackerspaces.data.local.statusDataStore
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

/**
 * The only background job: asks the spaces that matter right now for their status, stores it in
 * the repository (which the widgets read) and notifies about watched spaces that changed.
 *
 * - [KEY_APP_WIDGET_ID]: only that widget (user tap, configuration).
 * - [KEY_CHECK_WATCHED]: also the watched spaces (periodic notification job).
 * - [KEY_MAX_AGE]: spaces with data this recent are not asked again.
 */
class StatusRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val data = AppData.get(context)
        val onlyWidget = inputData.getInt(KEY_APP_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val maxAge = inputData.getLong(KEY_MAX_AGE, -1L).takeIf { it >= 0 }

        val widgets = SpaceWidgets.placed(context)
            .filter { onlyWidget == AppWidgetManager.INVALID_APPWIDGET_ID || it.appWidgetId == onlyWidget }
        val shown = SpaceWidgets.shownSpaces(context, widgets)
        val watched =
            if (data.settings.notificationsEnabled.first()) data.settings.notificationSpaces.first() else emptySet()
        val urls = if (inputData.getBoolean(KEY_CHECK_WATCHED, false)) shown + watched else shown

        try {
            SpaceWidgets.log("Refreshing ${urls.size} spaces for ${widgets.size} widgets")
            val spaces: Map<String, Space?> = coroutineScope {
                urls.map { url -> async { url to fetch(url, maxAge) } }.awaitAll().toMap()
            }
            downloadIcons(widgets.mapNotNull { widget -> widget.url?.let { spaces[it] } })

            val watchedResults = spaces.filterKeys { it in watched }
            if (watchedResults.isNotEmpty()) StatusNotifier.notifyChanges(context, watchedResults)

            if (widgets.isNotEmpty() && spaces.values.any { it == null } && !SpaceWidgets.isOnline(context)) {
                SpaceWidgets.retryWhenOnline(context)
            }
            SpaceWidgets.log("Refreshed: ${spaces.values.count { it != null }} ok, ${spaces.values.count { it == null }} failed")
        } finally {
            for (widget in widgets) {
                updateAppWidgetState(context, widget.glanceId) { prefs ->
                    prefs.remove(WidgetStateKeys.LOADING_SINCE)
                    prefs.removeLegacy()
                }
            }
        }
        SpaceWidgets.updateAll(context)
        // Starts the wait for the next refresh, whether this one worked or not
        SpaceWidgets.schedulePeriodic(context)
        return Result.success()
    }

    private suspend fun fetch(url: String, maxAgeMs: Long?): Space? =
        AppData.get(applicationContext).repository.refresh(url, maxAgeMs)
            .onFailure { SpaceWidgets.logError("Could not fetch $url", it) }
            .getOrNull()

    private suspend fun downloadIcons(spaces: List<Space>) {
        val unsafe = AppData.get(applicationContext).settings.unsafeSsl.first()
        coroutineScope {
            spaces.mapNotNull { it.iconUrl }.distinct().map { iconUrl ->
                async {
                    try {
                        WidgetIcons.download(applicationContext, iconUrl, unsafe)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        SpaceWidgets.logError("Could not store icon $iconUrl", e)
                    }
                }
            }.awaitAll()
        }
    }

    companion object {
        const val KEY_APP_WIDGET_ID = "app_widget_id"
        const val KEY_CHECK_WATCHED = "check_watched"
        const val KEY_MAX_AGE = "max_age"
    }
}

/** The image the space itself publishes for its current status. */
internal val Space.iconUrl: String?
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
                show(context, url, space.name, status)
            }
            context.statusDataStore.edit { it[key] = current }
        }
    }

    private fun show(context: Context, url: String, spaceName: String, status: SpaceStatus) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val openSpace = PendingIntent.getActivity(
            context,
            0,
            SpaceWidgets.openIntent(context, url),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = context.getString(
            if (status == SpaceStatus.OPEN) R.string.notification_open else R.string.notification_closed,
            spaceName
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(spaceName)
            .setContentText(text)
            .setContentIntent(openSpace)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(url.hashCode(), notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the call
        }
    }
}
