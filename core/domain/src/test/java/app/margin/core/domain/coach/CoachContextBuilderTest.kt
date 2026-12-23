package app.margin.core.domain.coach

import kotlin.test.Test
import kotlin.test.assertTrue

class CoachContextBuilderTest {
    @Test
    fun `builds grounded English system instruction with drivers, sleep, strain, and correlations`() {
        val prompt =
            CoachContextBuilder.buildSystemInstruction(
                CoachContextInput(
                    dateLabel = "2026-12-23",
                    languageCode = "en",
                    recoveryPercent = 50,
                    drivers =
                        listOf(
                            CoachDriverFact("HRV", 42, "48 ms", "62 ms"),
                            CoachDriverFact("Resting HR", 55, "58 bpm", "54 bpm"),
                        ),
                    sleepHours = 7.4,
                    sleepNeedHours = 8.0,
                    sleepPerformancePercent = 92,
                    sleepDebtMinutes = 40,
                    recommendedBedtime = "22:30",
                    strain21 = 4.2,
                    optimalStrainLow = 10.0,
                    optimalStrainHigh = 14.0,
                    hrvMs = 48,
                    rhrBpm = 58,
                    bodyBatteryAtWake = 74,
                    workouts = listOf("Easy Run (35m, strain 8.1)"),
                    recent7DayRecoveryAvg = 64,
                    habitCorrelations = listOf("alcohol: recovery 11 pts lower when logged (n=22)"),
                    journalNote = "Late dinner",
                ),
            )

        assertTrue(prompt.contains("natural English"))
        assertTrue(prompt.contains("Recovery: 50% (Yellow)"))
        assertTrue(prompt.contains("7-day avg recovery: 64%"))
        assertTrue(prompt.contains("Sleep: 7.4h, need 8.0h, 92% perf, 40m 4d debt, target bedtime 22:30"))
        assertTrue(prompt.contains("Strain: 4.2 / 21, optimal 10.0-14.0"))
        assertTrue(prompt.contains("HRV (48 ms vs 62 ms, score 42)"))
        assertTrue(prompt.contains("Easy Run (35m, strain 8.1)"))
        assertTrue(prompt.contains("Late dinner"))
    }

    @Test
    fun `switches language directive to German when languageCode is de`() {
        val prompt =
            CoachContextBuilder.buildSystemInstruction(
                CoachContextInput(
                    dateLabel = "2026-12-23",
                    languageCode = "de",
                ),
            )

        assertTrue(prompt.contains("natural German"))
        assertTrue(prompt.contains("No biometric metrics synced yet"))
    }
}
