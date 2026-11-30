package app.margin.core.data.api.endpoints

import java.time.LocalDate

internal object DateRanges {
    fun chunk(
        start: LocalDate,
        end: LocalDate,
        limitDays: Int,
    ): List<Pair<LocalDate, LocalDate>> {
        val chunks = mutableListOf<Pair<LocalDate, LocalDate>>()
        var chunkStart = start
        while (!chunkStart.isAfter(end)) {
            val chunkEnd =
                chunkStart.plusDays((limitDays - 1).toLong()).let {
                    if (it.isAfter(end)) end else it
                }
            chunks.add(chunkStart to chunkEnd)
            chunkStart = chunkEnd.plusDays(1)
        }
        return chunks
    }
}
