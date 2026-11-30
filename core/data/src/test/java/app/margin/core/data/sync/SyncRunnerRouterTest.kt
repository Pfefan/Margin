package app.margin.core.data.sync

import app.margin.core.data.db.DayStatsDao
import app.margin.core.data.repo.SyncReport
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class SyncRunnerRouterTest {
    private val today = LocalDate.parse("2026-11-22")
    private val zone = ZoneId.of("UTC")

    private class CountingRunner : SyncRunner {
        var runs = 0

        override suspend fun run(
            today: LocalDate,
            zone: ZoneId,
        ): SyncOutcome {
            runs++
            return SyncOutcome.Completed(partial = false, report = SyncReport.EMPTY)
        }
    }

    private class StubDayStatsDao(
        private val count: Int,
    ) : DayStatsDao {
        override suspend fun dayCount(): Int = count

        override suspend fun earliestDay(): Long? = null

        override suspend fun latestDay(): Long? = null

        override fun dayCountFlow(): Flow<Int> = throw UnsupportedOperationException()

        override fun earliestDayFlow(): Flow<Long?> = throw UnsupportedOperationException()

        override fun latestDayFlow(): Flow<Long?> = throw UnsupportedOperationException()
    }

    private fun router(
        storedDays: Int,
        standard: CountingRunner,
        history: CountingRunner,
    ): SyncRunnerRouter =
        SyncRunnerRouter(
            standard = standard,
            history = history,
            dayStatsDao = StubDayStatsDao(storedDays),
        )

    @Test
    fun `routes to history backfill when fewer than seven days stored`() =
        runTest {
            val standard = CountingRunner()
            val history = CountingRunner()
            router(storedDays = 6, standard = standard, history = history).run(today, zone)
            assertEquals(0, standard.runs)
            assertEquals(1, history.runs)
        }

    @Test
    fun `routes to standard sync when seven or more days stored`() =
        runTest {
            val standard = CountingRunner()
            val history = CountingRunner()
            router(storedDays = 7, standard = standard, history = history).run(today, zone)
            assertEquals(1, standard.runs)
            assertEquals(0, history.runs)
        }

    @Test
    fun `history mode forces backfill even with enough days stored`() =
        runTest {
            val standard = CountingRunner()
            val history = CountingRunner()
            router(storedDays = 30, standard = standard, history = history).runForMode(SyncMode.HISTORY, today, zone)
            assertEquals(0, standard.runs)
            assertEquals(1, history.runs)
        }

    @Test
    fun `standard mode uses the four day window runner`() =
        runTest {
            val standard = CountingRunner()
            val history = CountingRunner()
            router(storedDays = 30, standard = standard, history = history).runForMode(SyncMode.STANDARD, today, zone)
            assertEquals(1, standard.runs)
            assertEquals(0, history.runs)
        }
}
