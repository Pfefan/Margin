package app.margin.core.data.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

internal object GarminJson {
    val json: Json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    fun <T> decode(
        serializer: KSerializer<T>,
        text: String,
    ): DecodeOutcome<T> {
        if (text.isBlank()) return DecodeOutcome.Missing
        val trimmed = text.trim()
        if (trimmed == "null") return DecodeOutcome.Missing
        return try {
            DecodeOutcome.Decoded(json.decodeFromString(serializer, text))
        } catch (e: Exception) {
            DecodeOutcome.Failed(safeReason(e))
        }
    }

    fun safeReason(e: Exception): String {
        val message = e.message ?: return e::class.simpleName ?: "decode error"
        val cut = message.indexOf("JSON input")
        val head = if (cut >= 0) message.substring(0, cut) else message
        val cleaned =
            head
                .substringBefore(" at path: ")
                .replace('\n', ' ')
                .trim()
        return cleaned.ifEmpty { e::class.simpleName ?: "decode error" }
    }
}

internal sealed interface DecodeOutcome<out T> {
    data class Decoded<T>(
        val value: T,
    ) : DecodeOutcome<T>

    data object Missing : DecodeOutcome<Nothing>

    data class Failed(
        val reason: String,
    ) : DecodeOutcome<Nothing>
}
