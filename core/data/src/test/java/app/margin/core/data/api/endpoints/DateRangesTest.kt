package app.margin.core.data.api.endpoints

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class DateRangesTest {
    @Test
    fun `range within the limit stays a single chunk`() {
        val chunks = DateRanges.chunk(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-20"), limitDays = 31)
        assertEquals(listOf(LocalDate.parse("2026-11-01") to LocalDate.parse("2026-11-20")), chunks)
    }

    @Test
    fun `31-day limit chunks a 40-day sleep range`() {
        val chunks = DateRanges.chunk(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-11-10"), limitDays = 31)
        assertEquals(2, chunks.size)
        assertEquals(LocalDate.parse("2026-10-01") to LocalDate.parse("2026-10-31"), chunks[0])
        assertEquals(LocalDate.parse("2026-11-01") to LocalDate.parse("2026-11-10"), chunks[1])
    }

    @Test
    fun `28-day limit chunks a 40-day steps range`() {
        val chunks = DateRanges.chunk(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-11-10"), limitDays = 28)
        assertEquals(2, chunks.size)
        assertEquals(LocalDate.parse("2026-10-01") to LocalDate.parse("2026-10-28"), chunks[0])
        assertEquals(LocalDate.parse("2026-10-29") to LocalDate.parse("2026-11-10"), chunks[1])
    }

    @Test
    fun `exact multiple of the limit does not emit an empty chunk`() {
        val chunks = DateRanges.chunk(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-31"), limitDays = 31)
        assertEquals(1, chunks.size)
    }

    @Test
    fun `single day range is one chunk`() {
        val chunks = DateRanges.chunk(LocalDate.parse("2026-11-20"), LocalDate.parse("2026-11-20"), limitDays = 28)
        assertEquals(listOf(LocalDate.parse("2026-11-20") to LocalDate.parse("2026-11-20")), chunks)
    }
}
