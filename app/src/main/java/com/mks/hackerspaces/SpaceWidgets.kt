package com.mks.hackerspaces

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.net.toUri
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.toBitmap
import com.mks.hackerspaces.data.AppData
import com.mks.hackerspaces.data.labs.isLabRef
import com.mks.hackerspaces.data.local.Settings
import com.mks.hackerspaces.data.remote.HttpClients
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * The only things a widget keeps of its own: which space it shows. What is known about that
 * space lives in the repository, shared with the app.
 */
object WidgetStateKeys {
    // Key name kept from earlier versions so already placed widgets keep their space
    val SPACE_URL = stringPreferencesKey("space_widget_url")
    /** Label for a space we have no data about yet. */
    val NAME = stringPreferencesKey("name")
    val LOADING_SINCE = longPreferencesKey("loading_since")

    // Copies of the space's data written by earlier versions, removed when found
    internal val LEGACY = listOf(
        stringPreferencesKey("status"),
        longPreferencesKey("last_change"),
        longPreferencesKey("updated_at"),
        stringPreferencesKey("icon_path"),
        booleanPreferencesKey("error"),
        booleanPreferencesKey("unsafe_ssl"),
    )
}

enum class WidgetKind(val receiver: Class<*>, val create: () -> GlanceAppWidget) {
    CARD(SpaceWidgetReceiver::class.java, ::SpaceWidget),
    ICON(SpaceWidgetMinimalReceiver::class.java, ::SpaceWidgetMinimal),
    FAVORITES(FavoritesWidgetReceiver::class.java, ::FavoritesWidget),
}

data class PlacedWidget(
    val kind: WidgetKind,
    val appWidgetId: Int,
    val glanceId: GlanceId,
    /** The space it shows; null for the favourites list and for unconfigured widgets. */
    val url: String?,
)

/** Widgets and everything that runs without the app on screen. */
object SpaceWidgets {
    private const val TAG = "SpaceWidgets"

    private const val NOTIFICATION_WORK = "space_status_notifications"
    private const val ONE_TIME_WORK = "space_status_refresh_now"
    private const val AUTO_WORK = "space_status_refresh_auto"
    private const val RETRY_WORK = "space_status_refresh_retry"
    /** Periodic jobs of earlier versions. */
    private val LEGACY_WORK = listOf("space_status_refresh", "NotificationWorker")

    const val ALARM_DELAY_MS = 15 * 60 * 1000L
    /** Android does not honour narrower windows. */
    const val ALARM_WINDOW_MS = 10 * 60 * 1000L
    /** Data this recent is not downloaded again just because the system redraws the widgets. */
    const val UPDATE_MAX_AGE_MS = 10 * 60 * 1000L

    const val ACTION_OPEN_SPACE = "com.mks.hackerspaces.OPEN_SPACE"
    const val EXTRA_SPACE_URL = "com.mks.hackerspaces.SPACE_URL"

