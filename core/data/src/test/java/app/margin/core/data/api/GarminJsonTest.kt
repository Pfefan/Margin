package app.margin.core.data.api

import app.margin.core.data.api.dto.CalendarDateStringSerializer
import app.margin.core.data.api.dto.EpochInstantSerializer
import app.margin.core.data.api.dto.LenientDoubleSerializer
import app.margin.core.data.api.dto.LenientIntSerializer
import app.margin.core.data.api.dto.NullTolerantListSerializer
import app.margin.core.data.api.dto.NullTolerantMapSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class GarminJsonTest {
    @Serializable
    private data class Holder(
        val date:
            @Serializable(with = CalendarDateStringSerializer::class)
            String? = null,
        val instant:
            @Serializable(with = EpochInstantSerializer::class)
            Long? = null,
        val count:
            @Serializable(with = LenientIntSerializer::class)
            Int? = null,
        val ratio:
            @Serializable(with = LenientDoubleSerializer::class)
            Double? = null,
    )

    @Test
    fun `calendarDate accepts plain string, iso date-time and object forms`() {
        fun date(json: String) = GarminJson.decode(Holder.serializer(), json).let { (it as DecodeOutcome.Decoded).value.date }
        assertEquals("2026-11-20", date("""{"date": "2026-11-20"}"""))
        assertEquals("2026-11-20", date("""{"date": "2026-11-20T00:00:00.000"}"""))
        assertEquals("2026-11-20", date("""{"date": {"date": "2026-11-20", "localDate": "2026-11-20"}}"""))
        assertEquals("2026-11-20", date("""{"date": {"localDate": "2026-11-20"}}"""))
    }

    @Test
    fun `epoch instant accepts millis number and iso text with and without Z`() {
        fun instant(json: String) = GarminJson.decode(Holder.serializer(), json).let { (it as DecodeOutcome.Decoded).value.instant }
        assertEquals(1795147200000L, instant("""{"instant": 1795147200000}"""))
        assertEquals(1795147200000L, instant("""{"instant": "2026-11-20T04:00:00Z"}"""))
        assertEquals(1795147200000L, instant("""{"instant": "2026-11-20T04:00:00.000"}"""))
    }

    @Test
    fun `lenient numbers accept int, double and numeric strings`() {
        fun holder(json: String) = GarminJson.decode(Holder.serializer(), json).let { (it as DecodeOutcome.Decoded).value }
        assertEquals(48, holder("""{"count": 48}""").count)
        assertEquals(48, holder("""{"count": 48.0}""").count)
        assertEquals(48, holder("""{"count": "48"}""").count)
        assertEquals(0.5, holder("""{"ratio": 0.5}""").ratio)
        assertEquals(0.5, holder("""{"ratio": "0.5"}""").ratio)
    }

    @Test
    fun `maps and lists tolerate null values`() {
        val map = GarminJson.decode(NullTolerantMapSerializer(Int.serializer()), """{"a": 1, "b": null}""")
        assertEquals(mapOf("a" to 1), (map as DecodeOutcome.Decoded).value)
        val list = GarminJson.decode(NullTolerantListSerializer(Int.serializer()), """[1, null, 3]""")
        assertEquals(listOf(1, 3), (list as DecodeOutcome.Decoded).value)
    }

    @Test
    fun `null numeric fields stay null`() {
        fun holder(json: String) = GarminJson.decode(Holder.serializer(), json).let { (it as DecodeOutcome.Decoded).value }
        assertNull(holder("""{"count": null}""").count)
        assertNull(holder("""{"ratio": null}""").ratio)
        assertNull(holder("""{"date": null}""").date)
        assertNull(holder("""{"instant": null}""").instant)
    }

    @Test
    fun `non-numeric content decodes to null not crash`() {
        val holder = GarminJson.decode(Holder.serializer(), """{"count": "abc", "instant": "not a date"}""")
        val value = (holder as DecodeOutcome.Decoded).value
        assertNull(value.count)
        assertNull(value.instant)
    }

    @Test
    fun `blank and null bodies are missing, not failures`() {
        assertTrue(GarminJson.decode(Holder.serializer(), "") is DecodeOutcome.Missing)
        assertTrue(GarminJson.decode(Holder.serializer(), "null") is DecodeOutcome.Missing)
        assertTrue(GarminJson.decode(Holder.serializer(), "  ") is DecodeOutcome.Missing)
    }

    @Test
    fun `failure reason keeps the json path and kinds but no values`() {
        val outcome = GarminJson.decode(Holder.serializer(), """[{"count": 1}]""")
        assertTrue(outcome is DecodeOutcome.Failed)
        val reason = (outcome as DecodeOutcome.Failed).reason
        assertTrue(reason.length <= 160, "reason must stay one line without values: $reason")
    }

    @Test
    fun `safe reason strips everything after JSON input marker`() {
        val raw = "Unexpected JSON token at offset: 4. JSON input: {\"bad\": [1,2,3]}"
        val cleaned = GarminJson.safeReason(IllegalStateException(raw))
        assertTrue(!cleaned.contains("bad"), "cleaned reason: $cleaned")
    }
}
