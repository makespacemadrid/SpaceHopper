package com.mks.hackerspaces.data

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.mks.hackerspaces.data.model.Area
import com.mks.hackerspaces.data.model.Contact
import com.mks.hackerspaces.data.model.Feed
import com.mks.hackerspaces.data.model.Feeds
import com.mks.hackerspaces.data.model.IconState
import com.mks.hackerspaces.data.model.Link
import com.mks.hackerspaces.data.model.LinkedSpace
import com.mks.hackerspaces.data.model.Location
import com.mks.hackerspaces.data.model.MembershipPlan
import com.mks.hackerspaces.data.model.SensorValue
import com.mks.hackerspaces.data.model.Sensors
import com.mks.hackerspaces.data.model.SpaceApi
import com.mks.hackerspaces.data.model.SpaceEvent
import com.mks.hackerspaces.data.model.State
import java.net.URL

/**
 * Lenient SpaceAPI parser. Endpoints in the wild are often only loosely spec compliant
 * (wrong types, strings instead of booleans, legacy pre-0.13 fields...), so every field is
 * extracted defensively and a malformed optional field never invalidates the whole space.
 *
 * Every field `x` falls back to its `ext_x` variant, used by spaces for fields that were not
 * (or are not yet) part of the spec.
 */
object SpaceApiParser {

    fun parse(json: JsonElement, sourceUrl: String): SpaceApi {
        val root = json.asObjectOrNull() ?: throw IllegalArgumentException("SpaceAPI response is not a JSON object")
        val name = root.string("space") ?: throw IllegalArgumentException("Invalid space data: name missing")

        return SpaceApi(
            space = name,
            logo = resolveUrl(sourceUrl, root.string("logo")),
            website = root.string("url"),
            location = location(root),
            state = state(root, sourceUrl),
            contact = root.obj("contact")?.let(::contact),
            sensors = root.obj("sensors")?.let(::sensors),
            feeds = root.obj("feeds")?.let(::feeds),
            links = root.objects("links").mapNotNull { link ->
                link.string("url")?.let { Link(link.string("name"), link.string("description"), it) }
            },
            projects = root.strings("projects"),
            membershipPlans = root.objects("membership_plans").map {
                MembershipPlan(
                    name = it.string("name"),
                    value = it.double("value"),
                    currency = it.string("currency"),
                    billingInterval = it.string("billing_interval"),
                    description = it.string("description"),
                )
            },
            linkedSpaces = root.objects("linked_spaces").map {
                LinkedSpace(it.string("endpoint"), it.string("website"))
            },
            cams = root.strings("cam"),
            events = root.objects("events").map {
                SpaceEvent(it.string("name"), it.string("type"), it.long("timestamp"), it.string("extra"))
            },
        )
    }

    private fun state(root: JsonObject, sourceUrl: String): State? {
        val state = root.obj("state")
        // Pre-0.13 endpoints expose "open", "lastchange" and "icon" at the top level
        val icon = (state?.obj("icon") ?: root.obj("icon"))?.let {
            IconState(
                open = resolveUrl(sourceUrl, it.string("open")),
                closed = resolveUrl(sourceUrl, it.string("closed")),
            )
        }
        return State(
            open = state?.bool("open") ?: root.bool("open"),
            lastChange = state?.long("lastchange") ?: root.long("lastchange"),
            icon = icon,
            message = state?.string("message"),
            triggerPerson = state?.string("trigger_person"),
        ).takeIf { it != State() }
    }

    private fun location(root: JsonObject): Location? {
        val location = root.obj("location")
        // Very old endpoints put the coordinates at the top level
        return Location(
            address = location?.string("address") ?: root.string("address"),
            lat = (location?.double("lat") ?: root.double("lat"))?.takeIf { it in -90.0..90.0 },
            lon = (location?.double("lon") ?: root.double("lon"))?.takeIf { it in -180.0..180.0 },
            timezone = location?.string("timezone"),
            countryCode = location?.string("country_code"),
            hint = location?.string("hint"),
            areas = location?.objects("areas").orEmpty().map {
                Area(it.string("name"), it.string("description"), it.double("square_meters"))
            },
        ).takeIf { it != Location() }
    }

