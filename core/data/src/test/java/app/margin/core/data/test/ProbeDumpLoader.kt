package app.margin.core.data.test

import app.margin.core.data.api.DecodeOutcome
import app.margin.core.data.api.GarminJson
import app.margin.core.data.api.dto.BodyBatteryDailyReportDto
import app.margin.core.data.api.dto.DailyHeartRateDto
import app.margin.core.data.api.dto.HeartRateZonesDto
import app.margin.core.data.api.dto.HrvDailySummaryListDto
import app.margin.core.data.api.dto.HrvSummaryDto
import app.margin.core.data.api.dto.SingleOrListSerializer
import app.margin.core.data.api.dto.SleepSummaryDto
import app.margin.core.data.api.dto.StepsDailyStatDto
import app.margin.core.data.api.dto.StressDayDto
import app.margin.core.data.api.dto.SummarizedActivityDto
import app.margin.core.data.api.dto.UserDailySummaryDto
import app.margin.core.data.db.DayEntity
import app.margin.core.data.db.WorkoutEntity
import app.margin.core.data.db.ZoneFloorsEntity
import app.margin.core.data.repo.DayMapper
import app.margin.core.data.repo.EntityMapper
import app.margin.core.data.repo.WorkoutMapper
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HeartRateZones
import java.io.File
import java.time.ZoneId
import kotlinx.serialization.builtins.ListSerializer

