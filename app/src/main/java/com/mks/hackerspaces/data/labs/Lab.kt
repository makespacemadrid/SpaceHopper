package com.mks.hackerspaces.data.labs

/** A lab listed on fablabs.io, reduced to the fields the app uses. */
data class Lab(
    val id: Long,
    val slug: String,
    val name: String,
    /** "fab_lab", "mini_fab_lab" or "mobile". */
    val kind: String? = null,
    val blurb: String? = null,
    val description: String? = null,
    val avatar: String? = null,
    val address: String? = null,
    val city: String? = null,
    val county: String? = null,
    val postalCode: String? = null,
    val countryCode: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val addressNotes: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val links: List<String> = emptyList(),
) {
    /**
     * The identity of a place only fablabs.io knows, used where a SpaceAPI space uses its endpoint
     * URL. Deliberately not a web address: nothing may ever query it.
     */
    val ref: String get() = "$LAB_REF_PREFIX$id"

    val page: String get() = "https://www.fablabs.io/labs/$slug"
}

private const val LAB_REF_PREFIX = "fablabs:"

/** True for the identity of a fablabs.io-only place, which has no status to ask for. */
fun isLabRef(url: String): Boolean = url.startsWith(LAB_REF_PREFIX)
