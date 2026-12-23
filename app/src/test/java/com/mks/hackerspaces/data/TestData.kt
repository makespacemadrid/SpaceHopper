package com.mks.hackerspaces.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mks.hackerspaces.data.remote.AggregateEntry
import com.mks.hackerspaces.data.remote.AggregateResponse

const val A = "https://a.example.org/api"
const val B = "https://b.example.org/api"

/** A realistic "now" in epoch millis. */
const val NOW = 1_798_000_000_000L
const val MINUTE = 60_000L

fun doc(name: String, open: Boolean): JsonObject = JsonParser.parseString(
    """{"space": "$name", "state": {"open": $open}, "location": {"lat": 1.0, "lon": 2.0}}"""
).asJsonObject

/** [seenAt] is in millis for readability; the aggregator publishes seconds. */
fun entry(url: String, data: JsonObject?, seenAt: Long) = AggregateEntry(url, data, seenAt / 1000)

fun response(vararg entries: AggregateEntry, serverTime: Long = NOW) =
    AggregateResponse(entries.toList(), serverTime)
