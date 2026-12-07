package app.margin.core.data.test

import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.scoring.BaselineBuilder
import app.margin.core.domain.scoring.PartialDayDetector
import app.margin.core.domain.scoring.RecoveryScorer
import app.margin.core.domain.scoring.ScoreConfig
import app.margin.core.domain.scoring.StrainScorer
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

internal class PrivateDumpReplayTest {
    @Test
    fun `replay private dump through production scorers and write report`() {
        reportFile().delete()
        val dir = resolveDumpDir() ?: return
        val dump = ProbeDumpLoader(dir).load()
        assumeTrue(dump.days.isNotEmpty(), "private probe dump is empty")

        val clock = Clock.fixed(Instant.parse("2026-11-20T23:59:00Z"), ZoneOffset.UTC)
        val today =
            LocalDate(
                java.time.LocalDate
                    .now(clock)
                    .toEpochDay(),
            )
        val history = dump.days.map { (_, metrics) -> metrics to null }

        val rows = scoreDays(dump, history, today)
        val report = buildReport(dump, rows, history)
        writeReport(report)

        assertPlausibility(rows, dump.days, history)
        PrivateDumpReplayChecks.assertAll(dump.days, dump.heartRateZones)

        println("Replay: ${dump.days.size} days -> ${reportFile().absolutePath}")
    }

    private fun resolveDumpDir(): File? =
        when (val r = PrivateProbeDump.resolve()) {
            is Resolution.Found -> {
                r.dir
            }

            is Resolution.NotFound -> {
                assumeTrue(false, "no private probe dump at ${r.expected}")
                null
            }
        }

    private fun scoreDays(
        dump: ProbeDumpLoader.Dump,
        history: List<Pair<DayMetrics, Nothing?>>,
        today: LocalDate,
    ): List<ReplayRow> =
        dump.days.map { (epochDay, day) ->
            val baseline = BaselineBuilder.build(history, LocalDate(epochDay))
            val contributions = RecoveryScorer.contributions(day, baseline).sortedByDescending { it.weight }
            ReplayRow(
                offset = "D-${today.epochDay - epochDay}",
                partial = PartialDayDetector.isPartial(day),
                calibrating = baseline.isCalibrating,
                recovery = RecoveryScorer.score(day, baseline).value,
                strain = StrainScorer.score(day, dump.heartRateZones).value,
                topContributions = contributions.take(3).joinToString(", ") { "${it.name}=${it.score.toInt()}" },
            )
        }

    private fun componentStats(
        dump: ProbeDumpLoader.Dump,
        history: List<Pair<DayMetrics, Nothing?>>,
    ): Map<String, List<Double>> {
        val stats = mutableMapOf<String, MutableList<Double>>()
        dump.days.forEach { (epochDay, day) ->
            val baseline = BaselineBuilder.build(history, LocalDate(epochDay))
            RecoveryScorer.contributions(day, baseline).forEach { contribution ->
                stats.getOrPut(contribution.name) { mutableListOf() }.add(contribution.score)
            }
        }
        return stats
    }

    private fun componentStatsLines(stats: Map<String, List<Double>>): List<String> =
        stats
            .map { (name, scores) ->
                val sorted = scores.sorted()
                val median = sorted[sorted.size / 2]
                val atCeiling = scores.count { it >= 99.5 }
                val atFloor = scores.count { it <= 0.5 }
                val flag = if (atCeiling > scores.size * SATURATION_FLAG_RATIO) " SATURATED" else ""
                "$name: n=${scores.size} min=${"%d".format(sorted.first().toInt())} median=${"%d".format(median.toInt())}" +
                    " max=${"%d".format(sorted.last().toInt())} ceiling=$atCeiling/${scores.size} floor=$atFloor/${scores.size}$flag"
            }.sorted()

