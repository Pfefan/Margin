package app.margin.app.notifications

import com.google.common.truth.Truth.assertThat
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Test

class NotificationScheduleTest {
    private val zone = ZoneId.of("UTC")

    @Test
    fun `schedules same evening when reminder time is still ahead`() {
        val now = ZonedDateTime.of(2026, 12, 23, 20, 0, 0, 0, zone)
        // Bedtime 22:30 with 30m lead -> 22:00 (2 hours away).
        val delay =
            NotificationCoordinator.computeNextReminderDelayMillis(
                now = now,
                bedtimeMinutesOfDay = 22 * 60 + 30,
                leadMinutes = 30,
            )
        assertThat(delay).isEqualTo(2L * 60L * 60L * 1000L)
    }

    @Test
    fun `rolls over to next day when reminder time already passed`() {
        val now = ZonedDateTime.of(2026, 12, 23, 22, 15, 0, 0, zone)
        // Bedtime 22:30 with 30m lead -> 22:00 tomorrow (23h 45m away).
        val delay =
            NotificationCoordinator.computeNextReminderDelayMillis(
                now = now,
                bedtimeMinutesOfDay = 22 * 60 + 30,
                leadMinutes = 30,
            )
        assertThat(delay).isEqualTo((23L * 60L + 45L) * 60L * 1000L)
    }

    @Test
    fun `wraps lead time across midnight cleanly`() {
        val now = ZonedDateTime.of(2026, 12, 23, 22, 45, 0, 0, zone)
        // Bedtime 00:15 with 30m lead -> 23:45 same evening (1 hour away).
        val delay =
            NotificationCoordinator.computeNextReminderDelayMillis(
                now = now,
                bedtimeMinutesOfDay = 15,
                leadMinutes = 30,
            )
        assertThat(delay).isEqualTo(60L * 60L * 1000L)
    }

    @Test
    fun `respects minimumDelayMillis guard after firing`() {
        val now = ZonedDateTime.of(2026, 12, 23, 21, 59, 0, 0, zone)
        val delay =
            NotificationCoordinator.computeNextReminderDelayMillis(
                now = now,
                bedtimeMinutesOfDay = 22 * 60 + 30,
                leadMinutes = 30,
                minimumDelayMillis = 60L * 60L * 1000L,
            )
        // Skips 22:00 (only 1 min away) and schedules 22:00 tomorrow (24h 1m away).
        assertThat(delay).isEqualTo((24L * 60L + 1L) * 60L * 1000L)
    }
}
