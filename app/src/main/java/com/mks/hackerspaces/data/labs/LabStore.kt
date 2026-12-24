package com.mks.hackerspaces.data.labs

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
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

data class LabSnapshot(
    val labs: List<Lab> = emptyList(),
    val etag: String? = null,
    /** Last time the list was downloaded or confirmed unchanged, epoch millis. */
    val checkedAt: Long? = null,
    /** Last failed attempt after [checkedAt], epoch millis. */
    val failedAt: Long? = null,
)

/**
 * The stored fablabs.io list: its own file, so that the thousands of labs are not rewritten every
 * time a SpaceAPI space changes state. Use one instance per file.
 */
class LabStore(
    private val file: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val log: (String) -> Unit = {},
) {
    private val state = MutableStateFlow<LabSnapshot?>(null)
    private val mutex = Mutex()

    val snapshot: Flow<LabSnapshot> = state.onStart { read() }.filterNotNull()

    suspend fun read(): LabSnapshot = state.value ?: mutex.withLock {
        state.value ?: withContext(io) {
            val start = System.nanoTime()
            // A damaged file is the same as none: it will be downloaded again
            val loaded = runCatching { decode() }.getOrDefault(LabSnapshot())
            if (loaded.labs.isNotEmpty()) {
                log("Loaded ${loaded.labs.size} labs (${file.length() / 1024} KiB) in ${(System.nanoTime() - start) / 1_000_000} ms")
            }
            loaded
        }.also { state.value = it }
    }

    suspend fun write(snapshot: LabSnapshot) {
        read()
        mutex.withLock {
            state.value = snapshot
            withContext(io) {
                try {
                    encode(snapshot)
                } catch (e: IOException) {
                    // Kept in memory; the next start downloads it again
                    log("Could not store the labs: $e")
                }
            }
        }
    }

    private fun encode(snapshot: LabSnapshot) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        JsonWriter(tmp.bufferedWriter()).use { out ->
            out.beginObject()
            out.name("version").value(VERSION)
            out.name("etag").value(snapshot.etag)
            out.name("checkedAt").value(snapshot.checkedAt)
            out.name("failedAt").value(snapshot.failedAt)
            out.name("labs").beginArray()
            snapshot.labs.forEach { lab ->
                out.beginObject()
                out.name("id").value(lab.id)
                out.name("slug").value(lab.slug)
                out.name("name").value(lab.name)
                out.name("kind").value(lab.kind)
                out.name("blurb").value(lab.blurb)
                out.name("description").value(lab.description)
                out.name("avatar").value(lab.avatar)
                out.name("address").value(lab.address)
                out.name("city").value(lab.city)
                out.name("county").value(lab.county)
                out.name("postalCode").value(lab.postalCode)
                out.name("country").value(lab.countryCode)
                out.name("lat").value(lab.lat)
                out.name("lon").value(lab.lon)
                out.name("notes").value(lab.addressNotes)
                out.name("phone").value(lab.phone)
                out.name("email").value(lab.email)
                if (lab.links.isNotEmpty()) {
                    out.name("links").beginArray()
                    lab.links.forEach { out.value(it) }
                    out.endArray()
                }
                out.endObject()
            }
            out.endArray()
            out.endObject()
        }
        if (!tmp.renameTo(file)) throw IOException("Could not replace $file")
    }

    private fun decode(): LabSnapshot = JsonReader(file.bufferedReader()).use { reader ->
        var version = 0L
        var etag: String? = null
        var checkedAt: Long? = null
        var failedAt: Long? = null
        val labs = ArrayList<Lab>()
        reader.beginObject()
        while (reader.hasNext()) {
            val name = reader.nextName()
            if (reader.peek() == JsonToken.NULL) {
                reader.nextNull()
                continue
            }
            when (name) {
                "version" -> version = reader.nextLong()
                "etag" -> etag = reader.nextString()
                "checkedAt" -> checkedAt = reader.nextLong()
                "failedAt" -> failedAt = reader.nextLong()
                "labs" -> {
                    reader.beginArray()
                    while (reader.hasNext()) labs.add(decodeLab(reader))
                    reader.endArray()
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        require(version == VERSION)
        LabSnapshot(labs, etag, checkedAt, failedAt)
    }

    private fun decodeLab(reader: JsonReader): Lab {
        val text = HashMap<String, String>()
        var links = emptyList<String>()
        reader.beginObject()
        while (reader.hasNext()) {
            val name = reader.nextName()
            when (reader.peek()) {
                JsonToken.STRING, JsonToken.NUMBER -> text[name] = reader.nextString()
                JsonToken.BEGIN_ARRAY -> {
                    val list = ArrayList<String>()
                    reader.beginArray()
                    while (reader.hasNext()) list.add(reader.nextString())
                    reader.endArray()
                    links = list
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return Lab(
            id = text.getValue("id").toLong(),
            slug = text.getValue("slug"),
            name = text.getValue("name"),
            kind = text["kind"],
            blurb = text["blurb"],
            description = text["description"],
            avatar = text["avatar"],
            address = text["address"],
            city = text["city"],
            county = text["county"],
            postalCode = text["postalCode"],
            countryCode = text["country"],
            lat = text["lat"]?.toDouble(),
            lon = text["lon"]?.toDouble(),
            addressNotes = text["notes"],
            phone = text["phone"],
            email = text["email"],
            links = links,
        )
    }

    private companion object {
        const val VERSION = 1L
    }
}
