package com.mks.hackerspaces.data.catalog

import com.mks.hackerspaces.data.model.Space
import java.net.URI
import java.util.Locale

/*
 * Country and city of a place. fablabs.io publishes both; SpaceAPI almost never does, so they are
 * deduced from the free-text address, and left unknown when that is not safe.
 */

private val ISO_COUNTRIES: Set<String> = Locale.getISOCountries().toSet()

private fun countryLocale(code: String) = Locale.Builder().setRegion(code).build()

fun countryName(code: String, language: Locale = Locale.getDefault()): String =
    countryLocale(code).getDisplayCountry(language)

/** Other ways people write a country. */
private val COUNTRY_ALIASES = mapOf(
    "usa" to "US", "uk" to "GB", "deutschland" to "DE", "the netherlands" to "NL", "holland" to "NL",
    "holanda" to "NL", "czech republic" to "CZ", "republica checa" to "CZ", "england" to "GB",
    "scotland" to "GB", "wales" to "GB", "inglaterra" to "GB", "escocia" to "GB", "gales" to "GB",
)

/** Country names in English and in the languages most used by the addresses published. */
private val COUNTRY_CODES: Map<String, String> by lazy {
    val languages = listOf("en", "de", "fr", "nl", "es", "it", "pt", "pl", "sv", "da").map(Locale::forLanguageTag)
    buildMap {
        ISO_COUNTRIES.forEach { code ->
            languages.forEach { put(countryName(code, it).fold(), code) }
        }
        putAll(COUNTRY_ALIASES)
    }
}

private val searchNames = HashMap<Pair<String, Locale>, List<String>>()

