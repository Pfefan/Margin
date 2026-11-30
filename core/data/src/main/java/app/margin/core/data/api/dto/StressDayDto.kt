package app.margin.core.data.api.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

@Serializable
internal data class StressDayDto(
    @Serializable(with = CalendarDateStringSerializer::class) val calendarDate: String? = null,
    val values: JsonElement? = null,
) {
    val averageStressLevel: Int?
        get() =
            when {
                values is kotlinx.serialization.json.JsonObject -> {
                    val overall = (values["overallStressLevel"] as? JsonPrimitive)?.doubleOrNull
                    val avg = (values["avgLevel"] as? JsonPrimitive)?.doubleOrNull
                    (overall ?: avg)?.toInt()
                }

                values is JsonPrimitive -> {
                    values.doubleOrNull?.toInt()
                }

                else -> {
                    null
                }
            }
}
