package com.mks.hackerspaces.ui.map

/** The only place that knows where the map comes from (see docs/DECISIONS/0004-mapa.md). */
object MapStyles {
    private const val LIGHT = "https://tiles.openfreemap.org/styles/positron"
    private const val DARK = "https://tiles.openfreemap.org/styles/dark"

    /** A font the styles above serve glyphs for. */
    const val FONT = "Noto Sans Bold"

    fun url(dark: Boolean) = if (dark) DARK else LIGHT
}
