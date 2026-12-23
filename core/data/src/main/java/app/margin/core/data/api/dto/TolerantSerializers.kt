@file:OptIn(ExperimentalSerializationApi::class)

package app.margin.core.data.api.dto

import app.margin.core.data.api.GarminJson
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

internal object CalendarDateStringSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor = String.serializer().descriptor

    override fun deserialize(decoder: Decoder): String? =
        when (val element = decoder.decodeSerializableValue(JsonElement.serializer())) {
            is JsonPrimitive -> {
                if (element === JsonNull || element.content == "null") {
                    null
                } else {
                    element.content.takeIf { it.isNotEmpty() }?.substringBefore('T')
                }
            }

            is JsonObject -> {
                val local = (element["localDate"] ?: element["date"]) as? JsonPrimitive
                local?.content?.substringBefore('T')
            }

            else -> {
                null
            }
        }

    override fun serialize(
        encoder: Encoder,
        value: String?,
    ) = if (value == null) encoder.encodeNull() else encoder.encodeString(value)
}

internal object EpochInstantSerializer : KSerializer<Long?> {
    override val descriptor: SerialDescriptor = Long.serializer().descriptor

    override fun deserialize(decoder: Decoder): Long? =
        when (val element = decoder.decodeSerializableValue(JsonElement.serializer())) {
            is JsonPrimitive -> {
                if (element === JsonNull || element.content == "null") {
                    null
                } else {
                    element.content.toLongOrNull() ?: parseIsoUtc(element.content)
                }
            }

            else -> {
                null
            }
        }

    override fun serialize(
        encoder: Encoder,
        value: Long?,
    ) = if (value == null) encoder.encodeNull() else encoder.encodeLong(value)

    private fun parseIsoUtc(text: String): Long? =
        runCatching {
            java.time.Instant
                .parse(if (text.endsWith("Z") || text.contains('+')) text else text + "Z")
                .toEpochMilli()
        }.getOrNull()
}

internal object LenientIntSerializer : KSerializer<Int?> {
    override val descriptor: SerialDescriptor = Int.serializer().descriptor

    override fun deserialize(decoder: Decoder): Int? = contentOrNull(decoder)?.toDoubleOrNull()?.toInt()

    override fun serialize(
        encoder: Encoder,
        value: Int?,
    ) = if (value == null) encoder.encodeNull() else encoder.encodeInt(value)
}

internal object LenientLongSerializer : KSerializer<Long?> {
    override val descriptor: SerialDescriptor = Long.serializer().descriptor

    override fun deserialize(decoder: Decoder): Long? = contentOrNull(decoder)?.toDoubleOrNull()?.toLong()

    override fun serialize(
        encoder: Encoder,
        value: Long?,
    ) = if (value == null) encoder.encodeNull() else encoder.encodeLong(value)
}

internal object LenientDoubleSerializer : KSerializer<Double?> {
    override val descriptor: SerialDescriptor = Double.serializer().descriptor

    override fun deserialize(decoder: Decoder): Double? = contentOrNull(decoder)?.toDoubleOrNull()

    override fun serialize(
        encoder: Encoder,
        value: Double?,
    ) = if (value == null) encoder.encodeNull() else encoder.encodeDouble(value)
}

private fun contentOrNull(decoder: Decoder): String? {
    val element = decoder.decodeSerializableValue(JsonElement.serializer())
    if (element !is JsonPrimitive || element === JsonNull || element.content == "null") return null
    return element.content
}

internal class SingleOrListSerializer<T : Any>(
    private val elementSerializer: KSerializer<T>,
) : KSerializer<List<T>> {
    private val listSerializer = ListSerializer(elementSerializer)

    override val descriptor: SerialDescriptor = listSerializer.descriptor

    override fun deserialize(decoder: Decoder): List<T> {
        val element = decoder.decodeSerializableValue(JsonElement.serializer())
        val candidate =
            when (element) {
                is JsonArray -> element
                is JsonObject -> JsonArray(listOf(element))
                is JsonNull -> JsonArray(emptyList())
                else -> throw kotlinx.serialization.SerializationException("expected an object or a list, got a primitive")
            }
        return GarminJson.json.decodeFromJsonElement(listSerializer, candidate)
    }

    override fun serialize(
        encoder: Encoder,
        value: List<T>,
    ) = encoder.encodeSerializableValue(listSerializer, value)
}

internal class UnwrapKeySerializer<T : Any>(
    private val key: String,
    private val inner: KSerializer<T>,
) : KSerializer<T> {
    override val descriptor: SerialDescriptor = inner.descriptor

    override fun deserialize(decoder: Decoder): T {
        val element = decoder.decodeSerializableValue(JsonElement.serializer())
        val candidate = if (element is JsonObject && element.containsKey(key)) element[key] ?: JsonNull else element
        return GarminJson.json.decodeFromJsonElement(inner, candidate)
    }

    override fun serialize(
        encoder: Encoder,
        value: T,
    ) = encoder.encodeSerializableValue(inner, value)
}

internal class NullTolerantMapSerializer<V>(
    valueSerializer: KSerializer<V>,
) : KSerializer<Map<String, V>> {
    private val mapSerializer = MapSerializer(String.serializer(), valueSerializer)

    override val descriptor: SerialDescriptor = mapSerializer.descriptor

    override fun deserialize(decoder: Decoder): Map<String, V> {
        val element = decoder.decodeSerializableValue(JsonElement.serializer())
        val candidate =
            if (element is JsonObject) {
                buildJsonObject { element.forEach { (k, v) -> if (v !is JsonNull) put(k, v) } }
            } else {
                element
            }
        return GarminJson.json.decodeFromJsonElement(mapSerializer, candidate)
    }

    override fun serialize(
        encoder: Encoder,
        value: Map<String, V>,
    ) = encoder.encodeSerializableValue(mapSerializer, value)
}

internal class NullTolerantListSerializer<T>(
    elementSerializer: KSerializer<T>,
) : KSerializer<List<T>> {
    private val listSerializer = ListSerializer(elementSerializer)

    override val descriptor: SerialDescriptor = listSerializer.descriptor

    override fun deserialize(decoder: Decoder): List<T> {
        val element = decoder.decodeSerializableValue(JsonElement.serializer())
        val candidate = if (element is JsonArray) JsonArray(element.filterNot { it is JsonNull }) else element
        return GarminJson.json.decodeFromJsonElement(listSerializer, candidate)
    }

    override fun serialize(
        encoder: Encoder,
        value: List<T>,
    ) = encoder.encodeSerializableValue(listSerializer, value)
}
