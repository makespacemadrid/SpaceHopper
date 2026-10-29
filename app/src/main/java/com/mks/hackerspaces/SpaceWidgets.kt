package com.mks.hackerspaces

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.net.toUri
import android.util.Log
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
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
import kotlinx.coroutines.flow.first
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class SpaceStatus { OPEN, CLOSED, UNKNOWN }

val SpaceApi.status: SpaceStatus
    get() = when (state?.open) {
        true -> SpaceStatus.OPEN
        false -> SpaceStatus.CLOSED
        null -> SpaceStatus.UNKNOWN
    }

/**
 * Snapshot of what a widget displays. It lives in the widget's Glance state so it survives
 * process death and the widget can always render instantly, even offline.
 */
data class WidgetSpaceState(
    val url: String?,
    val name: String?,
    val status: SpaceStatus,
    /** Last open/close change reported by the space, epoch millis. */
    val lastChange: Long?,
    /** Last successful fetch, epoch millis. */
    val updatedAt: Long?,
    val iconPath: String?,
    val hasError: Boolean,
    val isLoading: Boolean,
) {
    val isConfigured: Boolean get() = url != null
    val hasData: Boolean get() = updatedAt != null

    companion object {
        fun from(prefs: Preferences): WidgetSpaceState {
            val loadingSince = prefs[WidgetStateKeys.LOADING_SINCE]
            return WidgetSpaceState(
                url = prefs[WidgetStateKeys.SPACE_URL],
                name = prefs[WidgetStateKeys.NAME],
                status = prefs[WidgetStateKeys.STATUS]
                    ?.let { runCatching { SpaceStatus.valueOf(it) }.getOrNull() }
                    ?: SpaceStatus.UNKNOWN,
                lastChange = prefs[WidgetStateKeys.LAST_CHANGE],
                updatedAt = prefs[WidgetStateKeys.UPDATED_AT],
                iconPath = prefs[WidgetStateKeys.ICON_PATH]?.takeIf { File(it).exists() },
                hasError = prefs[WidgetStateKeys.ERROR] ?: false,
                // Guard against a worker that got killed mid-flight leaving the spinner forever
                isLoading = loadingSince != null &&
                    System.currentTimeMillis() - loadingSince < LOADING_TIMEOUT_MS,
            )
        }

        private const val LOADING_TIMEOUT_MS = 60_000L
    }
}

object WidgetStateKeys {
    // Key name kept from earlier versions so already placed widgets keep their space
    val SPACE_URL = stringPreferencesKey("space_widget_url")
    val NAME = stringPreferencesKey("name")
    val STATUS = stringPreferencesKey("status")
    val LAST_CHANGE = longPreferencesKey("last_change")
    val UPDATED_AT = longPreferencesKey("updated_at")
    val ICON_PATH = stringPreferencesKey("icon_path")
    val ERROR = booleanPreferencesKey("error")
    val LOADING_SINCE = longPreferencesKey("loading_since")

    // Leftover from earlier versions, the global setting is used now
    val LEGACY_UNSAFE_SSL = booleanPreferencesKey("unsafe_ssl")
}

object SpaceWidgets {
    private const val TAG = "SpaceWidgets"
    private const val PERIODIC_WORK = "space_status_refresh"
    private const val ONE_TIME_WORK = "space_status_refresh_now"
    private const val RETRY_WORK = "space_status_refresh_retry"
    private const val LEGACY_NOTIFICATION_WORK = "NotificationWorker"

    /** Every widget instance currently placed, paired with the GlanceAppWidget that renders it. */
    suspend fun placed(context: Context): List<Pair<GlanceAppWidget, GlanceId>> {
        val manager = GlanceAppWidgetManager(context)
        return manager.getGlanceIds(SpaceWidget::class.java).map { SpaceWidget() to it } +
            manager.getGlanceIds(SpaceWidgetMinimal::class.java).map { SpaceWidgetMinimal() to it }
    }

    private suspend fun widgetFor(context: Context, glanceId: GlanceId): GlanceAppWidget? =
        placed(context).firstOrNull { it.second == glanceId }?.first

