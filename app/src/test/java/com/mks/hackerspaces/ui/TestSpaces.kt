package com.mks.hackerspaces.ui

import com.mks.hackerspaces.data.model.Freshness
import com.mks.hackerspaces.data.model.Location
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceApi
import com.mks.hackerspaces.data.model.State

fun space(
    name: String = "Space",
    url: String = "https://example.org/status.json",
    open: Boolean? = null,
    freshness: Freshness = Freshness.FRESH,
    lat: Double? = null,
    lon: Double? = null,
    address: String? = null,
    countryCode: String? = null,
    website: String? = null,
) = Space(
    url = url,
    name = name,
    data = SpaceApi(
        space = name,
        website = website,
        location = Location(address = address, lat = lat, lon = lon, countryCode = countryCode),
        state = State(open = open),
    ),
    dataAt = 0,
    freshness = freshness,
)
