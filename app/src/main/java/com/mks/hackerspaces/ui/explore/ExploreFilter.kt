package com.mks.hackerspaces.ui.explore

import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.markerState
import java.net.URI
import java.text.Normalizer
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Search and filters shared by the list and the map: two views of the same selection. */
data class ExploreFilter(
    val query: String = "",
    val openNow: Boolean = false,
    val favoritesOnly: Boolean = false,
    /** ISO 3166 alpha-2. */
    val country: String? = null,
) {
    val isActive get() = query.isNotBlank() || openNow || favoritesOnly || country != null
}

fun Iterable<Space>.filtered(filter: ExploreFilter, favorites: Set<String>): List<Space> {
    val query = filter.query.trim().fold()
    return filter { space ->
        (!filter.openNow || space.markerState.isOpenNow) &&
            (!filter.favoritesOnly || space.url in favorites) &&
            (filter.country == null || countryOf(space) == filter.country) &&
            (query.isEmpty() || space.name.fold().contains(query) ||
                space.data?.location?.address?.fold()?.contains(query) == true)
    }
}

/** Lower case without accents, so that "lubeck" finds "Lübeck". */
private fun String.fold(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

private val ISO_COUNTRIES: Set<String> = Locale.getISOCountries().toSet()

/** Country names in English and in the languages most used by the addresses published. */
private val COUNTRY_NAMES: Map<String, String> by lazy {
    val languages = listOf("en", "de", "fr", "nl", "es", "it", "pt", "pl", "sv", "da")
    buildMap {
        ISO_COUNTRIES.forEach { code ->
            val country = Locale.Builder().setRegion(code).build()
            languages.forEach { put(country.getDisplayCountry(Locale.forLanguageTag(it)).fold(), code) }
        }
        put("usa", "US"); put("uk", "GB"); put("deutschland", "DE"); put("the netherlands", "NL")
        put("czech republic", "CZ"); put("england", "GB"); put("scotland", "GB")
    }
}

/** Domain endings that are sold as generic ones and say nothing about where a space is. */
private val GENERIC_TLDS = setOf("AI", "CC", "CO", "FM", "GG", "IO", "LA", "ME", "SH", "TO", "TV", "WS")

/**
 * Few spaces publish `country_code`, so it is completed from the end of the address and then from
 * the country domain of the website or endpoint. Null when none of them says.
 */
fun countryOf(space: Space): String? {
    val location = space.data?.location
    location?.countryCode?.trim()?.uppercase(Locale.ROOT)?.takeIf { it in ISO_COUNTRIES }?.let { return it }
    location?.address?.split(',')?.lastOrNull()?.trim()?.trimEnd('.')?.fold()?.let { COUNTRY_NAMES[it] }?.let { return it }
    return listOfNotNull(space.data?.website, space.url).firstNotNullOfOrNull(::countryOfDomain)
}

private fun countryOfDomain(url: String): String? {
    val tld = runCatching { URI(url).host }.getOrNull()?.substringAfterLast('.')?.uppercase(Locale.ROOT) ?: return null
    if (tld == "UK") return "GB"
    return tld.takeIf { it in ISO_COUNTRIES && it !in GENERIC_TLDS }
}

/** Countries present, with how many spaces each has; the most numerous first. */
fun countriesOf(spaces: Iterable<Space>): List<Pair<String, Int>> =
    spaces.mapNotNull(::countryOf).groupingBy { it }.eachCount().toList().sortedWith(compareBy({ -it.second }, { it.first }))

data class Coordinates(val lat: Double, val lon: Double)

val Space.coordinates: Coordinates?
    get() {
        val lat = data?.location?.lat ?: return null
        val lon = data.location.lon ?: return null
        // (0, 0) is what an unfilled form publishes, not a hackerspace in the Gulf of Guinea
        return if (lat == 0.0 && lon == 0.0) null else Coordinates(lat, lon)
    }

fun distanceKm(a: Coordinates, b: Coordinates): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
    return 2 * 6371.0 * asin(sqrt(h))
}

fun nearest(spaces: Iterable<Space>, to: Coordinates, limit: Int): List<Pair<Space, Double>> =
    spaces.mapNotNull { space -> space.coordinates?.let { space to distanceKm(to, it) } }
        .sortedBy { it.second }
        .take(limit)
