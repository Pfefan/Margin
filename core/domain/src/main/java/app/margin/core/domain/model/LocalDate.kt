package app.margin.core.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class LocalDate(
    val epochDay: Long,
) {
    operator fun plus(days: Long): LocalDate = LocalDate(epochDay + days)

    operator fun minus(days: Long): LocalDate = LocalDate(epochDay - days)

    operator fun plus(days: Int): LocalDate = LocalDate(epochDay + days)

    operator fun minus(days: Int): LocalDate = LocalDate(epochDay - days)

    fun isBefore(other: LocalDate): Boolean = epochDay < other.epochDay

    fun isAfter(other: LocalDate): Boolean = epochDay > other.epochDay

    companion object {
        val NONE = LocalDate(Long.MIN_VALUE)
    }
}
