package app.margin.core.data.api.dto

import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

internal object GmtTimestamps {
    private val format: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss[.SSS]")

    fun parseToEpochMilli(gmtTimestamp: String): Long? =
        runCatching {
            LocalDateTime.parse(gmtTimestamp, format).toInstant(ZoneOffset.UTC).toEpochMilli()
        }.getOrNull()

    fun parseOr(
        gmtTimestamp: String?,
        fallbackEpochMilli: Long?,
    ): Long? {
        if (gmtTimestamp != null) {
            parseToEpochMilli(gmtTimestamp)?.let { return it }
        }
        return fallbackEpochMilli
    }
}
