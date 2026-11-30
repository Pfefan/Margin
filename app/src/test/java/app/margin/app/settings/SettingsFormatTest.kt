package app.margin.app.settings

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class SettingsFormatTest {
    private val first = LocalDate.of(2026, 11, 1)
    private val last = LocalDate.of(2026, 11, 22)
    private val original = Locale.getDefault()

    @Test
    fun `formatRange uses the device locale medium date style`() {
        Locale.setDefault(Locale.ENGLISH)
        try {
            val text = formatRange(first, last)
            assertEquals("Nov 1, 2026 – Nov 22, 2026", text)
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `formatRange renders German month names in German locale`() {
        Locale.setDefault(Locale.GERMANY)
        try {
            val text = formatRange(first, last)
            assertEquals("01.11.2026 – 22.11.2026", text)
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `formatMillis renders in the device locale and default zone`() {
        Locale.setDefault(Locale.GERMANY)
        try {
            val millis = Instant.parse("2026-11-22T08:14:32Z").toEpochMilli()
            val text = formatMillis(millis)
            val expected =
                DateTimeFormatter
                    .ofLocalizedDateTime(FormatStyle.MEDIUM)
                    .withZone(ZoneId.systemDefault())
                    .format(Instant.ofEpochMilli(millis))
            assertEquals(expected, text)
        } finally {
            Locale.setDefault(original)
        }
    }
}