    suspend fun readState(context: Context, glanceId: GlanceId): WidgetSpaceState =
        WidgetSpaceState.from(getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId))

    /** Binds a widget to a space, renders it right away and kicks off a fetch. */
    suspend fun configure(context: Context, appWidgetId: Int, spaceUrl: String, spaceName: String?) {
        val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
        updateAppWidgetState(context, glanceId) { prefs ->
            if (prefs[WidgetStateKeys.SPACE_URL] != spaceUrl) prefs.clearSpaceData()
            prefs[WidgetStateKeys.SPACE_URL] = spaceUrl
            spaceName?.let { prefs[WidgetStateKeys.NAME] = it }
            prefs[WidgetStateKeys.LOADING_SINCE] = System.currentTimeMillis()
        }
        // During the initial configuration flow the widget may not be bound to its provider yet
        widgetFor(context, glanceId)?.update(context, glanceId)
        refreshNow(context, appWidgetId)
    }

    /** User tapped a widget: show the progress indicator immediately and refresh in background. */
    suspend fun requestRefresh(context: Context, glanceId: GlanceId) {
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[WidgetStateKeys.LOADING_SINCE] = System.currentTimeMillis()
        }
        widgetFor(context, glanceId)?.update(context, glanceId)
        refreshNow(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId))
    }

    /**
     * Fetches immediately. No network constraint on purpose: if we are offline the worker runs,
     * fails and the widget shows it is offline instead of waiting silently.
     */
    fun refreshNow(context: Context, appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID) {
        val request = OneTimeWorkRequestBuilder<StatusRefreshWorker>()
            .setInputData(workDataOf(StatusRefreshWorker.KEY_APP_WIDGET_ID to appWidgetId))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("$ONE_TIME_WORK-$appWidgetId", ExistingWorkPolicy.REPLACE, request)
    }

    /** Refresh everything as soon as connectivity is back, so widgets don't stay "offline" for long. */
    fun retryWhenOnline(context: Context) {
        val request = OneTimeWorkRequestBuilder<StatusRefreshWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(RETRY_WORK, ExistingWorkPolicy.KEEP, request)
    }

    /**
     * Periodic refresh for widgets and notifications. Use [ExistingPeriodicWorkPolicy.UPDATE]
     * when the interval setting changed, [ExistingPeriodicWorkPolicy.KEEP] otherwise.
     */
    suspend fun schedulePeriodic(
        context: Context,
        policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP
    ) {
        val minutes = SpaceRepository(context).refreshInterval.first()
            .coerceAtLeast(SpaceRepository.MIN_REFRESH_MINUTES)
        val request = PeriodicWorkRequestBuilder<StatusRefreshWorker>(minutes, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(LEGACY_NOTIFICATION_WORK)
        workManager.enqueueUniquePeriodicWork(PERIODIC_WORK, policy, request)
    }

    fun configureIntent(context: Context, appWidgetId: Int): Intent =
        Intent(context, SpaceWidgetConfigurationActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            // Unique data so PendingIntents of different widgets don't collapse into one
            .setData("spacehopper://widget/$appWidgetId".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    internal fun MutablePreferences.clearSpaceData() {
        remove(WidgetStateKeys.NAME)
        remove(WidgetStateKeys.STATUS)
        remove(WidgetStateKeys.LAST_CHANGE)
        remove(WidgetStateKeys.UPDATED_AT)
        remove(WidgetStateKeys.ICON_PATH)
        remove(WidgetStateKeys.ERROR)
        remove(WidgetStateKeys.LEGACY_UNSAFE_SSL)
    }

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

    suspend fun get(context: Context, iconUrl: String, unsafe: Boolean): String? {
        val file = fileFor(context, iconUrl)
        if (file.exists() && System.currentTimeMillis() - file.lastModified() < MAX_AGE_MS) {
            return file.absolutePath
        }

        val request = ImageRequest.Builder(context)
            .data(iconUrl)
            .size(SIZE_PX, SIZE_PX)
            .allowHardware(false)
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()

        return when (val result = RetrofitInstance.getImageLoader(context, unsafe).execute(request)) {
            is SuccessResult -> {
                // Keeps the aspect ratio Coil already scaled to
                val bitmap = result.image.toBitmap()
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                tmp.renameTo(file)
                file.absolutePath
            }
            is ErrorResult -> {
                SpaceWidgets.logError("Could not load icon $iconUrl", result.throwable)
                // A stale icon is better than none
                file.takeIf { it.exists() }?.absolutePath
            }
        }
    }

    private fun fileFor(context: Context, url: String): File {
        val dir = File(context.filesDir, "widget_icons").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-1").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.png")
    }
}
