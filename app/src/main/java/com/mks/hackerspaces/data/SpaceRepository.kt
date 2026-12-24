package com.mks.hackerspaces.data

import com.mks.hackerspaces.data.labs.isLabRef
import com.mks.hackerspaces.data.local.SnapshotStore
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.remote.SpaceRemote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** State of the last synchronisation with the aggregator. The data itself is in [SpaceRepository.spaces]. */
data class SyncState(
    val isLoading: Boolean = false,
    /** Why the last attempt failed; null if it worked. Stored data remains available. */
    val error: String? = null,
    /** Last successful synchronisation, epoch millis. */
    val syncedAt: Long? = null,
)

/**
 * Single entry point to space data. Reads always come from [store]; the network only updates it.
 *
 * - The aggregator (one request for every space) feeds the list, directory and map.
 * - A space's own endpoint is queried for the spaces the user cares about right now.
 *
 * Use one instance per process (see `AppData`).
 */
class SpaceRepository(
    private val store: SnapshotStore,
    private val remote: SpaceRemote,
    private val unsafeSsl: suspend () -> Boolean,
    private val followed: suspend () -> Set<String>,
    private val clock: () -> Long = System::currentTimeMillis,
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    /** False while the user has SpaceAPI turned off: the aggregate and directory are not asked. */
    private val enabled: suspend () -> Boolean = { true },
) {
    private val _sync = MutableStateFlow(SyncState())
    val sync: StateFlow<SyncState> = _sync.asStateFlow()
    private val syncMutex = Mutex()

    /** Every known space by URL. Re-emits periodically so that data ages on screen. */
    val spaces: Flow<Map<String, Space>> = combine(store.snapshot, ticker()) { snapshot, _ ->
        val now = clock()
        snapshot.spaces.mapValues { it.value.toSpace(now) }
    }.flowOn(compute)

    /** Spaces currently in the directory, sorted by name. */
    val directory: Flow<List<Space>> = combine(store.snapshot, spaces) { snapshot, spaces ->
        spaces.values.filter { snapshot.spaces[it.url]?.listed != false }.sortedBy { it.name.lowercase() }
    }.flowOn(compute)

    /**
     * Downloads the aggregate. Unless [force]d it does nothing if the stored one is recent.
     * Never throws: failures are reported in [sync] and the stored data stays.
     */
    suspend fun sync(force: Boolean = false) = syncMutex.withLock {
        if (!enabled()) {
            _sync.value = SyncState()
            return@withLock
        }
        val syncedAt = store.read().fetchedAt
        if (!force && syncedAt != null && clock() - syncedAt in 0 until SYNC_MIN_INTERVAL_MS) {
            _sync.value = SyncState(syncedAt = syncedAt)
            return@withLock
        }
        _sync.value = SyncState(isLoading = true, syncedAt = syncedAt)
        try {
            val response = remote.aggregate()
            // An empty list is a broken aggregator, not the end of every hackerspace
            require(response.entries.isNotEmpty()) { "The aggregator returned no spaces" }
            val keep = followed()
            val merged = store.update { mergeAggregate(it, response, keep, clock()) }
            // Spaces the aggregator never managed to read have no name there
            if (merged.spaces.values.any { it.name == null }) addDirectory()
            _sync.value = SyncState(syncedAt = merged.fetchedAt)
        } catch (e: CancellationException) {
            _sync.value = SyncState(syncedAt = syncedAt)
            throw e
        } catch (e: Exception) {
            // With nothing stored, the plain directory at least lets the user pick spaces
            if (store.read().spaces.values.none { it.listed }) addDirectory()
            _sync.value = SyncState(error = e.message ?: e.javaClass.simpleName, syncedAt = syncedAt)
        }
    }

    private suspend fun addDirectory() {
        try {
            val directory = remote.directory()
            store.update { mergeDirectory(it, directory) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only a complement: without it those spaces show their host name
        }
    }

    /**
     * Queries the space itself and stores the result. With [maxAgeMs], data that recent is
     * considered good enough and nothing is requested.
     */
    suspend fun refresh(url: String, maxAgeMs: Long? = null): Result<Space> {
        // A favorite fablab is not an endpoint: never requested, never stored as failed
        if (isLabRef(url)) return Result.failure(IllegalArgumentException("$url publishes no status"))
        if (maxAgeMs != null) {
            val stored = store.read().spaces[url]
            val age = stored?.dataAt?.let { clock() - it }
            if (stored?.parsed != null && age != null && age in 0..maxAgeMs) {
                return Result.success(stored.toSpace(clock()))
            }
        }
        val readAt = clock()
        return try {
            val json = remote.space(url, unsafeSsl())
            SpaceApiParser.parse(json, url) // Rejects what is not a SpaceAPI document
            val snapshot = store.update { mergeDirect(it, url, json.asJsonObject, readAt) }
            Result.success(snapshot.spaces.getValue(url).toSpace(clock()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            store.update { mergeDirectFailure(it, url, clock()) }
            Result.failure(e)
        }
    }

    /** When the space was last heard from or tried, successfully or not. */
    suspend fun lastAttempt(url: String): Long? = store.read().spaces[url]?.let { stored ->
        listOfNotNull(stored.dataAt, stored.failedAt).maxOrNull()
    }

    suspend fun refreshAll(urls: Collection<String>, maxAgeMs: Long? = null) {
        coroutineScope {
            urls.map { async { refresh(it, maxAgeMs) } }.awaitAll()
        }
    }

    private fun ticker() = flow {
        while (true) {
            emit(Unit)
            delay(TICK_MS)
        }
    }

    companion object {
        /** The aggregator itself refreshes every minute; no point in asking much more often. */
        const val SYNC_MIN_INTERVAL_MS = 5 * 60 * 1000L
        /** Followed spaces fresher than this are not queried again on their own. */
        const val FOLLOWED_MAX_AGE_MS = 3 * 60 * 1000L
        const val DETAIL_MAX_AGE_MS = 60 * 1000L
        private const val TICK_MS = 60 * 1000L
    }
}