class ProbeDumpLoader(
    private val directory: File,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val skipped = mutableMapOf<String, Int>()
    private val failures = mutableListOf<Pair<String, String>>()
    private val dOffsetFallbackDays = mutableMapOf<String, Int>()
    private var newestCalendarDate: java.time.LocalDate? = null

    fun load(): Dump {
        val rows = mutableMapOf<Long, DayEntity>()
        val workoutsByDay = mutableMapOf<Long, MutableList<WorkoutEntity>>()

        loadSleep(rows)
        loadHrv(rows)
        loadBodyBattery(rows)
        loadSteps(rows)
        loadStress(rows)
        loadPerDayHeartRate(rows)
        loadPerDayUserSummary(rows)
        loadPerDaySleep(rows)
        loadActivities(workoutsByDay)
        val zonesEntity = loadZones(rows.keys.maxOrNull())

        val days =
            rows
                .values
                .map { entity ->
                    val date = entity.dateEpochDay
                    val dayWorkouts = workoutsByDay[date].orEmpty()
                    val dayZones = zonesEntity?.takeIf { it.dateEpochDay == date }
                    date to EntityMapper.toDomain(entity, dayWorkouts, dayZones)
                }.sortedBy { it.first }

        val sharedZones = days.firstOrNull { it.second.heartRateZones != null }?.second?.heartRateZones
        return Dump(days, sharedZones, skipped.toMap(), failures.toList(), dOffsetFallbackDays.toMap())
    }

    private fun loadSleep(rows: MutableMap<Long, DayEntity>) {
        decodeList("sleep_range.json", SleepSummaryDto.serializer())?.forEach { summary ->
            val date = parseDate(summary.calendarDate) ?: return@forEach
            trackNewest(date)
            val existing = rows[date.toEpochDay()]
            rows[date.toEpochDay()] = DayMapper.sleepEntityFromDto(date, summary, existing)
        }
    }

    private fun loadHrv(rows: MutableMap<Long, DayEntity>) {
        decode("hrv_range.json", HrvDailySummaryListDto.serializer())?.hrvSummaries?.forEach { summary ->
            upsertHrv(rows, summary)
        }
        for (offset in 1..PER_DAY_MAX_OFFSET) {
            val summary = decodePerDayHrv(offset) ?: continue
            upsertHrv(rows, summary)
        }
    }

    private fun upsertHrv(
        rows: MutableMap<Long, DayEntity>,
        summary: HrvSummaryDto,
    ) {
        val date = parseDate(summary.calendarDate) ?: return
        trackNewest(date)
        val fields = DayMapper.hrvFieldsFromDto(summary)
        val existing = rows[date.toEpochDay()] ?: return
        rows[date.toEpochDay()] =
            existing.copy(
                hrvLastNightAvgMs = fields.lastNightAvg,
                hrvWeeklyAvgMs = fields.weeklyAvg,
                hrvBalancedLowMs = fields.balancedLow,
                hrvBalancedUpperMs = fields.balancedUpper,
                hrvStatus = fields.status,
            )
    }

    private fun loadBodyBattery(rows: MutableMap<Long, DayEntity>) {
        val reports =
            decodeList("body_battery_chk.json", BodyBatteryDailyReportDto.serializer())
                ?: decodeList("body_battery.json", BodyBatteryDailyReportDto.serializer())
                ?: return
        reports.forEach { report ->
            val date = parseDate(report.date) ?: return@forEach
            trackNewest(date)
            val existing = rows[date.toEpochDay()] ?: return@forEach
            val (series, atSleep) = DayMapper.bodyBatteryFieldsFromDto(report)
            rows[date.toEpochDay()] =
                existing.copy(
                    bodyBatterySeriesJson = series,
                    bodyBatteryDuringSleep = atSleep,
                )
        }
    }

    private fun loadSteps(rows: MutableMap<Long, DayEntity>) {
        decodeList("steps_range.json", StepsDailyStatDto.serializer())?.forEach { stat ->
            val date = parseDate(stat.calendarDate) ?: return@forEach
            trackNewest(date)
            upsertScalar(rows, date) { it.copy(steps = stat.totalSteps) }
        }
    }

    private fun loadStress(rows: MutableMap<Long, DayEntity>) {
        decodeList("stress_range.json", StressDayDto.serializer())?.forEach { day ->
            val date = parseDate(day.calendarDate) ?: return@forEach
            trackNewest(date)
            day.averageStressLevel?.let { level -> upsertScalar(rows, date) { it.copy(averageStress = level) } }
        }
    }

    private fun loadPerDayHeartRate(rows: MutableMap<Long, DayEntity>) {
        val heartRateByDate = mutableMapOf<java.time.LocalDate, DailyHeartRateDto>()
        (1..PER_DAY_MAX_OFFSET).forEach { offset ->
            val dto = decode("heart_rate_day__D-$offset.json", DailyHeartRateDto.serializer()) ?: return@forEach
            val date = resolveDayDate("heart_rate", dto.calendarDate, offset) ?: return@forEach
            heartRateByDate[date] = dto
        }
        decode("heart_rate_day.json", DailyHeartRateDto.serializer())?.let { dto ->
            dto.calendarDate?.let { parseDate(it) }?.let { date -> heartRateByDate[date] = dto }
        }
        heartRateByDate.forEach { (date, dto) ->
            val existing = rows[date.toEpochDay()] ?: DayEntity.blank(date.toEpochDay())
            val (resting, samples) = DayMapper.heartRateFieldsFromDto(dto)
            rows[date.toEpochDay()] = existing.copy(restingHeartRate = resting, hrSamplesJson = samples)
        }
    }

    private fun loadPerDayUserSummary(rows: MutableMap<Long, DayEntity>) {
        (1..PER_DAY_MAX_OFFSET).forEach { offset ->
            val dto =
                decode("daily_summary_day__D-$offset.json", UserDailySummaryDto.serializer())
                    ?: decode("usersummary_daily__D-$offset.json", UserDailySummaryDto.serializer())
                    ?: return@forEach
            val date = resolveDayDate("usersummary", dto.calendarDate, offset) ?: return@forEach
            applyUserSummary(rows, date, dto)
        }
        decode("daily_summary_day.json", UserDailySummaryDto.serializer())?.let { dto ->
            dto.calendarDate?.let { parseDate(it) }?.let { date -> applyUserSummary(rows, date, dto) }
        }
    }

    private fun applyUserSummary(
        rows: MutableMap<Long, DayEntity>,
        date: java.time.LocalDate,
        dto: UserDailySummaryDto,
    ) {
        val existing = rows[date.toEpochDay()] ?: DayEntity.blank(date.toEpochDay())
        rows[date.toEpochDay()] =
            existing.copy(
                bodyBatteryAtWake = dto.bodyBatteryAtWakeTime ?: existing.bodyBatteryAtWake,
                bodyBatteryDuringSleep = dto.bodyBatteryDuringSleep ?: existing.bodyBatteryDuringSleep,
                averageStress = dto.averageStressLevel ?: existing.averageStress,
                steps = dto.totalSteps ?: existing.steps,
                restingHeartRate = existing.restingHeartRate ?: dto.restingHeartRate,
            )
    }

    private fun loadPerDaySleep(rows: MutableMap<Long, DayEntity>) {
        (1..PER_DAY_MAX_OFFSET).forEach { offset ->
            val text = readText("sleep_day__D-$offset.json") ?: return@forEach
            val summary =
                when (val single = GarminJson.decode(SleepSummaryDto.serializer(), text)) {
                    is DecodeOutcome.Decoded -> {
                        single.value
                    }

                    else -> {
                        when (val list = GarminJson.decode(ListSerializer(SleepSummaryDto.serializer()), text)) {
                            is DecodeOutcome.Decoded -> list.value.firstOrNull() ?: return@forEach
                            else -> return@forEach
                        }
                    }
                }
            val date = resolveDayDate("sleep_day", summary.calendarDate, offset) ?: return@forEach
            val existing = rows[date.toEpochDay()]
            rows[date.toEpochDay()] = DayMapper.sleepEntityFromDto(date, summary, existing)
        }
    }

    private fun decodePerDayHrv(offset: Int): HrvSummaryDto? = decode("hrv_day__D-$offset.json", HrvSummaryDto.serializer())

    private fun loadActivities(workoutsByDay: MutableMap<Long, MutableList<WorkoutEntity>>) {
        decodeList("activities.json", SummarizedActivityDto.serializer())?.forEach { dto ->
            val entity = WorkoutMapper.workoutEntityFromDto(dto, zone) ?: return@forEach
            workoutsByDay.getOrPut(entity.dateEpochDay) { mutableListOf() }.add(entity)
        }
    }

    private fun loadZones(anchorEpochDay: Long?): ZoneFloorsEntity? {
        val dtos = decodeSingleOrList("hr_zones.json", HeartRateZonesDto.serializer()) ?: return null
        val anchor =
            java.time.LocalDate.ofEpochDay(
                anchorEpochDay ?: java.time.LocalDate
                    .now(zone)
                    .toEpochDay(),
            )
        return WorkoutMapper.zoneFloorsEntityFromDto(anchor, dtos)
    }

    private fun resolveDayDate(
        endpoint: String,
        calendarDate: String?,
        offset: Int,
    ): java.time.LocalDate? {
        parseDate(calendarDate)?.let {
            trackNewest(it)
            return it
        }
        val newest = newestCalendarDate ?: return null
        val fallback = newest.minusDays(offset.toLong())
        dOffsetFallbackDays.merge(endpoint, 1, Int::plus)
        return fallback
    }

    private fun trackNewest(date: java.time.LocalDate) {
        if (newestCalendarDate == null || date.isAfter(newestCalendarDate)) newestCalendarDate = date
    }

    private fun <T> decodeList(
        name: String,
        serializer: kotlinx.serialization.KSerializer<T>,
    ): List<T>? =
        when (val outcome = GarminJson.decode(ListSerializer(serializer), readText(name) ?: return null)) {
            is DecodeOutcome.Decoded -> {
                outcome.value
            }

            is DecodeOutcome.Missing -> {
                skip(name)
                null
            }

            is DecodeOutcome.Failed -> {
                skip(name)
                failures.add(name to outcome.reason)
                null
            }
        }

    private fun <T : Any> decodeSingleOrList(
        name: String,
        serializer: kotlinx.serialization.KSerializer<T>,
    ): List<T>? =
        when (
            val outcome =
                GarminJson.decode(
                    SingleOrListSerializer(serializer),
                    readText(name) ?: return null,
                )
        ) {
            is DecodeOutcome.Decoded -> {
                outcome.value
            }

            is DecodeOutcome.Missing -> {
                skip(name)
                null
            }

            is DecodeOutcome.Failed -> {
                skip(name)
                failures.add(name to outcome.reason)
                null
            }
        }

    private fun <T> decode(
        name: String,
        serializer: kotlinx.serialization.KSerializer<T>,
    ): T? =
        when (val outcome = GarminJson.decode(serializer, readText(name) ?: return null)) {
            is DecodeOutcome.Decoded -> {
                outcome.value
            }

            is DecodeOutcome.Missing -> {
                skip(name)
                null
            }

            is DecodeOutcome.Failed -> {
                skip(name)
                failures.add(name to outcome.reason)
                null
            }
        }

    private fun skip(endpoint: String) {
        skipped.merge(endpoint, 1, Int::plus)
    }

    private fun readText(name: String): String? {
        val file = File(directory, name)
        return if (file.isFile) file.readText() else null
    }

    private fun upsertScalar(
        rows: MutableMap<Long, DayEntity>,
        date: java.time.LocalDate,
        transform: (DayEntity) -> DayEntity,
    ) {
        val existing = rows[date.toEpochDay()] ?: DayEntity.blank(date.toEpochDay())
        rows[date.toEpochDay()] = transform(existing)
    }

    private fun parseDate(text: String?): java.time.LocalDate? = text?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }

    data class Dump(
        val days: List<Pair<Long, DayMetrics>>,
        val heartRateZones: HeartRateZones?,
        val skipped: Map<String, Int> = emptyMap(),
        val failures: List<Pair<String, String>> = emptyList(),
        val dOffsetFallbackDays: Map<String, Int> = emptyMap(),
    )

    companion object {
        const val PER_DAY_MAX_OFFSET = 30
    }
}
