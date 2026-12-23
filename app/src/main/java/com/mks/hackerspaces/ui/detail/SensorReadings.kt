package com.mks.hackerspaces.ui.detail

import androidx.annotation.StringRes
import com.mks.hackerspaces.R
import com.mks.hackerspaces.data.model.SensorValue
import com.mks.hackerspaces.data.model.Sensors
import java.text.NumberFormat
import java.util.Locale

enum class SensorKind(@param:StringRes val label: Int) {
    PEOPLE(R.string.people_here),
    DOOR(R.string.sensor_door),
    TEMPERATURE(R.string.sensor_temperature),
    HUMIDITY(R.string.sensor_humidity),
    CO2(R.string.sensor_co2),
    PRESSURE(R.string.sensor_pressure),
    POWER(R.string.sensor_power),
    GENERATION(R.string.sensor_generation),
    NETWORK(R.string.sensor_network),
    BEVERAGES(R.string.sensor_beverages),
    MEMBERS(R.string.sensor_members),
}

/** One sensor, ready to show. [locked] is only set for doors, whose value is not a number. */
data class Reading(val kind: SensorKind, val value: String?, val locked: Boolean?, val where: String?, val names: List<String>)

private fun unit(kind: SensorKind, published: String?): String {
    val unit = published?.trim().orEmpty()
    return when (kind) {
        SensorKind.TEMPERATURE -> when (unit) { "C", "°C", "" -> "°C"; "F", "°F" -> "°F"; else -> unit }
        SensorKind.HUMIDITY -> unit.ifEmpty { "%" }
        SensorKind.PRESSURE -> if (unit.equals("hPa", ignoreCase = true) || unit.isEmpty()) "hPa" else unit
        SensorKind.CO2 -> unit.ifEmpty { "ppm" }
        SensorKind.POWER, SensorKind.GENERATION -> unit.ifEmpty { "W" }
        // These are counts: the published unit ("device(s)", "clients", "btl") adds nothing
        SensorKind.PEOPLE, SensorKind.NETWORK, SensorKind.MEMBERS, SensorKind.DOOR -> ""
        SensorKind.BEVERAGES -> if (unit == "btl") "" else unit
    }
}

private fun number(value: Double, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(value)

private fun readings(kind: SensorKind, values: List<SensorValue>, locale: Locale): List<Reading> = values.mapNotNull { sensor ->
    val value = sensor.value
    if (value == null && sensor.names.isEmpty()) return@mapNotNull null
    Reading(
        kind = kind,
        value = value?.takeIf { kind != SensorKind.DOOR }?.let {
            val unit = unit(kind, sensor.unit)
            if (unit.isEmpty()) number(it, locale) else "${number(it, locale)} $unit"
        },
        locked = value?.takeIf { kind == SensorKind.DOOR }?.let { it != 0.0 },
        where = listOfNotNull(sensor.name, sensor.location, sensor.type).distinct().joinToString(" · ").ifEmpty { null },
        names = sensor.names,
    )
}

/** Every sensor the app understands that has something to say, most useful first. */
fun sensorReadings(sensors: Sensors, locale: Locale = Locale.getDefault()): List<Reading> = listOf(
    SensorKind.PEOPLE to sensors.peopleNowPresent,
    SensorKind.DOOR to sensors.doorLocked,
    SensorKind.TEMPERATURE to sensors.temperature,
    SensorKind.HUMIDITY to sensors.humidity,
    SensorKind.CO2 to sensors.carbonDioxide,
    SensorKind.PRESSURE to sensors.barometer,
    SensorKind.POWER to sensors.powerConsumption,
    SensorKind.GENERATION to sensors.powerGeneration,
    SensorKind.NETWORK to sensors.networkConnections,
    SensorKind.BEVERAGES to sensors.beverageSupply,
    SensorKind.MEMBERS to sensors.totalMemberCount,
).flatMap { (kind, values) -> readings(kind, values, locale) }
