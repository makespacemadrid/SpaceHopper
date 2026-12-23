package com.mks.hackerspaces.data.remote

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.mks.hackerspaces.data.asObjectOrNull
import com.mks.hackerspaces.data.long
import com.mks.hackerspaces.data.obj
import com.mks.hackerspaces.data.string

/** One space in the https://api.spaceapi.io/ response. */
data class AggregateEntry(
    val url: String,
    /** The space's SpaceAPI document; absent when the aggregator could not read it. */
    val data: JsonObject?,
    /**
     * Epoch seconds of the last time the aggregator got a validation result for this URL.
     * It is NOT the last time the space answered: unreachable spaces also carry a recent one.
     */
    val lastSeen: Long?,
)

object AggregateParser {
    /** Skips unusable entries; only a response that is not a list at all is an error. */
    fun parse(json: JsonElement): List<AggregateEntry> {
        require(json.isJsonArray) { "Aggregator response is not a list" }
        return json.asJsonArray.mapNotNull { element ->
            val entry = element.asObjectOrNull() ?: return@mapNotNull null
            val url = entry.string("url") ?: return@mapNotNull null
            AggregateEntry(url, entry.obj("data"), entry.long("lastSeen"))
        }.distinctBy { it.url }
    }
}
