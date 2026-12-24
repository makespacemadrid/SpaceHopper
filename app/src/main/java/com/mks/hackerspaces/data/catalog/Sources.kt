package com.mks.hackerspaces.data.catalog

/** Where places come from, as chosen in Settings. At least one is always on. */
data class Sources(val spaceApi: Boolean = true, val fablabs: Boolean = true) {
    val both get() = spaceApi && fablabs

    /** Turning off the last one changes nothing. */
    fun with(spaceApi: Boolean = this.spaceApi, fablabs: Boolean = this.fablabs): Sources =
        if (spaceApi || fablabs) Sources(spaceApi, fablabs) else this
}
