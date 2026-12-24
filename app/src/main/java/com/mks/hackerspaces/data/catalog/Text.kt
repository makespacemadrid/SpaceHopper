package com.mks.hackerspaces.data.catalog

import java.text.Normalizer
import java.util.Locale

private val MARKS = Regex("\\p{Mn}+")

/** Lower case without accents, so that "lubeck" finds "Lübeck". */
fun String.fold(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(MARKS, "")
        // Letters that do not decompose
        .replace('ł', 'l').replace('ø', 'o').replace("ß", "ss")
