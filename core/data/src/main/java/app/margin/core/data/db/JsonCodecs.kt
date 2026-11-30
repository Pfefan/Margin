package app.margin.core.data.db

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

internal fun encodeHabitEntries(entries: Map<String, HabitEntryData>): String = json.encodeToString(entries)

internal fun decodeHabitEntries(raw: String?): Map<String, HabitEntryData> {
    if (raw == null) return emptyMap()
    return json.decodeFromString(raw)
}

internal fun encodeZoneFloors(floors: List<Int>): String = json.encodeToString(floors)

internal fun decodeZoneFloors(raw: String): List<Int> = json.decodeFromString(raw)

internal fun encodeIntList(values: List<Int>): String = json.encodeToString(values)

internal fun decodeIntList(raw: String): List<Int> = json.decodeFromString(raw)

@Serializable
internal data class TimedSampleData(
    val timestampMillis: Long,
    val value: Int,
)

internal fun encodeSamples(samples: List<TimedSampleData>): String = json.encodeToString(samples)

internal fun decodeSamples(raw: String?): List<TimedSampleData> {
    if (raw == null) return emptyList()
    return json.decodeFromString(raw)
}

internal fun encodeScoreComponents(components: Map<String, Int>): String = json.encodeToString(components)

internal fun decodeScoreComponents(raw: String?): Map<String, Int> {
    if (raw == null) return emptyMap()
    return json.decodeFromString(raw)
}
