package com.mks.hackerspaces.data.local

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mks.hackerspaces.data.asObjectOrNull
import com.mks.hackerspaces.data.bool
import com.mks.hackerspaces.data.long
import com.mks.hackerspaces.data.obj
import com.mks.hackerspaces.data.string
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * The single source of truth for space data: one JSON file, loaded once, kept in memory and
 * rewritten atomically on every change. Use one instance per file.
 */
class SnapshotStore(
    private val file: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val state = MutableStateFlow<Snapshot?>(null)
    private val mutex = Mutex()

    val snapshot: Flow<Snapshot> = state.onStart { read() }.filterNotNull()

    suspend fun read(): Snapshot = state.value ?: mutex.withLock { load() }

    suspend fun update(transform: (Snapshot) -> Snapshot): Snapshot = mutex.withLock {
        val current = load()
        val next = transform(current)
        if (next != current) {
            state.value = next
            withContext(io) { write(next) }
        }
        next
    }

    private suspend fun load(): Snapshot = state.value ?: withContext(io) {
        // A damaged or unreadable file is the same as no cache: it will be downloaded again
        runCatching { decode(file.readText()) }.getOrDefault(Snapshot())
    }.also { state.value = it }

    private fun write(snapshot: Snapshot) {
        // Losing the cache write (e.g. disk full) must not break a refresh that already succeeded
        try {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.bufferedWriter().use { Gson().toJson(encode(snapshot), it) }
            // rename(2) replaces the old file atomically
            if (!tmp.renameTo(file)) throw IOException("Could not replace $file")
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }
}

private const val VERSION = 1

private fun encode(snapshot: Snapshot) = JsonObject().apply {
    addProperty("version", VERSION)
    addProperty("fetchedAt", snapshot.fetchedAt)
    add("spaces", JsonArray().also { array ->
        snapshot.spaces.values.forEach { space ->
            array.add(JsonObject().apply {
                addProperty("url", space.url)
                addProperty("name", space.name)
                add("data", space.data)
                addProperty("dataAt", space.dataAt)
                addProperty("failedAt", space.failedAt)
                addProperty("listed", space.listed)
            })
        }
    })
}

private fun decode(text: String): Snapshot {
    val root = JsonParser.parseString(text).asJsonObject
    require(root.long("version") == VERSION.toLong())
    val spaces = root.getAsJsonArray("spaces").mapNotNull { element ->
        val json = element.asObjectOrNull() ?: return@mapNotNull null
        val url = json.string("url") ?: return@mapNotNull null
        url to StoredSpace(
            url = url,
            name = json.string("name"),
            data = json.obj("data"),
            dataAt = json.long("dataAt"),
            failedAt = json.long("failedAt"),
            listed = json.bool("listed") ?: true,
        )
    }.toMap()
    return Snapshot(spaces, root.long("fetchedAt"))
}
