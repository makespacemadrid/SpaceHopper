package com.mks.hackerspaces.ui.explore

import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.data.catalog.Sources
import com.mks.hackerspaces.data.catalog.coordinates
import com.mks.hackerspaces.data.catalog.distanceKm
import com.mks.hackerspaces.data.catalog.fold
import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.markerState

/** By where a place is registered; one that is in both sources is of both kinds. */
enum class PlaceKind {
    /** SpaceAPI: hackerspaces and makerspaces, which publish whether they are open. */
    HACKERSPACE,
    FABLAB;

    fun includes(space: Space) = if (this == HACKERSPACE) space.publishesStatus else space.lab != null
}

/** Search and filters shared by the list and the map: two views of the same selection. */
data class ExploreFilter(
    val query: String = "",
    val openNow: Boolean = false,
    val favoritesOnly: Boolean = false,
    /** ISO 3166 alpha-2. */
    val country: String? = null,
    val kind: PlaceKind? = null,
) {
    val isActive get() = query.isNotBlank() || openNow || favoritesOnly || country != null || kind != null
}

/** With one source the type filter has nothing to choose between: it is hidden and not applied. */
fun ExploreFilter.forSources(sources: Sources) = if (sources.both) this else copy(kind = null)

fun Iterable<Space>.filtered(filter: ExploreFilter, favorites: Set<String>): List<Space> {
    val query = filter.query.trim().fold()
    return filter { space ->
        (!filter.openNow || space.markerState.isOpenNow) &&
            (!filter.favoritesOnly || space.url in favorites) &&
            (filter.country == null || space.country == filter.country) &&
            (filter.kind == null || filter.kind.includes(space)) &&
            (query.isEmpty() || space.name.fold().contains(query) ||
                space.data?.location?.address?.fold()?.contains(query) == true)
    }
}

/** Countries present, with how many spaces each has; the most numerous first. */
fun countriesOf(spaces: Iterable<Space>): List<Pair<String, Int>> =
    spaces.mapNotNull { it.country }.groupingBy { it }.eachCount().toList().sortedWith(compareBy({ -it.second }, { it.first }))

fun nearest(spaces: Iterable<Space>, to: Coordinates, limit: Int): List<Pair<Space, Double>> =
    spaces.mapNotNull { space -> space.coordinates?.let { space to distanceKm(to, it) } }
        .sortedBy { it.second }
        .take(limit)
