package com.mks.hackerspaces.ui.near

import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.data.catalog.coordinates
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.explore.PlaceFilter

/** A city chosen by hand, and the point distances are measured from. */
data class NearCity(val place: PlaceFilter.City, val center: Coordinates) {
    companion object {
        /** The middle of the places known there; null if none of them says where it is. */
        fun of(place: PlaceFilter.City, spaces: List<Space>): NearCity? {
            val points = spaces.filter(place::includes).mapNotNull { it.coordinates }
            if (points.isEmpty()) return null
            fun median(values: List<Double>) = values.sorted()[values.size / 2]
            return NearCity(place, Coordinates(median(points.map { it.lat }), median(points.map { it.lon })))
        }
    }
}
