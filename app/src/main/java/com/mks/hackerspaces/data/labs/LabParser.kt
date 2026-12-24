package com.mks.hackerspaces.data.labs

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.Reader

/** Labs that are gone or do not exist yet are not listed. */
private val EXCLUDED_STATUS = setOf("closed", "planned")

/**
 * Reads the fablabs.io list (several megabytes) lab by lab, keeping only what the app uses.
 * A field of an unexpected type is ignored; a lab without id, slug or name is skipped.
 */
fun parseLabs(input: Reader): List<Lab> {
    val labs = ArrayList<Lab>()
    val seen = HashSet<Long>()
    JsonReader(input).use { reader ->
        reader.beginArray()
        while (reader.hasNext()) {
            if (reader.peek() != JsonToken.BEGIN_OBJECT) reader.skipValue()
            else readLab(reader)?.takeIf { seen.add(it.id) }?.let(labs::add)
        }
        reader.endArray()
    }
    return labs
}

private fun readLab(reader: JsonReader): Lab? {
    val fields = HashMap<String, String>()
    var links = emptyList<String>()
    reader.beginObject()
    while (reader.hasNext()) {
        val name = reader.nextName()
        when {
            name == "links" && reader.peek() == JsonToken.BEGIN_ARRAY -> links = readLinks(reader)
            name in FIELDS -> reader.scalar()?.let { fields[name] = it }
            else -> reader.skipValue()
        }
    }
    reader.endObject()

    fun text(name: String, max: Int = 200) = plainText(fields[name], max)?.replace('\n', ' ')
    if (fields["activity_status"] in EXCLUDED_STATUS) return null
    val id = fields["id"]?.toLongOrNull() ?: return null
    val slug = fields["slug"]?.takeIf { it.isNotBlank() && it.none { c -> c.isWhitespace() || c in "/?#%" } }
        ?: return null
    val lat = fields["latitude"]?.toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
    val lon = fields["longitude"]?.toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
    // (0, 0) is what an unfilled form publishes
    val placed = lat != null && lon != null && !(lat == 0.0 && lon == 0.0)
    return Lab(
        id = id,
        slug = slug,
        name = text("name") ?: return null,
        kind = text("kind_name"),
        blurb = plainText(fields["blurb"], 600),
        description = plainText(fields["description"], 1500),
        avatar = fields["avatar_url"],
        address = listOfNotNull(text("address_1"), text("address_2")).joinToString(", ").ifEmpty { null },
        city = text("city", 80),
        county = text("county", 80),
        postalCode = text("postal_code", 20),
        countryCode = fields["country_code"]?.trim()?.uppercase()?.takeIf { it.length == 2 },
        lat = lat.takeIf { placed },
        lon = lon.takeIf { placed },
        addressNotes = plainText(fields["address_notes"], 300),
        phone = text("phone", 60),
        email = text("email", 120),
        links = links,
    )
}

private val FIELDS = setOf(
    "id", "slug", "name", "kind_name", "activity_status", "blurb", "description", "avatar_url",
    "address_1", "address_2", "city", "county", "postal_code", "country_code", "latitude",
    "longitude", "address_notes", "phone", "email",
)

/** A string or number as text; anything else is consumed and gives null. */
private fun JsonReader.scalar(): String? = when (peek()) {
    JsonToken.STRING, JsonToken.NUMBER -> nextString()
    else -> {
        skipValue()
        null
    }
}

private fun readLinks(reader: JsonReader): List<String> {
    val links = ArrayList<String>()
    reader.beginArray()
    while (reader.hasNext()) {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            reader.skipValue()
            continue
        }
        reader.beginObject()
        while (reader.hasNext()) {
            if (reader.nextName() == "url") reader.scalar()?.trim()?.takeIf { it.isNotEmpty() }?.let(links::add)
            else reader.skipValue()
        }
        reader.endObject()
    }
    reader.endArray()
    return links.distinct().take(8)
}