    private fun contact(json: JsonObject) = Contact(
        phone = json.string("phone"),
        email = json.string("email"),
        twitter = json.string("twitter"),
        instagram = json.string("instagram"),
        mastodon = json.string("mastodon"),
        matrix = json.string("matrix"),
        irc = json.string("irc"),
        mailingList = json.string("ml"),
        facebook = json.string("facebook"),
        telegram = json.string("telegram"),
        discord = json.string("discord"),
        // "jabber" was the name of this field in old versions of the spec
        xmpp = json.string("xmpp") ?: json.string("jabber"),
    ).takeIf { it != Contact() }

    private fun feeds(json: JsonObject): Feeds? {
        fun feed(name: String): Feed? = json.obj(name)?.let { feed ->
            feed.string("url")?.let { Feed(feed.string("type"), it) }
        }
        return Feeds(feed("calendar"), feed("blog"), feed("wiki")).takeIf { it != Feeds() }
    }

    private fun sensors(json: JsonObject) = Sensors(
        temperature = json.sensorList("temperature"),
        humidity = json.sensorList("humidity"),
        powerConsumption = json.sensorList("power_consumption"),
        peopleNowPresent = json.sensorList("people_now_present"),
        totalMemberCount = json.sensorList("total_member_count"),
        doorLocked = json.sensorList("door_locked"),
        barometer = json.sensorList("barometer"),
        carbonDioxide = json.sensorList("carbondioxide"),
        beverageSupply = json.sensorList("beverage_supply"),
        networkConnections = json.sensorList("network_connections"),
        powerGeneration = json.sensorList("power_generation"),
    ).takeIf { it != Sensors() }

    private fun JsonObject.sensorList(name: String): List<SensorValue> = objects(name).map {
        SensorValue(
            // door_locked publishes booleans
            value = it.double("value") ?: it.bool("value")?.let { flag -> if (flag) 1.0 else 0.0 },
            unit = it.string("unit"),
            location = it.string("location"),
            name = it.string("name"),
            description = it.string("description"),
            type = it.string("type"),
            names = it.strings("names"),
            lastChange = it.long("lastchange"),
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
}

internal fun JsonElement.asObjectOrNull(): JsonObject? = if (isJsonObject) asJsonObject else null

private fun JsonObject.field(name: String): JsonElement? =
    get(name)?.takeUnless { it.isJsonNull } ?: get("ext_$name")?.takeUnless { it.isJsonNull }

internal fun JsonObject.obj(name: String): JsonObject? = field(name)?.asObjectOrNull()

/** The field as a list, also accepting a single value where the spec asks for an array. */
private fun JsonObject.items(name: String): List<JsonElement> {
    val element = field(name) ?: return emptyList()
    return if (element.isJsonArray) element.asJsonArray.toList() else listOf(element)
}

private fun JsonObject.objects(name: String): List<JsonObject> = items(name).mapNotNull { it.asObjectOrNull() }

private fun JsonObject.strings(name: String): List<String> = items(name).mapNotNull { item ->
    item.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
}

private fun JsonObject.primitive(name: String): JsonPrimitive? =
    field(name)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive

internal fun JsonObject.string(name: String): String? =
    primitive(name)?.asString?.takeIf { it.isNotBlank() }

internal fun JsonObject.bool(name: String): Boolean? {
    val p = primitive(name) ?: return null
    return when {
        p.isBoolean -> p.asBoolean
        p.isNumber -> p.asDouble != 0.0
        else -> when (p.asString.trim().lowercase()) {
            "true", "open", "1", "yes" -> true
            "false", "closed", "0", "no" -> false
            else -> null
        }
    }
}

private fun JsonObject.double(name: String): Double? {
    val p = primitive(name) ?: return null
    if (p.isBoolean) return null
    return p.asString.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
}

internal fun JsonObject.long(name: String): Long? = double(name)?.toLong()
