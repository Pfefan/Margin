package app.margin.core.data.api.dto

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

internal class GmtTimestampsTest {
    @Test
    fun `epoch instant without millis parses as UTC`() {
        val epoch = GmtTimestamps.parseToEpochMilli("2026-11-21T06:30:00")
        assertEquals(Instant.parse("2026-11-21T06:30:00Z").toEpochMilli(), epoch)
    }

    @Test
    fun `epoch instant with millis parses as UTC`() {
        val epoch = GmtTimestamps.parseToEpochMilli("2026-11-21T06:30:00.031")
        assertEquals(Instant.parse("2026-11-21T06:30:00.031Z").toEpochMilli(), epoch)
    }

    @Test
    fun `garbage yields null`() {
        assertNull(GmtTimestamps.parseToEpochMilli("not-a-timestamp"))
    }

    @Test
    fun `gmt string wins over epoch fallback`() {
        val gmt = GmtTimestamps.parseOr("2026-11-21T00:00:00", 999L)
        assertEquals(Instant.parse("2026-11-21T00:00:00Z").toEpochMilli(), gmt)
    }

    @Test
    fun `epoch fallback used when gmt string is null`() {
        assertEquals(999L, GmtTimestamps.parseOr(null, 999L))
    }

    @Test
    fun `utc midnight boundary maps to the same local date in UTC`() {
        val epoch = GmtTimestamps.parseToEpochMilli("2026-11-21T00:00:00") ?: 0L
        val localDate = Instant.ofEpochMilli(epoch).atZone(ZoneId.of("UTC")).toLocalDate()
        assertEquals(LocalDate.of(2026, 11, 21), localDate)
    }

    @Test
    fun `23_59_59 boundary stays on the same day`() {
        val epoch = GmtTimestamps.parseToEpochMilli("2026-11-21T23:59:59") ?: 0L
        val localDate = Instant.ofEpochMilli(epoch).atZone(ZoneId.of("UTC")).toLocalDate()
        assertEquals(LocalDate.of(2026, 11, 21), localDate)
    }
}