/** Every name a country can be searched by: Spanish, English and the phone's language, folded. */
fun countrySearchNames(code: String, device: Locale = Locale.getDefault()): List<String> =
    synchronized(searchNames) {
        searchNames.getOrPut(code to device) {
            (listOf(Locale.ENGLISH, Locale.forLanguageTag("es"), device).map { countryName(code, it).fold() } +
                COUNTRY_ALIASES.filterValues { it == code }.keys).distinct()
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
    location?.address?.split(',')?.lastOrNull()?.trim()?.trimEnd('.')?.fold()?.let { COUNTRY_CODES[it] }?.let { return it }
    return listOfNotNull(space.data?.website, space.url).firstNotNullOfOrNull(::countryOfDomain)
}

private fun countryOfDomain(url: String): String? {
    val tld = runCatching { URI(url).host }.getOrNull()?.substringAfterLast('.')?.uppercase(Locale.ROOT) ?: return null
    if (tld == "UK") return "GB"
    return tld.takeIf { it in ISO_COUNTRIES && it !in GENERIC_TLDS }
}

/** Cities known by several names. Only the usual ones: others are listed as each source writes them. */
private val CITY_GROUPS = listOf(
    "münchen|munich|múnich|muenchen", "köln|cologne|colonia|koeln", "nürnberg|nuremberg|núremberg|nuernberg",
    "hannover|hanover", "frankfurt|frankfurt am main|fráncfort", "freiburg|freiburg im breisgau|friburgo",
    "wien|vienna|viena", "zürich|zurich|zúrich|zuerich", "genève|geneva|ginebra|genf", "basel|basle|basilea|bâle",
    "bern|berne|berna", "milano|milan|milán", "roma|rome", "torino|turin|turín", "firenze|florence|florencia",
    "napoli|naples|nápoles", "venezia|venice|venecia", "praha|prague|praga", "warszawa|warsaw|varsovia",
    "kraków|cracow|cracovia", "wrocław|breslau|breslavia", "lisboa|lisbon|lisbonne",
    "bruxelles|brussel|brussels|bruselas", "antwerpen|antwerp|amberes|anvers", "gent|ghent|gante",
    "den haag|the hague|la haya|'s-gravenhage", "københavn|copenhagen|copenhague",
    "göteborg|gothenburg|gotemburgo|goteborg", "athína|athens|atenas|αθήνα", "moskva|moscow|moscú|москва",
    "beograd|belgrade|belgrado", "bucurești|bucharest|bucarest", "sevilla|seville", "marseille|marseilles|marsella",
    "lyon|lyons", "london|londres", "paris|parís", "berlin|berlín", "hamburg|hamburgo", "dresden|dresde",
)

private val CITY_ALIASES: Map<String, List<String>> by lazy {
    CITY_GROUPS.map { group -> group.split('|').map { it.fold() } }.associateBy { it.first() }
}
private val CITY_CANONICAL: Map<String, String> by lazy {
    CITY_ALIASES.flatMap { (canonical, names) -> names.map { it to canonical } }.toMap()
}

/** The same for every spelling of a city. */
fun cityKey(name: String): String = name.fold().trim().let { CITY_CANONICAL[it] ?: it }

fun citySearchNames(name: String): List<String> = cityKey(name).let { CITY_ALIASES[it] ?: listOf(name.fold()) }

private val PARENTHESES = Regex("\\([^)]*\\)?")
private val LEADING_POSTCODE = Regex("^(?:[A-Z]{1,2}-)?[0-9][0-9 -]{2,7}(?:\\s?[A-Z]{2}\\b)?\\s+")

/** The city as published by fablabs.io, without the extras some add; null if there is none. */
fun cleanCity(raw: String?): String? {
    val city = raw?.substringBefore(',')?.substringBefore(" / ")?.replace(PARENTHESES, " ")
        ?.trim()?.replace(LEADING_POSTCODE, "")?.replace(Regex("\\s+"), " ")?.trim(' ', '.', '-', ';') ?: return null
    if (city.length < 2 || city.any { it.isDigit() }) return null
    return if (city == city.uppercase() || city == city.lowercase()) {
        city.lowercase().replace(Regex("(^|[ -])(\\p{Ll})")) { it.groupValues[1] + it.groupValues[2].uppercase() }
    } else city
}

private const val NAME = "(\\p{Lu}[\\p{L}\\p{M} .'’/-]+?)"

/** "28039 Madrid", "CH-8005 Zürich", "1075 TX Amsterdam", "212 18 Malmö", "71-610 Szczecin". */
private val POSTCODE_CITY = Regex(
    "^(?:[A-Z]{1,2}[- ])?(?:\\d{4,5}|\\d{3} \\d{2}|\\d{2}-\\d{3})(?:\\s?[A-Z]{2}(?=\\s))?\\s+$NAME(?:\\s+[A-Z]{2})?$"
)
/** "Leeds LS7 1AD". */
private val CITY_UK_POSTCODE = Regex("^$NAME\\s+[A-Z]{1,2}\\d[A-Z\\d]?\\s?\\d[A-Z]{2}$")
/** The "WA 98105" that follows a city in the United States. */
private val US_STATE_ZIP = Regex("^[A-Z]{2}\\s+\\d{5}(-\\d{4})?$")
private val STREET_WORDS = Regex(
    "(?i)\\b(road|rd|street|st|avenue|ave|way|drive|lane|boulevard|blvd|court|square|floor|unit|building|suite|rue|via|calle)\\b|stra(ß|ss)e|str\\."
)

/**
 * The city in a free-text address, only when it can be told apart: next to a postcode, or a whole
 * comma-separated part that is a city already [known] in that country.
 */
fun cityFromAddress(address: String?, country: String?, known: Set<String> = emptySet()): String? {
    val parts = address?.split(',', '\n', ';')?.map { it.replace(PARENTHESES, " ").trim().trimEnd('.') }
        ?.filter { it.isNotEmpty() } ?: return null
    for (index in parts.indices.reversed()) {
        val part = parts[index]
        if (US_STATE_ZIP.matches(part)) {
            parts.getOrNull(index - 1)?.takeIf { plausibleCity(it) }?.let { return it }
        }
        val found = POSTCODE_CITY.matchEntire(part) ?: CITY_UK_POSTCODE.matchEntire(part)
        found?.groupValues?.get(1)?.trim()?.takeIf { plausibleCity(it) }?.let { return it }
    }
    if (country == null) return null
    // The first part of a longer address is a street or a name, not the city
    val candidates = if (parts.size > 1) parts.drop(1) else parts
    return candidates.lastOrNull { knownCity(country, it) in known }
}

private fun plausibleCity(text: String) = text.length >= 2 && text.none { it.isDigit() } && !STREET_WORDS.containsMatchIn(text)

/** How [cityFromAddress] is told which cities exist where. */
fun knownCity(country: String, city: String): String = "$country|${cityKey(city)}"
