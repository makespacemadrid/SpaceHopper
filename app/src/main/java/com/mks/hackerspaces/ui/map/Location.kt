package com.mks.hackerspaces.ui.map

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.mks.hackerspaces.data.catalog.Coordinates
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** For each provider. */
private const val TIMEOUT_MS = 10_000L

/**
 * The first answer of [sources], asked one after another: one that stays silent or has nothing
 * (no Google location services, say) must not hide that the next one knows.
 */
internal suspend fun <S, T : Any> firstAnswer(sources: List<S>, timeoutMs: Long, ask: suspend (S) -> T?): T? {
    for (source in sources) withTimeoutOrNull(timeoutMs) { ask(source) }?.let { return it }
    return null
}

/**
 * One approximate position from the platform's own providers (no Play Services). Null if there is
 * none. The caller holds ACCESS_COARSE_LOCATION.
 */
@SuppressLint("MissingPermission")
suspend fun approximatePosition(context: Context): Coordinates? {
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    // Before Android 12 GPS needs the precise permission, which the app doesn't ask for
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.GPS_PROVIDER)
    }
    val enabled = candidates.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
    val current = firstAnswer<String, android.location.Location>(enabled, TIMEOUT_MS) { provider ->
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            LocationManagerCompat.getCurrentLocation(
                manager, provider, signal, ContextCompat.getMainExecutor(context),
            ) { continuation.resume(it) }
        }
    }
    val location = current ?: (enabled + LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
    return location?.let { Coordinates(it.latitude, it.longitude) }
}
