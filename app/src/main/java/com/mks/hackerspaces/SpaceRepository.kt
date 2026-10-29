package com.mks.hackerspaces

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap

private val Context.dataStore by preferencesDataStore(name = "settings")

class SpaceRepository(context: Context) {
    private val context = context.applicationContext

    private val gson = Gson()

    val refreshInterval: Flow<Long> = context.dataStore.data.map { it[REFRESH_INTERVAL_KEY] ?: DEFAULT_REFRESH_MINUTES }
    val notificationsEnabled: Flow<Boolean> = context.dataStore.data.map { it[NOTIFICATIONS_ENABLED_KEY] ?: false }
    val unsafeSsl: Flow<Boolean> = context.dataStore.data.map { it[UNSAFE_SSL_KEY] ?: false }
    val maxSpaces: Flow<Int> = context.dataStore.data.map { it[MAX_SPACES_KEY] ?: 200 }

    val favorites: Flow<Set<String>> = context.dataStore.data.map { it.readSet(FAVORITES_KEY) }
    val notificationSpaces: Flow<Set<String>> = context.dataStore.data.map { it.readSet(NOTIFICATION_SPACES_KEY) }

    suspend fun updateRefreshInterval(minutes: Long) {
        context.dataStore.edit { it[REFRESH_INTERVAL_KEY] = minutes.coerceAtLeast(MIN_REFRESH_MINUTES) }
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[NOTIFICATIONS_ENABLED_KEY] = enabled }
    }

    suspend fun updateUnsafeSsl(enabled: Boolean) {
        context.dataStore.edit { it[UNSAFE_SSL_KEY] = enabled }
        // Responses fetched with the previous trust policy shouldn't be served anymore
        spacesCache.clear()
    }

    suspend fun updateMaxSpaces(max: Int) {
        context.dataStore.edit { it[MAX_SPACES_KEY] = max.coerceAtLeast(1) }
    }

    suspend fun isUnsafeSslEnabled(): Boolean = unsafeSsl.first()

    suspend fun getDirectory(): Map<String, String> =
        RetrofitInstance.getApi(isUnsafeSslEnabled()).getDirectory()

    suspend fun getSpace(url: String, forceRefresh: Boolean = false): SpaceApi {
        if (!forceRefresh) {
            spacesCache[url]?.let { (space, timestamp) ->
                if (System.currentTimeMillis() - timestamp < CACHE_TTL_MS) return space
            }
        }

        val json = RetrofitInstance.getApi(isUnsafeSslEnabled()).getSpace(url)
        val space = SpaceApiParser.parse(json, url)
        spacesCache[url] = space to System.currentTimeMillis()
        return space
    }

    suspend fun toggleFavorite(spaceUrl: String) = toggleInSet(FAVORITES_KEY, spaceUrl)

    suspend fun toggleNotification(spaceUrl: String) = toggleInSet(NOTIFICATION_SPACES_KEY, spaceUrl)

    private suspend fun toggleInSet(key: Preferences.Key<String>, value: String) {
        context.dataStore.edit { preferences ->
            val current = preferences.readSet(key).toMutableSet()
            if (!current.remove(value)) current.add(value)
            preferences[key] = gson.toJson(current)
        }
    }

    private fun Preferences.readSet(key: Preferences.Key<String>): Set<String> {
        val json = this[key] ?: return emptySet()
        return try {
            gson.fromJson<Set<String>>(json, object : TypeToken<LinkedHashSet<String>>() {}.type) ?: emptySet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    companion object {
        const val DEFAULT_REFRESH_MINUTES = 15L
        // WorkManager does not allow periodic work more often than every 15 minutes
        const val MIN_REFRESH_MINUTES = 15L
        private const val CACHE_TTL_MS = 5 * 60 * 1000L

        private val FAVORITES_KEY = stringPreferencesKey("favorites")
        private val NOTIFICATION_SPACES_KEY = stringPreferencesKey("notification_spaces")
        private val REFRESH_INTERVAL_KEY = longPreferencesKey("refresh_interval")
        private val NOTIFICATIONS_ENABLED_KEY = booleanPreferencesKey("notifications_enabled")
        private val UNSAFE_SSL_KEY = booleanPreferencesKey("unsafe_ssl")
        private val MAX_SPACES_KEY = intPreferencesKey("max_spaces")

        // Shared by every repository instance (activity, widgets, workers) in the process
        private val spacesCache = ConcurrentHashMap<String, Pair<SpaceApi, Long>>()
    }
}