    private fun buildReport(
        dump: ProbeDumpLoader.Dump,
        rows: List<ReplayRow>,
        history: List<Pair<DayMetrics, Nothing?>>,
    ): String {
        val report = StringBuilder()
        report.appendLine(REPLAY_HEADER)
        rows.forEach { report.appendLine(it.format()) }
        report.appendLine()
        appendSection(report, COVERAGE_HEADER, coverageLines(dump))
        appendSection(report, SLEEP_NEED_HEADER, sleepNeedLines(dump))
        appendSection(report, STRAIN_HEADER, strainLines(dump) + PrivateDumpReplayChecks.strain21Lines(dump.days, dump.heartRateZones))
        appendSection(report, COMPONENTS_HEADER, componentStatsLines(componentStats(dump, history)))
        appendSection(report, SLEEP_PLANNER_HEADER, PrivateDumpReplayChecks.sleepPlannerLines(dump.days, dump.heartRateZones))
        appendSection(report, DERIVED_SIGNALS_HEADER, PrivateDumpReplayChecks.derivedSignalLines(dump.days))
        appendSection(report, COACHING_HEADER, PrivateDumpReplayChecks.coachingAndWeeklyLines(dump.days, dump.heartRateZones))
        appendSection(report, DATE_FALLBACK_HEADER, countLines(dump.dOffsetFallbackDays))
        appendSection(report, SKIPPED_HEADER, countLines(dump.skipped))
        appendSection(report, DECODE_FAILURES_HEADER, dump.failures.map { "${it.first}: ${it.second}" })
        return report.toString()
    }

    private fun appendSection(
        report: StringBuilder,
        header: String,
        lines: List<String>,
    ) {
        report.appendLine(header)
        if (lines.isEmpty()) {
            report.appendLine("  none")
        } else {
            lines.forEach { report.appendLine("  $it") }
        }
        report.appendLine()
    }

    private fun coverageLines(dump: ProbeDumpLoader.Dump): List<String> {
        val coverage = computeCoverage(dump.days)
        val lines = SCORER_INPUTS.map { input -> "$input: ${coverage[input] ?: 0}/${dump.days.size}" }
        val restingHr = restingHrBySource(dump.days)
        return lines + "resting_hr_by_source: dailyHeartRate=${restingHr.first}, other=${restingHr.second}"
    }

    private fun sleepNeedLines(dump: ProbeDumpLoader.Dump): List<String> {
        val needs = dump.days.mapNotNull { it.second.sleep?.sleepNeedSeconds }
        if (needs.isEmpty()) return listOf("no sleep need values")
        val sorted = needs.sorted()
        return listOf(
            "sleepNeed.actual seconds min=${sorted.first()} median=${sorted[sorted.size / 2]} max=${sorted.last()} n=${sorted.size}",
        )
    }

    private fun strainLines(dump: ProbeDumpLoader.Dump): List<String> {
        val zones = dump.heartRateZones
        if (dump.days.isEmpty() || zones == null) return listOf("no strain data")
        val scores = mutableListOf<Int>()
        val loads = mutableListOf<Double>()
        dump.days.forEach { (_, day) ->
            StrainScorer.score(day, zones).value?.let { scores.add(it) }
            StrainScorer.trimpLoad(day, zones)?.let { loads.add(it) }
        }
        if (scores.isEmpty() || loads.isEmpty()) return listOf("no strain data")
        val sortedScores = scores.sorted()
        val sortedLoads = loads.sorted()
        val atZero = scores.count { it <= 0 }
        val atCeiling = scores.count { it >= 100 }
        val scoreMin = sortedScores.first()
        val scoreMedian = sortedScores[sortedScores.size / 2]
        val scoreMax = sortedScores.last()
        val loadMin = "%.1f".format(sortedLoads.first())
        val loadMedian = "%.1f".format(sortedLoads[sortedLoads.size / 2])
        val loadMax = "%.1f".format(sortedLoads.last())
        return listOf(
            "strain score min=$scoreMin median=$scoreMedian max=$scoreMax n=${scores.size}",
            "trimp load min=$loadMin median=$loadMedian max=$loadMax n=${loads.size}",
            "at 0=$atZero/${scores.size} at 100=$atCeiling/${scores.size}",
        )
    }

