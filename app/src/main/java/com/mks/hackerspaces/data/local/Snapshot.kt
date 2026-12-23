package com.mks.hackerspaces.data.local

import com.google.gson.JsonObject
import com.mks.hackerspaces.data.SpaceApiParser
import com.mks.hackerspaces.data.model.SpaceApi

/**
 * What is persisted for one space. The document is kept as received and parsed on read, so a
 * better parser also improves data stored by an older version of the app.
 */
data class StoredSpace(
    val url: String,
    /** Last known name, for spaces whose document we don't have. */
    val name: String? = null,
    val data: JsonObject? = null,
    /** When [data] was read from the space, epoch millis. */
    val dataAt: Long? = null,
    /** Last failed direct query not followed by newer data, epoch millis. */
    val failedAt: Long? = null,
    /** Whether the directory currently includes this URL. */
    val listed: Boolean = true,
) {
    val parsed: SpaceApi? by lazy { data?.let { runCatching { SpaceApiParser.parse(it, url) }.getOrNull() } }
}

data class Snapshot(
    val spaces: Map<String, StoredSpace> = emptyMap(),
    /** Last time the aggregator was successfully read, epoch millis. */
    val fetchedAt: Long? = null,
)
