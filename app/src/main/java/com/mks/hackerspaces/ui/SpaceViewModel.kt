package com.mks.hackerspaces.ui

import android.app.Application
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingPeriodicWorkPolicy
import com.mks.hackerspaces.SpaceWidgets
import com.mks.hackerspaces.data.AppData
import com.mks.hackerspaces.data.SpaceRepository
import com.mks.hackerspaces.data.local.statusDataStore
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.unknownSpace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MapFilter {
    MY_SPACES,
    ALL_SPACES
}

class SpaceViewModel(application: Application) : AndroidViewModel(application) {
    private val data = AppData.get(application)
    private val repository = data.repository
    private val settings = data.settings

    val refreshInterval = settings.refreshInterval
    val notificationsEnabled = settings.notificationsEnabled
    val unsafeSsl = settings.unsafeSsl
    val favorites = settings.favorites
    val notificationSpaces = settings.notificationSpaces

    val sync = repository.sync

    /** Null until the stored data has been read. */
    val directory: StateFlow<List<Space>?> = repository.directory.share(null)

    /** Favorites, including those we know nothing about so they can still be managed. Null while loading. */
    val mySpaces: StateFlow<List<Space>?> = combine(favorites, repository.spaces) { favorites, spaces ->
        favorites.map { spaces[it] ?: unknownSpace(it) }
    }.share(null)

    private val _mapFilter = MutableStateFlow(MapFilter.MY_SPACES)
    val mapFilter: StateFlow<MapFilter> = _mapFilter.asStateFlow()

    val spacesWithLocation: StateFlow<List<Space>> = combine(_mapFilter, mySpaces, directory) { filter, mine, all ->
        val spaces = if (filter == MapFilter.MY_SPACES) mine else all
        spaces.orEmpty().filter { it.data?.location?.lat != null && it.data.location.lon != null }
    }.share(emptyList())

    private val selectedUrl = MutableStateFlow<String?>(null)

    /** The space in the detail screen, following its data as it changes. */
    val selectedSpace: StateFlow<Space?> = combine(selectedUrl, repository.spaces) { url, spaces ->
        url?.let { spaces[it] ?: unknownSpace(it) }
    }.share(null)

    private val refreshing = MutableStateFlow(0)
    val isRefreshing: StateFlow<Boolean> = refreshing.map { it > 0 }.share(false)

    init {
        viewModelScope.launch {
            // The initial value is handled by onForeground()
            favorites.distinctUntilChanged().drop(1).collect { refreshFavorites(SpaceRepository.FOLLOWED_MAX_AGE_MS) }
        }
    }

    private fun <T> kotlinx.coroutines.flow.Flow<T>.share(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initial)

    /** The app became visible: bring up to date whatever is old. */
    fun onForeground() {
        viewModelScope.launch { repository.sync() }
        viewModelScope.launch { refreshFavorites(SpaceRepository.FOLLOWED_MAX_AGE_MS) }
    }

    fun refreshMySpaces() {
        viewModelScope.launch { repository.sync(force = true) }
        viewModelScope.launch { refreshFavorites(maxAgeMs = null) }
    }

    fun refreshDirectory() {
        viewModelScope.launch { repository.sync(force = true) }
    }

    private suspend fun refreshFavorites(maxAgeMs: Long?) {
        refreshing.update { it + 1 }
        try {
            repository.refreshAll(favorites.first(), maxAgeMs)
        } finally {
            refreshing.update { it - 1 }
        }
    }

    fun updateRefreshInterval(minutes: Long) {
        viewModelScope.launch {
            settings.updateRefreshInterval(minutes)
            SpaceWidgets.schedulePeriodic(getApplication(), ExistingPeriodicWorkPolicy.UPDATE)
        }
    }

    fun updateNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settings.updateNotificationsEnabled(enabled)
            SpaceWidgets.schedulePeriodic(getApplication())
        }
    }

    fun updateUnsafeSsl(enabled: Boolean) {
        viewModelScope.launch {
            settings.updateUnsafeSsl(enabled)
            refreshFavorites(maxAgeMs = null)
            SpaceWidgets.refreshNow(getApplication())
        }
    }

    fun setMapFilter(filter: MapFilter) {
        _mapFilter.value = filter
    }

    fun toggleFavorite(spaceUrl: String) {
        viewModelScope.launch { settings.toggleFavorite(spaceUrl) }
    }

    fun selectSpace(url: String) {
        selectedUrl.value = url
        viewModelScope.launch { repository.refresh(url, SpaceRepository.DETAIL_MAX_AGE_MS) }
    }

    fun clearSelectedSpace() {
        selectedUrl.value = null
    }

    /** Turns a space's bell on. The caller has already made sure notifications are allowed. */
    fun watch(spaceUrl: String) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            // Forget what was seen long ago, or it would be reported as a change right away
            context.statusDataStore.edit { it.remove(stringPreferencesKey("last_status_$spaceUrl")) }
            settings.setWatched(spaceUrl, true)
            settings.updateNotificationsEnabled(true)
            SpaceWidgets.schedulePeriodic(context)
            SpaceWidgets.refreshNow(context) // Records the current status as the baseline
        }
    }

    fun unwatch(spaceUrl: String) {
        viewModelScope.launch { settings.setWatched(spaceUrl, false) }
    }
}