    private fun countLines(counts: Map<String, Int>): List<String> = counts.map { (endpoint, count) -> "$endpoint: $count" }

    private fun restingHrBySource(days: List<Pair<Long, DayMetrics>>): Pair<Int, Int> {
        val fromDailyHeartRate = days.count { it.second.heartRate?.restingHeartRate != null }
        return fromDailyHeartRate to (days.size - fromDailyHeartRate)
    }

    private fun writeReport(text: String) {
        val out = reportFile()
        out.parentFile?.mkdirs()
        out.writeText(text)
    }

    private fun reportFile(): File = File("build/replay/replay.txt")

    private fun assertPlausibility(
        rows: List<ReplayRow>,
        days: List<Pair<Long, DayMetrics>>,
        history: List<Pair<DayMetrics, Nothing?>>,
    ) {
        assertScoresBounded(rows)
        assertDaysWithoutNightInputsNotScored(rows, days)
        assertCalibratingThreshold(days, history)
        assertRestingHrDirection(days, history)
        assertIdenticalInputStable(days, history)
    }

    private fun assertScoresBounded(rows: List<ReplayRow>) {
        rows.forEach { row ->
            if (row.recovery != null) {
                assertTrue(row.recovery in 0..100, "recovery score ${row.recovery} out of 0..100 on ${row.offset}")
            }
        }
    }

    private fun assertDaysWithoutNightInputsNotScored(
        rows: List<ReplayRow>,
        days: List<Pair<Long, DayMetrics>>,
    ) {
        rows.zip(days).forEach { (row, entry) ->
            if (!RecoveryScorer.hasNightInputs(entry.second)) {
                assertNull(row.recovery, "day ${row.offset} without night inputs was scored")
            }
        }
    }

    private fun assertCalibratingThreshold(
        days: List<Pair<Long, DayMetrics>>,
        history: List<Pair<DayMetrics, Nothing?>>,
    ) {
        days.forEach { (epochDay, _) ->
            val baseline = BaselineBuilder.build(history, LocalDate(epochDay))
            if (baseline.isCalibrating) {
                assertTrue(
                    baseline.nightCount < ScoreConfig.CALIBRATION_MIN_NIGHTS,
                    "calibrating flag set but night count ${baseline.nightCount} >= threshold",
                )
            }
        }
    }

    private fun assertRestingHrDirection(
        days: List<Pair<Long, DayMetrics>>,
        history: List<Pair<DayMetrics, Nothing?>>,
    ) {
        val withBaseline =
            days.mapNotNull { (_, day) ->
                val baseline = BaselineBuilder.build(history, LocalDate(day.calendarDate.epochDay))
                val rhr = day.heartRate?.restingHeartRate ?: return@mapNotNull null
                baseline.restingHrMean?.let { mean -> day to (rhr to mean) }
            }
        val above = withBaseline.filter { it.second.first > it.second.second }
        val below = withBaseline.filter { it.second.first < it.second.second }
        if (above.isEmpty() || below.isEmpty()) return
        val aboveAvg = averageContribution(above.map { it.first }, history, "resting_hr")
        val belowAvg = averageContribution(below.map { it.first }, history, "resting_hr")
        if (aboveAvg != null && belowAvg != null) {
            assertTrue(
                aboveAvg <= belowAvg,
                "resting HR above baseline should contribute no more than below (above=$aboveAvg, below=$belowAvg)",
            )
        }
    }

    private fun averageContribution(
        days: List<DayMetrics>,
        history: List<Pair<DayMetrics, Nothing?>>,
        name: String,
    ): Double? {
        val scores =
            days.mapNotNull { day ->
                val baseline = BaselineBuilder.build(history, LocalDate(day.calendarDate.epochDay))
                RecoveryScorer.contributions(day, baseline).firstOrNull { it.name == name }?.score
            }
        return if (scores.isNotEmpty()) scores.average() else null
    }