    /** Every widget instance currently on a screen, straight from the system. */
    suspend fun placed(context: Context): List<PlacedWidget> {
        val system = AppWidgetManager.getInstance(context)
        val glance = GlanceAppWidgetManager(context)
        return WidgetKind.entries.flatMap { kind ->
            system.getAppWidgetIds(ComponentName(context, kind.receiver)).map { id ->
                val glanceId = glance.getGlanceIdBy(id)
                val url = if (kind == WidgetKind.FAVORITES) null else {
                    getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId)[WidgetStateKeys.SPACE_URL]
                }
                PlacedWidget(kind, id, glanceId, url)
            }
        }
    }

    fun hasWidgets(context: Context): Boolean {
        val system = AppWidgetManager.getInstance(context)
        return WidgetKind.entries.any { system.getAppWidgetIds(ComponentName(context, it.receiver)).isNotEmpty() }
    }

    /** Spaces that appear in any of [widgets]. */
    suspend fun shownSpaces(context: Context, widgets: List<PlacedWidget>): Set<String> {
        val urls = widgets.mapNotNull { it.url }.toSet()
        return if (widgets.none { it.kind == WidgetKind.FAVORITES }) urls
        // Favorite fablabs have no status to ask for
        else urls + AppData.get(context).settings.favorites.first().filterNot(::isLabRef)
    }

    /** Redraws every widget with what the repository holds now. */
    suspend fun updateAll(context: Context) {
        for (widget in placed(context)) {
            widget.kind.create().update(context, widget.glanceId)
        }
    }

    /**
     * Brings the alarm and the periodic job in line with what there is to do: see
     * [planBackground]. The alarm is (re)started from now. Use [ExistingPeriodicWorkPolicy.UPDATE]
     * when the interval setting changed, [ExistingPeriodicWorkPolicy.KEEP] otherwise.
     */
    suspend fun schedulePeriodic(
        context: Context,
        policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP
    ) {
        val settings = AppData.get(context).settings
        val plan = planBackground(
            hasWidgets = hasWidgets(context),
            notificationsEnabled = settings.notificationsEnabled.first(),
            watched = settings.notificationSpaces.first(),
        )
        val workManager = WorkManager.getInstance(context)
        LEGACY_WORK.forEach { workManager.cancelUniqueWork(it) }

        val alarms = context.getSystemService(AlarmManager::class.java)
        val alarm = BackgroundReceiver.alarmIntent(context)
        if (plan.widgetAlarm) {
            // Not a wakeup alarm: while the phone sleeps it waits, and fires once it is in use
            alarms.setWindow(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + ALARM_DELAY_MS,
                ALARM_WINDOW_MS,
                alarm
            )
        } else {
            alarms.cancel(alarm)
            workManager.cancelUniqueWork(AUTO_WORK)
            workManager.cancelUniqueWork(RETRY_WORK)
        }

        if (plan.notificationWork) {
            val minutes = settings.refreshInterval.first().coerceAtLeast(Settings.MIN_REFRESH_MINUTES)
            val request = PeriodicWorkRequestBuilder<StatusRefreshWorker>(minutes, TimeUnit.MINUTES)
                .setConstraints(connected())
                .setInputData(workDataOf(StatusRefreshWorker.KEY_CHECK_WATCHED to true))
                .build()
            workManager.enqueueUniquePeriodicWork(NOTIFICATION_WORK, policy, request)
        } else {
            workManager.cancelUniqueWork(NOTIFICATION_WORK)
        }
    }

    /**
     * Fetches immediately, on the user's request: one widget, or everything shown and watched.
     * No network constraint on purpose: if we are offline the worker runs, fails and the widget
     * says so instead of waiting silently.
     */
    fun refreshNow(context: Context, appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID) {
        val request = oneTimeRequest(
            StatusRefreshWorker.KEY_APP_WIDGET_ID to appWidgetId,
            StatusRefreshWorker.KEY_CHECK_WATCHED to (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID),
        )
        WorkManager.getInstance(context)
            .enqueueUniqueWork("$ONE_TIME_WORK-$appWidgetId", ExistingWorkPolicy.REPLACE, request)
    }

    /**
     * Refreshes the widgets on the system's initiative. It waits for the network instead of
     * failing: with the screen off, Doze may cut it off from the app even though the alarm was
     * delivered, and the job then runs as soon as the phone is used. A run already queued is enough.
     */
    fun refreshWidgets(context: Context, maxAgeMs: Long? = null) {
        val request = oneTimeRequest(
            StatusRefreshWorker.KEY_MAX_AGE to (maxAgeMs ?: -1L),
            constraints = connected(),
        )
        WorkManager.getInstance(context).enqueueUniqueWork(AUTO_WORK, ExistingWorkPolicy.KEEP, request)
    }

    /** [refreshWidgets], but only if some widget's data is old enough to be worth it. */
    suspend fun refreshWidgetsIfOld(context: Context) {
        val urls = shownSpaces(context, placed(context))
        val repository = AppData.get(context).repository
        if (needsRefresh(urls.map { repository.lastAttempt(it) }, System.currentTimeMillis(), UPDATE_MAX_AGE_MS)) {
            refreshWidgets(context, UPDATE_MAX_AGE_MS)
        }
    }

    private fun oneTimeRequest(
        vararg input: Pair<String, Any>,
        constraints: Constraints = Constraints.NONE,
    ) = OneTimeWorkRequestBuilder<StatusRefreshWorker>()
        .setInputData(workDataOf(*input))
        .setConstraints(constraints)
        .apply {
            // Before Android 12 expedited work needs a foreground notification
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
        }
        .build()

    private fun connected() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Refresh the widgets as soon as connectivity is back, so they don't stay "offline" for long. */
    fun retryWhenOnline(context: Context) {
        val request = OneTimeWorkRequestBuilder<StatusRefreshWorker>().setConstraints(connected()).build()
        WorkManager.getInstance(context).enqueueUniqueWork(RETRY_WORK, ExistingWorkPolicy.KEEP, request)
    }

    /**
     * While the app is alive, keeps the widgets showing what the app shows and the background
     * schedule matching the settings. Never returns.
     */
    @OptIn(FlowPreview::class)
    suspend fun followApp(context: Context): Unit = coroutineScope {
        val data = AppData.get(context)
        launch {
            combine(
                data.settings.notificationsEnabled,
                data.settings.notificationSpaces,
                data.settings.refreshInterval,
            ) { enabled, watched, interval -> Triple(enabled, watched, interval) }
                .distinctUntilChanged()
                .collect { schedulePeriodic(context, ExistingPeriodicWorkPolicy.UPDATE) }
        }
        launch {
            combine(data.repository.spaces, data.settings.favorites, ::Pair)
                .distinctUntilChanged()
                .debounce(500)
                .collect { updateAll(context) }
        }
    }

    /** Binds a widget to a space, renders it right away and kicks off a fetch. */
    suspend fun configure(context: Context, appWidgetId: Int, spaceUrl: String, spaceName: String?) {
        val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
        updateAppWidgetState(context, glanceId) { prefs ->
            if (prefs[WidgetStateKeys.SPACE_URL] != spaceUrl) prefs.remove(WidgetStateKeys.NAME)
            prefs.removeLegacy()
            prefs[WidgetStateKeys.SPACE_URL] = spaceUrl
            spaceName?.let { prefs[WidgetStateKeys.NAME] = it }
            prefs[WidgetStateKeys.LOADING_SINCE] = System.currentTimeMillis()
        }
        kindOf(context, appWidgetId)?.create?.invoke()?.update(context, glanceId)
        schedulePeriodic(context)
        refreshNow(context, appWidgetId)
    }

    /** The user asked a widget to refresh: show it immediately and fetch in background. */
    suspend fun requestRefresh(context: Context, glanceId: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[WidgetStateKeys.LOADING_SINCE] = System.currentTimeMillis()
        }
        kindOf(context, appWidgetId)?.create?.invoke()?.update(context, glanceId)
        refreshNow(context, appWidgetId)
    }

    private fun kindOf(context: Context, appWidgetId: Int): WidgetKind? {
        val provider = AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider
        return WidgetKind.entries.firstOrNull { it.receiver.name == provider?.className }
    }

    internal fun MutablePreferences.removeLegacy() {
        WidgetStateKeys.LEGACY.forEach { remove(it) }
    }

    fun configureIntent(context: Context, appWidgetId: Int): Intent =
        Intent(context, SpaceWidgetConfigurationActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            // Unique data so PendingIntents of different widgets don't collapse into one
            .setData("spacehopper://widget/$appWidgetId".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Opens the app on a space's detail; without [url], just the app. */
    fun openIntent(context: Context, url: String? = null): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply {
                if (url == null) return@apply
                action = ACTION_OPEN_SPACE
                data = "spacehopper://space/${Uri.encode(url)}".toUri()
                putExtra(EXTRA_SPACE_URL, url)
            }

    fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    internal fun log(message: String) = Log.i(TAG, message)

    internal fun logError(message: String, e: Throwable) = Log.w(TAG, message, e)
}

class RefreshSpaceWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        SpaceWidgets.requestRefresh(context, glanceId)
    }
}

