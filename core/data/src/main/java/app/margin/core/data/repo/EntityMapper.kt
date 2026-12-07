package app.margin.core.data.repo

import app.margin.core.data.db.DayEntity
import app.margin.core.data.db.HabitEntryData
import app.margin.core.data.db.JournalEntity
import app.margin.core.data.db.WorkoutEntity
import app.margin.core.data.db.ZoneFloorsEntity
import app.margin.core.data.db.decodeHabitEntries
import app.margin.core.data.db.decodeIntList
import app.margin.core.data.db.decodeSamples
import app.margin.core.data.db.decodeScoreComponents
import app.margin.core.data.db.decodeZoneFloors
import app.margin.core.data.db.encodeHabitEntries
import app.margin.core.domain.model.ActivityWorkout
import app.margin.core.domain.model.BodyBatteryDay
import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.HabitEntry
import app.margin.core.domain.model.HeartRateDay
import app.margin.core.domain.model.HeartRateZones
import app.margin.core.domain.model.HrvNight
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.model.JournalHabit
import app.margin.core.domain.model.LocalDate
import app.margin.core.domain.model.SleepNight

internal object EntityMapper {
    fun toDomain(
        entity: DayEntity,
        workouts: List<WorkoutEntity>,
        zones: ZoneFloorsEntity?,
        includeSeries: Boolean = true,
    ): DayMetrics {
        val date = LocalDate(entity.dateEpochDay)
        return DayMetrics(
            calendarDate = date,
            sleep = entity.toSleepNight(date),
            hrv = entity.toHrvNight(date),
            heartRate = entity.toHeartRateDay(date, includeSeries),
            bodyBattery = entity.toBodyBatteryDay(date, includeSeries),
            workouts = workouts.map { it.toDomain() },
            heartRateZones = zones?.toDomain(),
            steps = entity.steps,
            averageStress = entity.averageStress,
        )
    }

    private fun DayEntity.toSleepNight(date: LocalDate): SleepNight? {
        if (sleepTotalSeconds == null && sleepDeepSeconds == null && sleepRemSeconds == null) return null
        return SleepNight(
            calendarDate = date,
            totalSleepSeconds = sleepTotalSeconds,
            deepSleepSeconds = sleepDeepSeconds,
            remSleepSeconds = sleepRemSeconds,
            lightSleepSeconds = sleepLightSeconds,
            awakeSleepSeconds = sleepAwakeSeconds,
            sleepNeedSeconds = sleepNeedSeconds,
            overallSleepScore = sleepOverallScore,
            sleepScoreComponents = decodeScoreComponents(sleepScoreComponentsJson),
            averageRespiration = sleepAvgRespiration,
            averageHeartRate = sleepAvgHeartRate,
            averageSleepStress = sleepAvgStress,
            awakeCount = sleepAwakeCount,
            sleepStartEpochMillis = sleepStartEpochMillis,
            sleepEndEpochMillis = sleepEndEpochMillis,
        )
    }

    private fun DayEntity.toHrvNight(date: LocalDate): HrvNight? {
        if (hrvLastNightAvgMs == null && hrvWeeklyAvgMs == null) return null
        return HrvNight(
            calendarDate = date,
            lastNightAvgMs = hrvLastNightAvgMs,
            weeklyAvgMs = hrvWeeklyAvgMs,
            baselineLowMs = null,
            baselineBalancedLowMs = hrvBalancedLowMs,
            baselineBalancedUpperMs = hrvBalancedUpperMs,
            baselineHighMs = null,
            status = hrvStatus,
        )
    }

    private fun DayEntity.toHeartRateDay(
        date: LocalDate,
        includeSeries: Boolean,
    ): HeartRateDay? {
        if (restingHeartRate == null && hrSamplesJson == null) return null
        val samples =
            if (includeSeries) {
                decodeSamples(hrSamplesJson).map {
                    HeartRateDay.TimedHeartRate(it.timestampMillis, it.value)
                }
            } else {
                emptyList()
            }
        return HeartRateDay(date, restingHeartRate, samples)
    }

    private fun DayEntity.toBodyBatteryDay(
        date: LocalDate,
        includeSeries: Boolean,
    ): BodyBatteryDay? {
        if (bodyBatterySeriesJson == null && bodyBatteryAtWake == null && bodyBatteryDuringSleep == null) return null
        val series =
            if (includeSeries) {
                decodeSamples(bodyBatterySeriesJson).map {
                    BodyBatteryDay.TimedLevel(it.timestampMillis, it.value)
                }
            } else {
                emptyList()
            }
        return BodyBatteryDay(date, bodyBatteryAtWake, bodyBatteryDuringSleep, series)
    }

    private fun WorkoutEntity.toDomain(): ActivityWorkout =
        ActivityWorkout(
            activityId = activityId,
            calendarDate = LocalDate(dateEpochDay),
            name = name,
            beginTimestampMillis = beginTimestampMillis,
            durationSeconds = durationSeconds,
            elapsedDurationSeconds = elapsedDurationSeconds,
            secondsInZone = decodeIntList(zoneSecondsJson),
            activityTrainingLoad = trainingLoad,
            aerobicTrainingEffect = aerobicTrainingEffect,
            anaerobicTrainingEffect = anaerobicTrainingEffect,
            bodyBatteryDrain = bodyBatteryDrain,
        )

    private fun ZoneFloorsEntity.toDomain(): HeartRateZones =
        HeartRateZones(
            calendarDate = LocalDate(dateEpochDay),
            zoneFloors = decodeZoneFloors(floorsJson),
            maxHeartRate = maxHeartRate,
            restingHeartRate = restingHeartRate,
        )

    fun journalEntityFromDomain(entry: JournalDay): JournalEntity =
        JournalEntity(
            dateEpochDay = entry.calendarDate.epochDay,
            habitsJson =
                encodeHabitEntries(
                    entry.entries
                        .map { (habit, value) ->
                            habit.name to HabitEntryData(value.logged, value.quantity)
                        }.toMap(),
                ),
            morningRating = entry.morningRating,
        )

    fun journalDayFromEntity(entity: JournalEntity?): JournalDay? {
        if (entity == null) return null
        val data = decodeHabitEntries(entity.habitsJson)
        val entries =
            data
                .mapNotNull { (key, value) ->
                    val habit = runCatching { JournalHabit.valueOf(key) }.getOrNull() ?: return@mapNotNull null
                    habit to HabitEntry(value.logged, value.quantity)
                }.toMap()
        return JournalDay(LocalDate(entity.dateEpochDay), entries, entity.morningRating)
    }
}
