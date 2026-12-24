package com.mks.hackerspaces.data.catalog

import com.mks.hackerspaces.data.model.Space

/**
 * Everything a place can be found by, folded: name, city (in its usual spellings), address and
 * country (in Spanish, English and the phone's language). One field per line.
 */
fun searchTextOf(space: Space): String {
    val lab = space.lab
    return buildList {
        add(space.name)
        lab?.let { listOf(it.name, it.address, it.city, it.county, it.postalCode).forEach { text -> text?.let(::add) } }
        space.data?.location?.address?.let(::add)
        space.city?.let { addAll(citySearchNames(it)); add(it) }
        space.country?.let { addAll(countrySearchNames(it)) }
    }.joinToString("\n") { it.fold() }
}
