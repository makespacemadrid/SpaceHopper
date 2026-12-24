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
import com.mks.hackerspaces.data.catalog.Catalog
import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.ui.map.approximatePosition
import com.mks.hackerspaces.ui.map.framingOf
import com.mks.hackerspaces.ui.near.NearCity
import com.mks.hackerspaces.ui.near.nearList
import com.mks.hackerspaces.data.catalog.CatalogBuilder
import com.mks.hackerspaces.data.catalog.SourceChoice
import com.mks.hackerspaces.data.catalog.Sources
import com.mks.hackerspaces.data.catalog.coordinates
import com.mks.hackerspaces.ui.map.Framing
import com.mks.hackerspaces.ui.map.placeFraming
import com.mks.hackerspaces.data.labs.Lab
import com.mks.hackerspaces.data.labs.isLabRef
import com.mks.hackerspaces.data.local.statusDataStore
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.unknownSpace
import com.mks.hackerspaces.ui.explore.ExploreFilter
import com.mks.hackerspaces.ui.explore.filtered
import com.mks.hackerspaces.ui.explore.forSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

    private val catalogBuilder = CatalogBuilder()

    /** The SpaceAPI side: the directory plus any favorite no longer listed in it. */
    private val apiSpaces = combine(repository.directory, favorites, repository.spaces) { listed, favorites, spaces ->
        val urls = listed.mapTo(HashSet()) { it.url }
        listed + favorites.filter { it !in urls && !isLabRef(it) }.map { spaces[it] ?: unknownSpace(it) }
    }.distinctUntilChanged()

    /** Both sources joined. Null while loading; SpaceAPI never waits for the labs. */
    private val catalog: StateFlow<Catalog?> = combine(
        apiSpaces,
        data.labs.labs.map<List<Lab>, List<Lab>?> { it }.onStart { emit(null) },
        catalogBuilder::build,
    ).onEach(::followMergedFavorites).flowOn(Dispatchers.Default).share(null)

    val sources: StateFlow<Sources> = settings.sources.share(Sources())

    /** Null until the settings are read; read at once, the first frame depends on it. */
    val sourceChoice: StateFlow<SourceChoice?> =
        settings.sourceChoice.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Every place the chosen sources have, to browse and search. Null while loading. */
    val allSpaces: StateFlow<List<Space>?> = combine(catalog, settings.sources) { catalog, sources ->
        catalog?.visible(sources)
    }.flowOn(Dispatchers.Default).share(null)

    /** Favorites, including those we know nothing about so they can still be managed. Null while loading. */
    val mySpaces: StateFlow<List<Space>?> = combine(favorites, catalog) { favorites, catalog ->
        if (catalog == null) return@combine null
        favorites.mapNotNull { id ->
            catalog[id] ?: if (!isLabRef(id)) unknownSpace(id) else null
        }.distinctBy { it.url }
    }.share(null)

    private val _exploreFilter = MutableStateFlow(ExploreFilter())
    val exploreFilter: StateFlow<ExploreFilter> = _exploreFilter.asStateFlow()

    private val _showMap = MutableStateFlow(false)
    val showMap: StateFlow<Boolean> = _showMap.asStateFlow()

    /** What Explore shows, in the list and on the map alike. Null until computed. */
    val exploreSpaces: StateFlow<List<Space>?> = combine(allSpaces, _exploreFilter, favorites, sources) { all, filter, favorites, sources ->
        all?.filtered(filter.forSources(sources), favorites)
    }.flowOn(Dispatchers.Default).share(null)

    private val selectedUrl = MutableStateFlow<String?>(null)
    /** A space was asked for, even if [selectedSpace] has nothing to show about it yet. */
    val hasSelection: StateFlow<Boolean> = selectedUrl.map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _isOpening = MutableStateFlow(false)
    /** True while looking up the space a widget or notification asked for. */
    val isOpening: StateFlow<Boolean> = _isOpening.asStateFlow()

    /**
     * The space in the detail screen, following its data as it changes. What the user follows is
     * shown in full whatever the sources; the rest, as they are browsed.
     */
    val selectedSpace: StateFlow<Space?> = combine(
        selectedUrl, catalog, repository.spaces, allSpaces, combine(favorites, notificationSpaces, ::Pair),
    ) { url, catalog, spaces, visible, (favorites, watched) ->
        if (url == null) return@combine null
        val full = catalog?.get(url)
        val followed = url in favorites || url in watched || full?.url in favorites || full?.url in watched
        val browsed = if (followed) null else visible?.firstOrNull { it.url == (full?.url ?: url) }
        browsed ?: full ?: spaces[url] ?: unknownSpace(url)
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
        // Only here: never from a widget or in the background. Does nothing for a week
        viewModelScope.launch { data.labs.refreshIfDue() }
    }

    /** A favorite fablab that is now known to be a SpaceAPI space follows it. */
    private suspend fun followMergedFavorites(catalog: Catalog) {
        val saved = favorites.first()
        val replaced = saved.mapNotNull { id -> catalog.merged[id]?.let { id to it } }.toMap()
        if (replaced.isNotEmpty()) settings.replaceFavorites(replaced)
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

    /** Where the map has to go next, until it has been there. */
    private val _mapTarget = MutableStateFlow<Framing?>(null)
    val mapTarget: StateFlow<Framing?> = _mapTarget.asStateFlow()

    fun setFilter(filter: ExploreFilter) {
        val place = filter.place
        if (place != null && place != _exploreFilter.value.place) {
            _mapTarget.value = placeFraming(allSpaces.value.orEmpty().filter(place::includes).mapNotNull { it.coordinates })
        }
        _exploreFilter.value = filter
    }

    fun mapTargetShown() {
        _mapTarget.value = null
    }

    fun setShowMap(show: Boolean) {
        _showMap.value = show
    }

    // The position lives only here, in memory: never written anywhere nor sent
    private val _myPosition = MutableStateFlow<Coordinates?>(null)
    val myPosition: StateFlow<Coordinates?> = _myPosition.asStateFlow()

    private val _isLocating = MutableStateFlow(false)
    val isLocating: StateFlow<Boolean> = _isLocating.asStateFlow()

    private val _nearCity = MutableStateFlow<NearCity?>(null)
    val nearCity: StateFlow<NearCity?> = _nearCity.asStateFlow()

    private val _nearFilter = MutableStateFlow(ExploreFilter())
    val nearFilter: StateFlow<ExploreFilter> = _nearFilter.asStateFlow()

    /** Looks for an approximate position. The caller holds the permission. */
    fun locate(onDone: (Coordinates?) -> Unit = {}) {
        if (_isLocating.value) return
        _isLocating.value = true
        viewModelScope.launch {
            val position = try {
                approximatePosition(getApplication())
            } finally {
                _isLocating.value = false
            }
            // A failed attempt doesn't throw away what is already known
            if (position != null) _myPosition.value = position
            onDone(position)
        }
    }

    fun chooseNearCity(city: NearCity?) {
        _nearCity.value = city
    }

    fun setNearFilter(filter: ExploreFilter) {
        _nearFilter.value = filter
    }

    /** Explore's map with the filters of "near me", framing the closest places around [from]. */
    fun showNearOnMap(from: Coordinates) {
        val filter = _nearFilter.value.forSources(sources.value)
        val closest = nearList(allSpaces.value.orEmpty(), from, filter).take(10).mapNotNull { it.first.coordinates }
        _exploreFilter.value = filter
        _showMap.value = true
        _mapTarget.value = framingOf(closest + from)
    }

    fun toggleFavorite(spaceUrl: String) {
        viewModelScope.launch { settings.toggleFavorite(spaceUrl) }
    }

    fun selectSpace(url: String) {
        selectedUrl.value = url
        viewModelScope.launch {
            // A source that is off is not asked, except about what the user follows
            if (settings.sources.first().spaceApi || url in settings.followed()) {
                repository.refresh(url, SpaceRepository.DETAIL_MAX_AGE_MS)
            }
        }
    }

    /** A widget or notification was tapped. */
    fun openRequestedSpace(url: String) {
        _isOpening.value = true
        viewModelScope.launch {
            try {
                // The activity is exported: only spaces the app already knows are queried
                if (url in repository.spaces.first() || url in settings.followed()) selectSpace(url)
            } finally {
                _isOpening.value = false
            }
        }
    }

    /** The first run selector was confirmed. */
    fun chooseSources(sources: Sources) {
        viewModelScope.launch {
            settings.chooseSources(sources)
            // Now the fablabs.io list may be downloaded
            onForeground()
        }
    }

    fun updateSources(change: (Sources) -> Sources) {
        viewModelScope.launch {
            settings.updateSources(change)
            // Turning one on brings it up to date; a turned off one is not asked
            onForeground()
        }
    }

    private val refreshingDetail = MutableStateFlow(false)
    val isRefreshingDetail: StateFlow<Boolean> = refreshingDetail.asStateFlow()

    /** Asked by the user: queries the space however recent its data is. */
    fun refreshDetail(url: String) {
        viewModelScope.launch {
            refreshingDetail.value = true
            try {
                repository.refresh(url)
            } finally {
                refreshingDetail.value = false
            }
        }
    }

    fun clearSelectedSpace() {
        selectedUrl.value = null
    }

    /** Turns a space's bell on. The caller has already made sure notifications are allowed. */
    fun watch(spaceUrl: String) {
        if (isLabRef(spaceUrl)) return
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
