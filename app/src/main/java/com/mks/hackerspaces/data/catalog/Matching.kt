package com.mks.hackerspaces.data.catalog

import java.net.URI

/*
 * Which fablabs.io labs are the same place as a SpaceAPI space. Neither the name nor the distance
 * is enough on its own: two signals are needed (same website, same name, close together), and in
 * doubt two entries are better than mixing two places. One lab joins one space at most.
 */

/** What is compared, on either side. */
data class Candidate(
    val id: String,
    val name: String,
    val websites: List<String>,
    val position: Coordinates?,
)

/** Same website: apart from each other no more than this (measured: 2.3 km for one real space). */
private const val SAME_WEB_KM = 3.0
/** Same name and website: room for a badly placed point. */
private const val SAME_BOTH_KM = 10.0
/** Same name only: practically the same spot. */
private const val SAME_NAME_KM = 1.0

/** Hosts where the site is the path, not the host: a profile, a group, a page. */
private val PLATFORMS = setOf(
    "facebook.com", "fb.com", "web.facebook.com", "m.facebook.com", "instagram.com", "twitter.com", "x.com",
    "youtube.com", "youtu.be", "linkedin.com", "vk.com", "t.me", "github.com", "gitlab.com", "sites.google.com",
    "drive.google.com", "plus.google.com", "meetup.com", "linktr.ee", "flickr.com", "vimeo.com", "pinterest.com",
    "tiktok.com", "thingiverse.com", "fablabs.io", "wiki.hackerspaces.org", "mp.weixin.qq.com", "blog.naver.com",
)

/** Names that say what a place is, not which one. */
private val GENERIC_NAMES = setOf("fablab", "makerspace", "hackerspace", "hackspace", "makerlab", "lab", "space")

private val LEGAL_SUFFIX = Regex("\\b(e\\s?\\.?\\s?v\\.?|asbl|vzw)(?=\\W|$)")
private val NOT_ALNUM = Regex("[^\\p{L}\\p{N}]+")

/** "FabLab Lübeck e.V." and "FabLab-Lübeck" are the same name. */
private fun compactName(name: String): String = name.fold().replace(LEGAL_SUFFIX, "").replace(NOT_ALNUM, "")

private data class Web(val host: String, val path: String)

private fun webOf(address: String): Web? {
    val text = address.trim()
    val uri = runCatching { URI(if ("://" in text) text else "http://$text") }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.")?.takeIf { '.' in it } ?: return null
    return Web(host, uri.path.orEmpty().trim('/').lowercase())
}

private fun sameSite(a: Web, b: Web): Boolean {
    if (a.host != b.host) return false
    if (a.host in PLATFORMS) return a.path.isNotEmpty() && a.path == b.path
    // Two different sections of one site (a university, say) may be two different places
    return a.path.isEmpty() || b.path.isEmpty() || a.path.substringBefore('/') == b.path.substringBefore('/')
}

private class Prepared(val candidate: Candidate) {
    val name = compactName(candidate.name)
    val webs = candidate.websites.mapNotNull(::webOf)
}

private class Match(val space: String, val lab: String, val strength: Int, val km: Double)

/** Returns lab id by space id. */
fun matchLabs(spaces: List<Candidate>, labs: List<Candidate>): Map<String, String> {
    val prepared = labs.map(::Prepared)
    val byName = prepared.groupBy { it.name }
    val byHost = HashMap<String, MutableList<Prepared>>()
    prepared.forEach { lab -> lab.webs.forEach { byHost.getOrPut(it.host) { ArrayList() }.add(lab) } }

    val pairs = ArrayList<Match>()
    spaces.forEach { candidate ->
        val space = Prepared(candidate)
        // Only labs sharing the name or the host can match at all
        val possible = LinkedHashSet<Prepared>()
        byName[space.name]?.let(possible::addAll)
        space.webs.forEach { web -> byHost[web.host]?.let(possible::addAll) }
        possible.forEach { lab ->
            val sameName = space.name.isNotEmpty() && space.name == lab.name
            val sameWeb = space.webs.any { a -> lab.webs.any { b -> sameSite(a, b) } }
            val a = candidate.position
            val b = lab.candidate.position
            val km = if (a != null && b != null) distanceKm(a, b) else null
            val matches = when {
                sameName && sameWeb -> km == null || km <= SAME_BOTH_KM
                km == null -> false
                sameWeb -> km <= SAME_WEB_KM
                sameName -> km <= SAME_NAME_KM && space.name !in GENERIC_NAMES
                else -> false
            }
            if (matches) {
                val strength = (if (sameName) 2 else 0) + (if (sameWeb) 1 else 0)
                pairs.add(Match(candidate.id, lab.candidate.id, strength, km ?: Double.MAX_VALUE))
            }
        }
    }

    // Strongest first, each side once
    val result = LinkedHashMap<String, String>()
    val taken = HashSet<String>()
    pairs.sortedWith(compareBy<Match>({ -it.strength }, { it.km }, { it.space }, { it.lab })).forEach {
        if (it.space !in result && it.lab !in taken) {
            result[it.space] = it.lab
            taken.add(it.lab)
        }
    }
    return result
}