    private fun assertIdenticalInputStable(
        days: List<Pair<Long, DayMetrics>>,
        history: List<Pair<DayMetrics, Nothing?>>,
    ) {
        days.groupBy { it.second }.filter { it.value.size > 1 }.forEach { (_, dupes) ->
            val first = dupes.first()
            val firstScore = RecoveryScorer.score(first.second, BaselineBuilder.build(history, LocalDate(first.first)))
            dupes.drop(1).forEach { (epochDay, day) ->
                val score = RecoveryScorer.score(day, BaselineBuilder.build(history, LocalDate(epochDay)))
                assertEquals(firstScore, score, "identical input gave different output on $epochDay")
            }
        }
    }

    private fun computeCoverage(days: List<Pair<Long, DayMetrics>>): Map<String, Int> {
        val coverage = mutableMapOf<String, Int>()
        days.forEach { (_, day) ->
            coverage.increment("sleep", day.sleep != null)
            coverage.increment("hrv", day.hrv != null)
            coverage.increment("resting_hr", day.heartRate?.restingHeartRate != null)
            coverage.increment("hr_samples", day.heartRate?.samples?.isNotEmpty() == true)
            coverage.increment("body_battery", day.bodyBattery != null)
            coverage.increment("body_battery_at_wake", day.bodyBattery?.levelAtWake != null)
            coverage.increment(
                "sleep_composition",
                day.sleep?.deepSleepSeconds != null && day.sleep?.remSleepSeconds != null,
            )
            coverage.increment("sleep_respiration", day.sleep?.averageRespiration != null)
            coverage.increment("workouts", day.workouts.isNotEmpty())
            coverage.increment("steps", day.steps != null)
            coverage.increment("stress", day.averageStress != null)
            coverage.increment("hr_zones", day.heartRateZones != null)
        }
        return coverage
    }

    private fun MutableMap<String, Int>.increment(
        key: String,
        present: Boolean,
    ) {
        if (present) merge(key, 1, Int::plus)
    }

    private data class ReplayRow(
        val offset: String,
        val partial: Boolean,
        val calibrating: Boolean,
        val recovery: Int?,
        val strain: Int?,
        val topContributions: String,
    ) {
        fun format(): String =
            listOf(
                offset.padEnd(6),
                partial.toString().padEnd(8),
                calibrating.toString().padEnd(12),
                (recovery?.toString() ?: "-").padEnd(8),
                (strain?.toString() ?: "-").padEnd(8),
                topContributions,
            ).joinToString(" | ")
    }

    companion object {
        const val REPLAY_HEADER =
            "day    | partial | calibrating | recovery | strain   | top_contributions"
        const val COVERAGE_HEADER = "Input coverage (days with value / total days):"
        const val SKIPPED_HEADER = "Skipped files (per endpoint, no dates or values):"
        const val DECODE_FAILURES_HEADER = "Decode failures (file: path/kind reason, no values):"
        const val DATE_FALLBACK_HEADER = "Days using the D-offset date fallback (per endpoint):"
        const val SLEEP_NEED_HEADER = "Sleep need raw values (converted to seconds at the mapper boundary):"
        const val STRAIN_HEADER = "Strain (score and raw TRIMP load, statistics only, no dates or values per day):"
        const val COMPONENTS_HEADER = "Recovery components (n/min/median/max/ceiling/floor, SATURATED above 80% at ceiling):"
        const val SLEEP_PLANNER_HEADER = "Sleep planner & performance (aggregate stats only, no dates or clock times):"
        const val DERIVED_SIGNALS_HEADER = "Derived signals (counts only, no dates or raw values):"
        const val COACHING_HEADER = "Coaching & weekly review (anonymized aggregates):"
        const val SATURATION_FLAG_RATIO = 0.8
        val SCORER_INPUTS =
            listOf(
                "sleep",
                "hrv",
                "resting_hr",
                "hr_samples",
                "body_battery",
                "body_battery_at_wake",
                "sleep_composition",
                "sleep_respiration",
                "workouts",
                "steps",
                "stress",
                "hr_zones",
            )
    }
}
