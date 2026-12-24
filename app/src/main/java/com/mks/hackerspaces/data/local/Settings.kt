package com.mks.hackerspaces.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mks.hackerspaces.data.catalog.SourceChoice
import com.mks.hackerspaces.data.catalog.Sources
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** User settings. File and key names are shared with every earlier version: do not rename. */
class Settings internal constructor(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.settingsDataStore)

    private val gson = Gson()

    val refreshInterval: Flow<Long> = store.data.map { it[REFRESH_INTERVAL_KEY] ?: DEFAULT_REFRESH_MINUTES }
    val notificationsEnabled: Flow<Boolean> = store.data.map { it[NOTIFICATIONS_ENABLED_KEY] ?: false }
    val unsafeSsl: Flow<Boolean> = store.data.map { it[UNSAFE_SSL_KEY] ?: false }
    val favorites: Flow<Set<String>> = store.data.map { it.readSet(FAVORITES_KEY) }
    val notificationSpaces: Flow<Set<String>> = store.data.map { it.readSet(NOTIFICATION_SPACES_KEY) }

    /**
     * Both on unless the user turned one off, also after updating. Chosen once the user confirms
     * them on first run, or had already touched them in Settings before that screen existed.
     */
    val sourceChoice: Flow<SourceChoice> = store.data.map {
        SourceChoice(
            sources = Sources().with(spaceApi = it[SOURCE_SPACEAPI_KEY] ?: true, fablabs = it[SOURCE_FABLABS_KEY] ?: true),
            chosen = it[SOURCES_CHOSEN_KEY] == true || SOURCE_SPACEAPI_KEY in it || SOURCE_FABLABS_KEY in it,
        )
    }.distinctUntilChanged()

    val sources: Flow<Sources> = sourceChoice.map { it.sources }.distinctUntilChanged()

    suspend fun fetchesLabs(): Boolean = sourceChoice.first().fetchesLabs

    /** The user confirmed the first run selector. */
    suspend fun chooseSources(sources: Sources) {
        require(sources.spaceApi || sources.fablabs)
        store.edit {
            it[SOURCE_SPACEAPI_KEY] = sources.spaceApi
            it[SOURCE_FABLABS_KEY] = sources.fablabs
            it[SOURCES_CHOSEN_KEY] = true
        }
    }

    suspend fun updateSources(change: (Sources) -> Sources) {
        store.edit {
            val next = change(Sources(it[SOURCE_SPACEAPI_KEY] ?: true, it[SOURCE_FABLABS_KEY] ?: true))
            if (next.spaceApi || next.fablabs) {
                it[SOURCE_SPACEAPI_KEY] = next.spaceApi
                it[SOURCE_FABLABS_KEY] = next.fablabs
            }
        }
    }

    /** Favorites and watched spaces. */
    suspend fun followed(): Set<String> = favorites.first() + notificationSpaces.first()

    suspend fun updateRefreshInterval(minutes: Long) {
        store.edit { it[REFRESH_INTERVAL_KEY] = minutes.coerceAtLeast(MIN_REFRESH_MINUTES) }
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        store.edit { it[NOTIFICATIONS_ENABLED_KEY] = enabled }
    }

    suspend fun updateUnsafeSsl(enabled: Boolean) {
        store.edit { it[UNSAFE_SSL_KEY] = enabled }
    }

    suspend fun toggleFavorite(spaceUrl: String) {
        store.edit { it.writeSet(FAVORITES_KEY, it.readSet(FAVORITES_KEY).toggled(spaceUrl)) }
    }

    /** A favorite lab turned out to be a SpaceAPI space: that one is the favorite from now on. */
    suspend fun replaceFavorites(replacements: Map<String, String>) {
        store.edit {
            val current = it.readSet(FAVORITES_KEY)
            if (current.any(replacements::containsKey)) {
                it.writeSet(FAVORITES_KEY, current.mapTo(LinkedHashSet()) { id -> replacements[id] ?: id })
            }
        }
    }

    suspend fun setWatched(spaceUrl: String, watched: Boolean) {
        store.edit {
            val current = it.readSet(NOTIFICATION_SPACES_KEY)
            it.writeSet(NOTIFICATION_SPACES_KEY, if (watched) current + spaceUrl else current - spaceUrl)
        }
    }

    private fun Set<String>.toggled(value: String) = if (value in this) this - value else this + value

    private fun androidx.datastore.preferences.core.MutablePreferences.writeSet(
        key: Preferences.Key<String>,
        value: Set<String>,
    ) {
        this[key] = gson.toJson(value)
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

        private val FAVORITES_KEY = stringPreferencesKey("favorites")
        private val NOTIFICATION_SPACES_KEY = stringPreferencesKey("notification_spaces")
        private val REFRESH_INTERVAL_KEY = longPreferencesKey("refresh_interval")
        private val NOTIFICATIONS_ENABLED_KEY = booleanPreferencesKey("notifications_enabled")
        private val UNSAFE_SSL_KEY = booleanPreferencesKey("unsafe_ssl")
        private val SOURCE_SPACEAPI_KEY = booleanPreferencesKey("source_spaceapi")
        private val SOURCE_FABLABS_KEY = booleanPreferencesKey("source_fablabs")
        private val SOURCES_CHOSEN_KEY = booleanPreferencesKey("sources_chosen")
    }
}
