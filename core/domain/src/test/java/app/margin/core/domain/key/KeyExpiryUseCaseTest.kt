package app.margin.core.domain.key

import app.margin.core.domain.model.LocalDate
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class KeyExpiryUseCaseTest {
    private fun useCaseAt(
        epochMilli: Long,
        zone: String = "UTC",
    ): KeyExpiryUseCase =
        KeyExpiryUseCase(
            Clock.fixed(Instant.ofEpochMilli(epochMilli), ZoneId.of(zone)),
        )

    @Test
    fun `null expiry yields empty state`() {
        val state = useCaseAt(0L).state(null)
        assertNull(state.expiryDate)
        assertNull(state.daysRemaining)
        assertFalse(state.expired)
    }

    @Test
    fun `expiry today yields zero days and not expired`() {
        val clock = useCaseAt(0L)
        val today =
            LocalDate(
                java.time.LocalDate
                    .of(1970, 1, 1)
                    .toEpochDay(),
            )
        val state = clock.state(today)
        assertEquals(0L, state.daysRemaining)
        assertFalse(state.expired)
    }

    @Test
    fun `expiry in ten days yields ten`() {
        val useCase = useCaseAt(0L)
        val expiry =
            LocalDate(
                java.time.LocalDate
                    .of(1970, 1, 11)
                    .toEpochDay(),
            )
        assertEquals(10L, useCase.state(expiry).daysRemaining)
    }

    @Test
    fun `expiry yesterday yields expired`() {
        val useCase = useCaseAt(0L)
        val expiry =
            LocalDate(
                java.time.LocalDate
                    .of(1969, 12, 31)
                    .toEpochDay(),
            )
        val state = useCase.state(expiry)
        assertEquals(-1L, state.daysRemaining)
        assertTrue(state.expired)
    }

    @Test
    fun `midnight boundary counts full day`() {
        val useCase =
            KeyExpiryUseCase(
                Clock.fixed(
                    Instant.parse("2026-11-21T00:00:00Z"),
                    ZoneId.of("UTC"),
                ),
            )
        val expiry =
            LocalDate(
                java.time.LocalDate
                    .of(2026, 11, 22)
                    .toEpochDay(),
            )
        assertEquals(1L, useCase.state(expiry).daysRemaining)
    }
}
