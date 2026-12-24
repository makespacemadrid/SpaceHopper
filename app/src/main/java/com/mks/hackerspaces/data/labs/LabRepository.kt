package com.mks.hackerspaces.data.labs

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The fablabs.io list: a slow-moving directory without opening status, apart from the SpaceAPI
 * data. It is only downloaded while the app is on screen, at most once a week; widgets, alarms and
 * the notification job never come here.
 *
 * @param followed identities the user keeps: their labs stay even if fablabs.io drops them.
 */
class LabRepository(
    private val store: LabStore,
    private val remote: LabRemote,
    private val followed: suspend () -> Set<String>,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
    /** False while the user has fablabs.io turned off. */
    private val enabled: suspend () -> Boolean = { true },
) {
    private val mutex = Mutex()

    val labs: Flow<List<Lab>> = store.snapshot.map { it.labs }

    /** Never throws: with no network the app goes on with what it has. */
    suspend fun refreshIfDue() = mutex.withLock {
        if (!enabled()) return@withLock
        val current = store.read()
        val now = clock()
        val checked = current.checkedAt
        val failed = current.failedAt
        if (checked != null && now - checked in 0 until REFRESH_AFTER_MS) return@withLock
        // With nothing to show yet there is more hurry: the app may just have started without network
        val wait = if (current.labs.isEmpty()) FIRST_RETRY_AFTER_MS else RETRY_AFTER_MS
        if (failed != null && now - failed in 0 until wait) return@withLock
        try {
            val start = clock()
            // Without stored labs an ETag would be answered with "nothing new"
            when (val response = remote.labs(current.etag.takeIf { current.labs.isNotEmpty() })) {
                LabResponse.NotModified -> {
                    store.write(current.copy(checkedAt = now, failedAt = null))
                    log("Labs unchanged (${clock() - start} ms)")
                }
                is LabResponse.Labs -> {
                    // A truncated or broken list must not wipe a good one
                    require(response.labs.isNotEmpty() && response.labs.size >= current.labs.size / 2) {
                        "fablabs.io returned ${response.labs.size} labs, ${current.labs.size} were stored"
                    }
                    val fetched = response.labs.mapTo(HashSet()) { it.id }
                    val keep = followed()
                    val dropped = current.labs.filter { it.id !in fetched && it.ref in keep }
                    store.write(LabSnapshot(response.labs + dropped, response.etag, checkedAt = now))
                    log("Downloaded ${response.labs.size} labs in ${clock() - start} ms")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Could not update the labs: $e")
            store.write(current.copy(failedAt = now))
        }
    }

    companion object {
        const val REFRESH_AFTER_MS = 7 * 24 * 60 * 60 * 1000L
        const val RETRY_AFTER_MS = 60 * 60 * 1000L
        const val FIRST_RETRY_AFTER_MS = 60 * 1000L
    }
}
