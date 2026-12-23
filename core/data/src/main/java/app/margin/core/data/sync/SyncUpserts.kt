package app.margin.core.data.sync

import app.margin.core.data.api.dto.BodyBatteryDailyReportDto
import app.margin.core.data.api.dto.DailyHeartRateDto
import app.margin.core.data.api.dto.HrvSummaryDto
import app.margin.core.data.api.dto.SleepSummaryDto
import app.margin.core.data.api.dto.SummarizedActivityDto
import app.margin.core.data.api.dto.UserDailySummaryDto
import app.margin.core.data.api.dto.UserDailySummaryV2Dto
import app.margin.core.data.db.DayDao
import app.margin.core.data.db.DayEntity
import app.margin.core.data.repo.DayMapper
import app.margin.core.data.repo.WorkoutMapper
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class SyncUpserts
    @Inject
    constructor(
        private val dayDao: DayDao,
    ) {
        enum class RestingHeartRateSource {
            NONE,
            HEART_RATE_DAY,
            V2_SUMMARY,
        }

        suspend fun sleep(
            date: LocalDate,
            dto: SleepSummaryDto,
        ) {
            val existing = dayDao.day(date.toEpochDay())
            dayDao.upsertDay(DayMapper.sleepEntityFromDto(date, dto, existing))
        }

        suspend fun hrv(
            date: LocalDate,
            summary: HrvSummaryDto,
        ) {
            val fields = DayMapper.hrvFieldsFromDto(summary)
            if (fields.lastNightAvg == null && fields.weeklyAvg == null) return
            val existing = dayDao.day(date.toEpochDay()) ?: DayEntity.blank(date.toEpochDay())
            dayDao.upsertDay(
                existing.copy(
                    hrvLastNightAvgMs = fields.lastNightAvg,
                    hrvWeeklyAvgMs = fields.weeklyAvg,
                    hrvBalancedLowMs = fields.balancedLow,
                    hrvBalancedUpperMs = fields.balancedUpper,
                    hrvStatus = fields.status,
                ),
            )
        }

        suspend fun bodyBattery(
            date: LocalDate,
            report: BodyBatteryDailyReportDto,
        ) {
            val fields = DayMapper.bodyBatteryDetailsFromDto(report)
            if (fields.seriesJson == null && fields.levelAtSleep == null) return
            val existing = dayDao.day(date.toEpochDay()) ?: DayEntity.blank(date.toEpochDay())
            dayDao.upsertDay(
                existing.copy(
                    bodyBatterySeriesJson = fields.seriesJson ?: existing.bodyBatterySeriesJson,
                    bodyBatteryDuringSleep = fields.levelAtSleep ?: existing.bodyBatteryDuringSleep,
                    bodyBatterySampleCount =
                        if (fields.seriesJson != null) fields.sampleCount else existing.bodyBatterySampleCount,
                ),
            )
        }

        suspend fun heartRate(
            date: LocalDate,
            dto: DailyHeartRateDto,
        ): Boolean {
            val fields = DayMapper.heartRateDetailsFromDto(dto)
            if (fields.restingHeartRate == null && fields.samplesJson == null) return false
            val epochDay = date.toEpochDay()
            val existing = dayDao.day(epochDay) ?: DayEntity.blank(epochDay)
            val resolvedResting = fields.restingHeartRate ?: existing.restingHeartRate
            val computedTrimp = resolveTrimpLoad(epochDay, fields, existing, resolvedResting)
            dayDao.upsertDay(
                existing.copy(
                    restingHeartRate = resolvedResting,
                    hrSamplesJson = fields.samplesJson ?: existing.hrSamplesJson,
                    hrSampleCount = if (fields.samplesJson != null) fields.sampleCount else existing.hrSampleCount,
                    trimpLoad = computedTrimp,
                ),
            )
            return fields.restingHeartRate != null
        }

        private suspend fun resolveTrimpLoad(
            epochDay: Long,
            fields: DayMapper.HeartRateFields,
            existing: DayEntity,
            resolvedResting: Int?,
        ): Double? {
            if (fields.samplesJson == null || fields.bpmValues.isEmpty()) {
                return if (resolvedResting != existing.restingHeartRate) null else existing.trimpLoad
            }
            val zones = dayDao.zoneFloors(epochDay) ?: dayDao.latestZoneFloors() ?: return null
            val resting = resolvedResting ?: zones.restingHeartRate ?: return null
            val maxHr = zones.maxHeartRate ?: return null
            return app.margin.core.domain.scoring.StrainScorer.trimpLoadFromBpm(
                beatsPerMinute = fields.bpmValues.asSequence(),
                restingHeartRate = resting,
                maxHeartRate = maxHr,
            )
        }

        suspend fun userSummary(
            date: LocalDate,
            dto: UserDailySummaryDto,
        ) {
            if (!dto.hasSummaryData()) return
            upsertDay(date) { existing ->
                val resolvedResting = existing.restingHeartRate ?: dto.restingHeartRate
                val trimpLoad =
                    if (resolvedResting != existing.restingHeartRate) null else existing.trimpLoad
                existing.copy(
                    bodyBatteryAtWake = dto.bodyBatteryAtWakeTime ?: existing.bodyBatteryAtWake,
                    bodyBatteryDuringSleep = dto.bodyBatteryDuringSleep ?: existing.bodyBatteryDuringSleep,
                    averageStress = dto.averageStressLevel ?: existing.averageStress,
                    steps = dto.totalSteps ?: existing.steps,
                    restingHeartRate = resolvedResting,
                    trimpLoad = trimpLoad,
                )
            }
        }

        suspend fun dailySummaryV2(
            date: LocalDate,
            dto: UserDailySummaryV2Dto,
        ): RestingHeartRateSource {
            val v2Resting = dto.heartRate?.restingValue
            val v2Stress = dto.stress?.avgLevel
            val existing = dayDao.day(date.toEpochDay())
            if (existing == null && v2Resting == null && v2Stress == null) return RestingHeartRateSource.NONE

            val row = existing ?: DayEntity.blank(date.toEpochDay())
            val (resting, source) = resolveRestingHr(row.restingHeartRate, v2Resting)
            val trimpLoad = if (resting != row.restingHeartRate) null else row.trimpLoad
            dayDao.upsertDay(
                row.copy(
                    restingHeartRate = resting,
                    averageStress = v2Stress ?: row.averageStress,
                    trimpLoad = trimpLoad,
                ),
            )
            return source
        }

        private fun UserDailySummaryDto.hasSummaryData(): Boolean =
            listOf(
                bodyBatteryAtWakeTime,
                bodyBatteryDuringSleep,
                averageStressLevel,
                totalSteps,
                restingHeartRate,
            ).any { it != null }

        private fun resolveRestingHr(
            existingResting: Int?,
            v2Resting: Int?,
        ): Pair<Int?, RestingHeartRateSource> =
            when {
                existingResting != null -> existingResting to RestingHeartRateSource.HEART_RATE_DAY
                v2Resting != null -> v2Resting to RestingHeartRateSource.V2_SUMMARY
                else -> null to RestingHeartRateSource.NONE
            }

        suspend fun stress(
            date: LocalDate,
            averageStress: Int,
        ) {
            upsertDay(date) { it.copy(averageStress = averageStress) }
        }

        suspend fun steps(
            date: LocalDate,
            steps: Int?,
        ) {
            if (steps == null) return
            upsertDay(date) { it.copy(steps = steps) }
        }

        suspend fun workout(
            dto: SummarizedActivityDto,
            zone: ZoneId,
        ) {
            val entity = WorkoutMapper.workoutEntityFromDto(dto, zone) ?: return
            dayDao.upsertWorkouts(listOf(entity))
        }

        private suspend fun upsertDay(
            date: LocalDate,
            transform: (DayEntity) -> DayEntity,
        ) {
            val existing = dayDao.day(date.toEpochDay()) ?: DayEntity.blank(date.toEpochDay())
            dayDao.upsertDay(transform(existing))
        }
    }
