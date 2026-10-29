package com.mks.hackerspaces

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.net.URL

data class SpaceApi(
    val space: String?,
    val logo: String?,
    val url: String, // We use this as ID mostly
    val location: Location?,
    val state: State?,
    val contact: Contact?,
    val sensors: Sensors?,
)

data class Location(
    val address: String?,
    val lat: Double?,
    val lon: Double?,
)

data class State(
    val open: Boolean?,
    val lastChange: Long?,
    val icon: IconState?
)

data class IconState(
    val open: String?,
    val closed: String?
)

data class Contact(
    val phone: String?,
    val email: String?,
    val twitter: String?,
    val instagram: String?
)

data class Sensors(
    val temperature: List<SensorValue>?,
    val humidity: List<SensorValue>?,
    val powerConsumption: List<SensorValue>?
)

data class SensorValue(
    val value: Double?,
    val unit: String?,
    val location: String?,
    val name: String?
)

/**
 * Lenient SpaceAPI parser. Endpoints in the wild are often only loosely spec compliant
 * (wrong types, strings instead of booleans, legacy pre-0.13 fields...), so every field is
 * extracted defensively and a malformed optional field never invalidates the whole space.
 */
object SpaceApiParser {

    fun parse(json: JsonElement, sourceUrl: String): SpaceApi {
        val root = json.asObjectOrNull() ?: throw IllegalArgumentException("SpaceAPI response is not a JSON object")
        val name = root.string("space") ?: throw IllegalArgumentException("Invalid space data: name missing")

        val stateObj = root.obj("state")
        // Pre-0.13 endpoints expose "open" and "icon" at the top level
        val open = stateObj?.bool("open") ?: root.bool("open")
        val lastChange = stateObj?.long("lastchange") ?: root.long("lastchange")
        val iconObj = stateObj?.obj("icon") ?: root.obj("icon")
        val icon = iconObj?.let {
            IconState(
                open = resolveUrl(sourceUrl, it.string("open")),
                closed = resolveUrl(sourceUrl, it.string("closed"))
            )
        }

        val location = root.obj("location")?.let {
            Location(address = it.string("address"), lat = it.double("lat"), lon = it.double("lon"))
        }

        val contact = root.obj("contact")?.let {
            Contact(
                phone = it.string("phone"),
                email = it.string("email"),
                twitter = it.string("twitter"),
                instagram = it.string("instagram")
            )
        }

        val sensors = root.obj("sensors")?.let {
            Sensors(
                temperature = it.sensorList("temperature"),
                humidity = it.sensorList("humidity"),
                powerConsumption = it.sensorList("power_consumption")
            )
        }

        return SpaceApi(
            space = name,
            logo = resolveUrl(sourceUrl, root.string("logo")),
            url = sourceUrl,
            location = location,
            state = if (open != null || lastChange != null || icon != null) State(open, lastChange, icon) else null,
            contact = contact,
            sensors = sensors
        )
    }

    private fun resolveUrl(base: String, value: String?): String? {
        if (value.isNullOrBlank()) return null
        return try {
            URL(URL(base), value.trim()).toString()
        } catch (e: Exception) {
            value.trim()
        }
    }

    private fun JsonElement.asObjectOrNull(): JsonObject? = if (isJsonObject) asJsonObject else null

    private fun JsonObject.obj(name: String): JsonObject? = get(name)?.asObjectOrNull()

    private fun JsonObject.primitive(name: String): JsonPrimitive? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive

    private fun JsonObject.string(name: String): String? =
        primitive(name)?.asString?.takeIf { it.isNotBlank() }

    private fun JsonObject.bool(name: String): Boolean? {
        val p = primitive(name) ?: return null
        return when {
            p.isBoolean -> p.asBoolean
            p.isNumber -> p.asInt != 0
            else -> when (p.asString.trim().lowercase()) {
                "true", "open", "1", "yes" -> true
                "false", "closed", "0", "no" -> false
                else -> null
            }
        }
    }

    private fun JsonObject.double(name: String): Double? {
        val p = primitive(name) ?: return null
        return if (p.isNumber) p.asDouble else p.asString.trim().toDoubleOrNull()
    }

    private fun JsonObject.long(name: String): Long? = double(name)?.toLong()

    private fun JsonObject.sensorList(name: String): List<SensorValue>? {
        val element = get(name) ?: return null
        val items: List<JsonElement> = when {
            element.isJsonArray -> (element as JsonArray).toList()
            element.isJsonObject -> listOf(element)
            else -> return null
        }
        return items.mapNotNull { item ->
            item.asObjectOrNull()?.let {
                SensorValue(
                    value = it.double("value"),
                    unit = it.string("unit"),
                    location = it.string("location"),
                    name = it.string("name")
                )
            }
        }.takeIf { it.isNotEmpty() }
    }
}
