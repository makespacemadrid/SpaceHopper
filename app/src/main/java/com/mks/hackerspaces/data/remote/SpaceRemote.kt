package com.mks.hackerspaces.data.remote

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The aggregator response together with the server clock, to age `lastSeen` without trusting ours. */
data class AggregateResponse(val entries: List<AggregateEntry>, val serverTime: Long?)

interface SpaceRemote {
    suspend fun aggregate(): AggregateResponse

    /** Name to endpoint URL, from the official directory. */
    suspend fun directory(): Map<String, String>

    /** The document served by a space itself. */
    suspend fun space(url: String, unsafeSsl: Boolean): JsonElement
}

class HttpSpaceRemote : SpaceRemote {

    // The SpaceAPI servers are always verified: "unsafe SSL" is only meant for the spaces' own
    override suspend fun aggregate(): AggregateResponse {
        val (json, serverTime) = get(AGGREGATE_URL, unsafeSsl = false)
        return AggregateResponse(AggregateParser.parse(json), serverTime)
    }

    override suspend fun directory(): Map<String, String> {
        val json = get(DIRECTORY_URL, unsafeSsl = false).first.asJsonObject
        return json.entrySet()
            .filter { it.value.isJsonPrimitive }
            .associate { it.key to it.value.asString }
    }

    override suspend fun space(url: String, unsafeSsl: Boolean): JsonElement = get(url, unsafeSsl).first

    private suspend fun get(url: String, unsafeSsl: Boolean): Pair<JsonElement, Long?> =
        suspendCancellableCoroutine { continuation ->
            val call = try {
                HttpClients.get(unsafeSsl).newCall(Request.Builder().url(url).build())
            } catch (e: IllegalArgumentException) {
                continuation.resumeWithException(IOException("Invalid URL: $url", e))
                return@suspendCancellableCoroutine
            }
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            if (!it.isSuccessful) throw IOException("HTTP ${it.code} from $url")
                            JsonParser.parseReader(it.body.charStream()) to it.headers.getDate("Date")?.time
                        }
                    }
                    result.fold(continuation::resume, continuation::resumeWithException)
                }
            })
        }

    private companion object {
        const val AGGREGATE_URL = "https://api.spaceapi.io/"
        const val DIRECTORY_URL = "https://directory.spaceapi.io/"
    }
}
