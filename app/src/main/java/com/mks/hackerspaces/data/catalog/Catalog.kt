package com.mks.hackerspaces.data.catalog

import com.mks.hackerspaces.data.labs.Lab
import com.mks.hackerspaces.data.labs.isLabRef
import com.mks.hackerspaces.data.model.Contact
import com.mks.hackerspaces.data.model.Link
import com.mks.hackerspaces.data.model.Location
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.data.model.SpaceApi

/** Every place the app knows, from both sources, each real one once. */
class Catalog(
    val places: List<Space>,
    /** Identity of a lab that is shown as a SpaceAPI space → URL of that space. */
    val merged: Map<String, String>,
    /** Whether the stored fablabs.io list has been read: until then lab identities are unknown. */
    val labsLoaded: Boolean,
    /** The preferred spelling of each city, by [knownCity] key. */
    val cityNames: Map<String, String>,
    /** Merged places as SpaceAPI alone has them, by URL. */
    private val apiOnly: Map<String, Space> = emptyMap(),
) {
    private val byId by lazy { places.associateBy { it.url } }

    /**
     * What browsing (list, map, near me, search and their counts) shows with these [sources]. A
     * place in both stays while one of them is on and keeps its identity; with only fablabs.io it
     * is a fablab like any other, without status. What the user follows is not filtered: see [get].
     */
    fun visible(sources: Sources): List<Space> = if (sources.both) places else places.mapNotNull { place ->
        when {
            isLabRef(place.url) -> place.takeIf { sources.fablabs }
            sources.spaceApi -> apiOnly[place.url] ?: place
            else -> place.lab?.let { labPlace(it).copy(url = place.url, listedOnly = true, city = place.city) }
        }
    }

    /** The place with this identity, also when a lab has been merged into a space. */
    operator fun get(id: String): Space? = byId[merged[id] ?: id]
}

/** A link to a profile or a page elsewhere is not the place's own website. */
private val NOT_A_HOMEPAGE = Regex(
    "(?i)^(https?://)?([a-z]+\\.)?(facebook|fb|instagram|twitter|x|youtube|youtu|linkedin|vk|flickr|vimeo|pinterest|tiktok)\\.(com|be)(/|$)"
)

private fun homepageOf(lab: Lab) = lab.links.firstOrNull { !NOT_A_HOMEPAGE.containsMatchIn(it) }

private fun addressOf(lab: Lab): String? = listOfNotNull(
    lab.address, listOfNotNull(lab.postalCode, lab.city).joinToString(" ").ifEmpty { null },
).joinToString(", ").ifEmpty { null }

private fun labPlace(lab: Lab): Space {
    val website = homepageOf(lab)
    return Space(
        url = lab.ref,
        name = lab.name,
        data = SpaceApi(
            space = lab.name,
            logo = lab.avatar,
            website = website,
            location = Location(
                address = addressOf(lab), lat = lab.lat, lon = lab.lon, countryCode = lab.countryCode,
                hint = lab.addressNotes,
            ),
            contact = Contact(phone = lab.phone, email = lab.email),
            links = lab.links.filter { it != website }.map { Link(null, null, it) },
        ),
        lab = lab,
        city = cleanCity(lab.city),
    )
}

/** SpaceAPI rules; fablabs.io only fills what the space does not publish. */
private fun complete(space: Space, lab: Lab): Space {
    val data = space.data ?: return space.copy(lab = lab)
    val location = data.location ?: Location()
    val unplaced = space.coordinates == null
    val contact = data.contact ?: Contact()
    val published = (data.links.map { it.url } + listOfNotNull(data.website)).map(::linkKey).toSet()
    return space.copy(
        lab = lab,
        data = data.copy(
            logo = data.logo ?: lab.avatar,
            website = data.website ?: homepageOf(lab),
            location = location.copy(
                address = location.address ?: addressOf(lab),
                lat = if (unplaced) lab.lat else location.lat,
                lon = if (unplaced) lab.lon else location.lon,
                countryCode = location.countryCode ?: lab.countryCode,
                hint = location.hint ?: lab.addressNotes,
            ),
            contact = contact.copy(phone = contact.phone ?: lab.phone, email = contact.email ?: lab.email),
            links = data.links + lab.links.filter { linkKey(it) !in published }.map { Link(null, null, it) },
        ),
    )
}

private fun linkKey(url: String) =
    url.lowercase().substringAfter("://").removePrefix("www.").trimEnd('/')

/**
 * Builds the [Catalog]. Keep one instance: what depends only on the labs (thousands) is computed
 * once, and the SpaceAPI spaces, which change every minute, are cheap to redo. Not thread safe.
 */
class CatalogBuilder {
    private class Labs(val source: List<Lab>) {
        val places = source.map(::labPlace)
        val candidates = source.map {
            Candidate(it.ref, it.name, it.links, if (it.lat != null && it.lon != null) Coordinates(it.lat, it.lon) else null)
        }
        val cities = places.mapNotNull { place -> place.city?.let { city -> place.country?.let { knownCity(it, city) to city } } }
    }

    private var labs = Labs(emptyList())
    private var lastSpaces: List<Candidate>? = null
    private var matches = emptyMap<String, String>()

    /** @param lab the stored list, null while it is being read. */
    fun build(spaces: List<Space>, lab: List<Lab>?): Catalog {
        if (lab != null && lab !== labs.source) {
            labs = Labs(lab)
            lastSpaces = null
        }
        val current = labs
        val candidates = spaces.map { Candidate(it.url, it.name, listOfNotNull(it.data?.website), it.coordinates) }
        if (candidates != lastSpaces) {
            lastSpaces = candidates
            matches = matchLabs(candidates, current.candidates)
        }
        val labByRef = current.source.associateBy { it.ref }
        val completed = spaces.map { space ->
            val match = matches[space.url]?.let(labByRef::get)
            if (match == null) space else complete(space, match)
        }
        // Cities found next to a postcode also help to recognise the addresses that lack one
        val known = current.cities.mapTo(HashSet()) { it.first }
        completed.forEach { space ->
            val country = space.country ?: return@forEach
            cityFromAddress(space.data?.location?.address, country)?.let { known.add(knownCity(country, it)) }
        }
        val located = completed.map { space ->
            val city = cleanCity(space.lab?.city)
                ?: cityFromAddress(space.data?.location?.address, space.country, known)
            space.copy(city = city)
        }
        val merged = matches.entries.associate { (space, ref) -> ref to space }
        val places = located + current.places.filter { it.url !in merged }

        val spellings = HashMap<String, HashMap<String, Int>>()
        places.forEach { place ->
            val city = place.city ?: return@forEach
            val key = knownCity(place.country ?: return@forEach, city)
            spellings.getOrPut(key) { HashMap() }.merge(city, 1, Int::plus)
        }
        val names = spellings.mapValues { (_, counts) ->
            counts.entries.sortedWith(compareBy({ -it.value }, { it.key })).first().key
        }
        val apiOnly = spaces.filter { it.url in matches }.associate { space ->
            space.url to space.copy(city = cityFromAddress(space.data?.location?.address, space.country, known))
        }
        return Catalog(places, merged, lab != null, names, apiOnly)
    }
}