/**
 * Status icons are downloaded once and kept as small PNG files, so widgets can render them
 * from disk without touching the network during composition.
 */
object WidgetIcons {
    private const val MAX_AGE_MS = 24 * 60 * 60 * 1000L
    private const val SIZE_PX = 144

    /** The stored copy, if there is one. */
    fun cached(context: Context, iconUrl: String): File? = fileFor(context, iconUrl).takeIf { it.exists() }

    suspend fun download(context: Context, iconUrl: String, unsafe: Boolean) {
        val file = fileFor(context, iconUrl)
        if (file.exists() && System.currentTimeMillis() - file.lastModified() < MAX_AGE_MS) return

        val request = ImageRequest.Builder(context)
            .data(iconUrl)
            .size(SIZE_PX, SIZE_PX)
            .allowHardware(false)
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()

        when (val result = HttpClients.imageLoader(context, unsafe).execute(request)) {
            is SuccessResult -> {
                // Keeps the aspect ratio Coil already scaled to
                val bitmap = result.image.toBitmap()
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                tmp.renameTo(file)
            }
            // A stale icon is better than none, so the old file stays
            is ErrorResult -> SpaceWidgets.logError("Could not load icon $iconUrl", result.throwable)
        }
    }

    private fun fileFor(context: Context, url: String): File {
        val dir = File(context.filesDir, "widget_icons").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-1").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.png")
    }
}
