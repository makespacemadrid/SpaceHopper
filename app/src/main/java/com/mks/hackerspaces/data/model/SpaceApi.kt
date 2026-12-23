package com.mks.hackerspaces.data.model

/**
 * A SpaceAPI document as published by a space, reduced to what the app understands. Everything
 * but the name is optional: spaces publish very different subsets of the spec.
 */
data class SpaceApi(
    val space: String,
    val logo: String? = null,
    /** Homepage of the space. The endpoint URL (the space's ID) lives in [Space.url]. */
    val website: String? = null,
    val location: Location? = null,
    val state: State? = null,
    val contact: Contact? = null,
    val sensors: Sensors? = null,
    val feeds: Feeds? = null,
    val links: List<Link> = emptyList(),
    val projects: List<String> = emptyList(),
    val membershipPlans: List<MembershipPlan> = emptyList(),
    val linkedSpaces: List<LinkedSpace> = emptyList(),
    val cams: List<String> = emptyList(),
    val events: List<SpaceEvent> = emptyList(),
)

data class Location(
    val address: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val timezone: String? = null,
    val countryCode: String? = null,
    val hint: String? = null,
    val areas: List<Area> = emptyList(),
)

data class Area(val name: String?, val description: String?, val squareMeters: Double?)

data class State(
    val open: Boolean? = null,
    /** Epoch seconds, as published. */
    val lastChange: Long? = null,
    val icon: IconState? = null,
    val message: String? = null,
    val triggerPerson: String? = null,
)

data class IconState(val open: String?, val closed: String?)

data class Contact(
    val phone: String? = null,
    val email: String? = null,
    val twitter: String? = null,
    val instagram: String? = null,
    val mastodon: String? = null,
    val matrix: String? = null,
    val irc: String? = null,
    val mailingList: String? = null,
    val facebook: String? = null,
    val telegram: String? = null,
    val discord: String? = null,
    val xmpp: String? = null,
)

data class Feeds(val calendar: Feed? = null, val blog: Feed? = null, val wiki: Feed? = null)

/** [type] is free text in the wild ("ical", "text/calendar", "rss"...). */
data class Feed(val type: String?, val url: String)

data class Link(val name: String?, val description: String?, val url: String)

data class MembershipPlan(
    val name: String?,
    val value: Double?,
    val currency: String?,
    val billingInterval: String?,
    val description: String?,
)

data class LinkedSpace(val endpoint: String?, val website: String?)

data class SpaceEvent(val name: String?, val type: String?, val timestamp: Long?, val extra: String?)

data class Sensors(
    val temperature: List<SensorValue> = emptyList(),
    val humidity: List<SensorValue> = emptyList(),
    val powerConsumption: List<SensorValue> = emptyList(),
    val peopleNowPresent: List<SensorValue> = emptyList(),
    val totalMemberCount: List<SensorValue> = emptyList(),
    /** [SensorValue.value] is 1 when locked, 0 when unlocked. */
    val doorLocked: List<SensorValue> = emptyList(),
    val barometer: List<SensorValue> = emptyList(),
    val carbonDioxide: List<SensorValue> = emptyList(),
    val beverageSupply: List<SensorValue> = emptyList(),
    val networkConnections: List<SensorValue> = emptyList(),
    val powerGeneration: List<SensorValue> = emptyList(),
)

data class SensorValue(
    val value: Double?,
    val unit: String? = null,
    val location: String? = null,
    val name: String? = null,
    val description: String? = null,
    val type: String? = null,
    /** People listed by `people_now_present`. */
    val names: List<String> = emptyList(),
    /** Epoch seconds. */
    val lastChange: Long? = null,
)
