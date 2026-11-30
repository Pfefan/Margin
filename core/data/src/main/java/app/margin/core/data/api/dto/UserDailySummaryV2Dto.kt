package app.margin.core.data.api.dto

import app.margin.core.data.api.GarminJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

@Serializable(with = UserDailySummaryV2ListSerializer::class)
internal data class UserDailySummaryV2ListDto(
    val days: List<UserDailySummaryV2Dto> = emptyList(),
)

internal object UserDailySummaryV2ListSerializer : KSerializer<UserDailySummaryV2ListDto> {
    private val inner = ListSerializer(UserDailySummaryV2Dto.serializer())

    override val descriptor: SerialDescriptor = inner.descriptor

    override fun deserialize(decoder: Decoder): UserDailySummaryV2ListDto {
        val element = decoder.decodeSerializableValue(JsonElement.serializer())
        val candidate =
            when (element) {
                is JsonObject -> element["data"] ?: JsonNull
                is JsonArray -> element
                else -> element
            }
        if (candidate is JsonArray) {
            return UserDailySummaryV2ListDto(GarminJson.json.decodeFromJsonElement(inner, candidate))
        }
        if (element is JsonObject && element.isEmpty()) return UserDailySummaryV2ListDto(emptyList())
        throw SerializationException("v2 summaries: expected data array, got ${kindOf(element)}")
    }

    private fun kindOf(element: JsonElement): String =
        when (element) {
            is JsonObject -> "object without data array"
            is JsonArray -> "empty array"
            else -> "primitive"
        }

    override fun serialize(
        encoder: Encoder,
        value: UserDailySummaryV2ListDto,
    ) = encoder.encodeSerializableValue(inner, value.days)
}

@Serializable
internal data class UserDailySummaryV2Dto(
    @Serializable(with = CalendarDateStringSerializer::class) val calendarDate: String? = null,
    val heartRate: HeartRateV2Dto? = null,
    val stress: StressV2Dto? = null,
    val bodyBattery: BodyBatteryV2Dto? = null,
    val respiration: RespirationV2Dto? = null,
) {
    @Serializable
    data class HeartRateV2Dto(
        @Serializable(with = LenientIntSerializer::class) val minValue: Int? = null,
        @Serializable(with = LenientIntSerializer::class) val maxValue: Int? = null,
        @Serializable(with = LenientIntSerializer::class) val restingValue: Int? = null,
    )

    @Serializable
    data class StressV2Dto(
        @Serializable(with = LenientIntSerializer::class) val avgLevel: Int? = null,
        @Serializable(with = LenientIntSerializer::class) val maxLevel: Int? = null,
    )

    @Serializable
    data class BodyBatteryV2Dto(
        @Serializable(with = LenientIntSerializer::class) val minValue: Int? = null,
        @Serializable(with = LenientIntSerializer::class) val maxValue: Int? = null,
        @Serializable(with = LenientIntSerializer::class) val chargedValue: Int? = null,
        @Serializable(with = LenientIntSerializer::class) val drainedValue: Int? = null,
        @Serializable(with = LenientIntSerializer::class) val latestValue: Int? = null,
        @Serializable(with = LenientIntSerializer::class) val endOfDayValue: Int? = null,
    )

    @Serializable
    data class RespirationV2Dto(
        @Serializable(with = LenientDoubleSerializer::class) val avgValue: Double? = null,
        @Serializable(with = LenientDoubleSerializer::class) val maxValue: Double? = null,
        @Serializable(with = LenientDoubleSerializer::class) val minValue: Double? = null,
    )
}
