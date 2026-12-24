package com.mks.hackerspaces.ui.map

import com.mks.hackerspaces.data.catalog.Coordinates

sealed interface Framing {
    data class Camera(val lat: Double, val lon: Double, val zoom: Double) : Framing
    data class Bounds(val south: Double, val west: Double, val north: Double, val east: Double) : Framing

    companion object {
        val EUROPE = Bounds(south = 36.0, west = -11.0, north = 66.0, east = 31.0)
        const val CITY_ZOOM = 10.0
    }
}

/** Where the map opens: where it was left; else around the favorites; else Europe. */
fun initialFraming(saved: Framing.Camera?, favorites: List<Coordinates>): Framing {
    if (saved != null) return saved
    if (favorites.isEmpty()) return Framing.EUROPE
    val south = favorites.minOf { it.lat }
    val north = favorites.maxOf { it.lat }
    val west = favorites.minOf { it.lon }
    val east = favorites.maxOf { it.lon }
    // Bounds need some extent
    return if (north - south < 0.01 && east - west < 0.01) Framing.Camera(south, west, Framing.CITY_ZOOM)
    else Framing.Bounds(south, west, north, east)
}
