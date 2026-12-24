package com.mks.hackerspaces.ui.explore

import com.mks.hackerspaces.data.catalog.citySearchNames
import com.mks.hackerspaces.data.catalog.countryName
import com.mks.hackerspaces.data.catalog.countrySearchNames
import com.mks.hackerspaces.data.catalog.fold
import com.mks.hackerspaces.data.model.Space

/** A country or a city chosen as a filter. */
sealed interface PlaceFilter {
    fun includes(space: Space): Boolean

    data class Country(val code: String) : PlaceFilter {
        override fun includes(space: Space) = space.country == code
    }

    data class City(val country: String?, val key: String, val name: String) : PlaceFilter {
        override fun includes(space: Space) = space.cityKey == key && space.country == country
    }
}

private val WORD_BREAK = Regex("[\\s,;]+")

/** Every word must appear, each in any field: "fablab madrid", "berlin alemania". */
fun matcher(query: String): (Space) -> Boolean {
    val words = query.fold().split(WORD_BREAK).filter { it.isNotEmpty() }
    return { space -> words.all { it in space.searchText } }
}

data class Suggestion(val place: PlaceFilter, val count: Int)

/** The cities and countries there are, to suggest while typing. Build it once per list. */
class PlaceIndex(spaces: Iterable<Space>) {
    private class Entry(val suggestion: Suggestion, val names: List<String>)

    private val countries: List<Entry> = spaces.mapNotNull { it.country }.groupingBy { it }.eachCount()
        .map { (code, count) -> Entry(Suggestion(PlaceFilter.Country(code), count), countrySearchNames(code)) }
        .sortedByDescending { it.suggestion.count }

    private val cities: List<Entry> = spaces.filter { it.city != null }.groupBy { it.country to it.cityKey!! }
        .map { (id, inCity) ->
            // The most usual spelling
            val name = inCity.groupingBy { it.city!! }.eachCount().entries
                .sortedWith(compareBy({ -it.value }, { it.key })).first().key
            Entry(
                Suggestion(PlaceFilter.City(id.first, id.second, name), inCity.size),
                (citySearchNames(name) + name.fold()).distinct(),
            )
        }
        .sortedWith(compareBy({ -it.suggestion.count }, { it.names.first() }))

    val allCities: List<Suggestion> get() = cities.map { it.suggestion }

    /** Countries, then cities, with a name (or a word of it) starting like [query]. */
    fun suggest(query: String, limit: Int = 8): List<Suggestion> {
        val typed = query.fold().trim()
        if (typed.length < 2) return emptyList()
        fun Entry.matches() = names.any { it.startsWith(typed) || " $typed" in it || "-$typed" in it }
        val found = countries.filter { it.matches() }.take(3) + cities.filter { it.matches() }
        return found.take(limit).map { it.suggestion }
    }

    fun cities(query: String): List<Suggestion> {
        val typed = query.fold().trim()
        return cities.filter { city -> typed.isEmpty() || city.names.any { typed in it } }.map { it.suggestion }
    }
}

/** "Berlín, Alemania" or "Alemania", in the phone's language. */
fun PlaceFilter.label(): String = when (this) {
    is PlaceFilter.Country -> countryName(code)
    is PlaceFilter.City -> listOfNotNull(name, country?.let { countryName(it) }).joinToString(", ")
}
