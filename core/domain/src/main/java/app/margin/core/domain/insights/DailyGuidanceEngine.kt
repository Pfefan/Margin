package app.margin.core.domain.insights

import app.margin.core.domain.journal.CorrelationResult
import app.margin.core.domain.model.JournalHabit
import kotlin.math.roundToInt

enum class GuidanceTone {
    POSITIVE,
    CAUTION,
    WARNING,
    NEUTRAL,
}

sealed interface GuidanceItem {
    val tone: GuidanceTone

    data object IllnessRest : GuidanceItem {
        override val tone: GuidanceTone = GuidanceTone.WARNING
    }

    data class StrainTarget(
        val low: Double,
        val high: Double,
        val mode: StrainMode,
    ) : GuidanceItem {
        override val tone: GuidanceTone =
            when (mode) {
                StrainMode.PUSH, StrainMode.TARGET_HIT -> GuidanceTone.POSITIVE
                StrainMode.MODERATE -> GuidanceTone.NEUTRAL
                StrainMode.RECOVER, StrainMode.OVERREACH -> GuidanceTone.CAUTION
            }
    }

    data class SleepDebtAction(
        val debtMinutes: Int,
        val bedtimeMinutesOfDay: Int,
    ) : GuidanceItem {
        override val tone: GuidanceTone = GuidanceTone.CAUTION
    }

    data class BedtimeConsistencyAction(
        val consistencyPercent: Int,
        val bedtimeMinutesOfDay: Int,
    ) : GuidanceItem {
        override val tone: GuidanceTone = GuidanceTone.NEUTRAL
    }

    data object LateHrDipAction : GuidanceItem {
        override val tone: GuidanceTone = GuidanceTone.CAUTION
    }

    data class HabitDriverAction(
        val habit: JournalHabit,
        val deltaPoints: Int,
        val sampleCount: Int,
    ) : GuidanceItem {
        override val tone: GuidanceTone =
            if (deltaPoints >= 0) GuidanceTone.POSITIVE else GuidanceTone.CAUTION
    }
}

enum class StrainMode {
    PUSH,
    MODERATE,
    RECOVER,
    TARGET_HIT,
    OVERREACH,
}

data class DailyGuidanceInput(
    val recovery: Int?,
    val strain21: Double?,
    val optimalStrainLow: Double?,
    val optimalStrainHigh: Double?,
    val sleepPlan: SleepPlanSummary?,
    val nocturnalHr: NocturnalHrSummary?,
    val hasIllnessSignal: Boolean,
    val correlations: List<CorrelationResult> = emptyList(),
)

object DailyGuidanceEngine {
    fun evaluate(input: DailyGuidanceInput): List<GuidanceItem> {
        val items = mutableListOf<GuidanceItem>()

        if (input.hasIllnessSignal) {
            items += GuidanceItem.IllnessRest
        }

        strainItem(input)?.let { items += it }
        sleepItem(input.sleepPlan)?.let { items += it }

        if (input.nocturnalHr?.timing == HrDipTiming.LATE) {
            items += GuidanceItem.LateHrDipAction
        }

        habitItem(input.correlations)?.let { items += it }

        return items.take(MAX_ITEMS)
    }

    private fun strainItem(input: DailyGuidanceInput): GuidanceItem.StrainTarget? {
        val rec = input.recovery ?: return null
        val low = input.optimalStrainLow ?: return null
        val high = input.optimalStrainHigh ?: return null
        val strain = input.strain21
        val mode =
            when {
                strain != null && strain > high + OVERREACH_MARGIN -> StrainMode.OVERREACH
                strain != null && strain in low..high -> StrainMode.TARGET_HIT
                rec >= GREEN_THRESHOLD -> StrainMode.PUSH
                rec >= YELLOW_THRESHOLD -> StrainMode.MODERATE
                else -> StrainMode.RECOVER
            }
        return GuidanceItem.StrainTarget(low = low, high = high, mode = mode)
    }

    private fun sleepItem(plan: SleepPlanSummary?): GuidanceItem? {
        if (plan == null) return null
        if (plan.sleepDebtMinutes >= SIGNIFICANT_DEBT_MINUTES) {
            return GuidanceItem.SleepDebtAction(
                debtMinutes = plan.sleepDebtMinutes,
                bedtimeMinutesOfDay = plan.recommendedBedtimeMinutesOfDay,
            )
        }
        val consistency = plan.consistencyPercent
        if (consistency != null && consistency < LOW_CONSISTENCY_PERCENT) {
            return GuidanceItem.BedtimeConsistencyAction(
                consistencyPercent = consistency,
                bedtimeMinutesOfDay = plan.recommendedBedtimeMinutesOfDay,
            )
        }
        return null
    }

    private fun habitItem(correlations: List<CorrelationResult>): GuidanceItem.HabitDriverAction? {
        val meaningful =
            correlations.filter {
                it.sampleCount >= MIN_HABIT_SAMPLES && kotlin.math.abs(it.delta) >= MIN_HABIT_DELTA
            }
        val strongestNegative = meaningful.filter { it.delta < 0 }.minByOrNull { it.delta }
        val chosen = strongestNegative ?: meaningful.maxByOrNull { it.delta } ?: return null
        return GuidanceItem.HabitDriverAction(
            habit = chosen.habit,
            deltaPoints = chosen.delta.roundToInt(),
            sampleCount = chosen.sampleCount,
        )
    }

    private const val MAX_ITEMS = 3
    private const val GREEN_THRESHOLD = 67
    private const val YELLOW_THRESHOLD = 34
    private const val OVERREACH_MARGIN = 0.5
    private const val SIGNIFICANT_DEBT_MINUTES = 45
    private const val LOW_CONSISTENCY_PERCENT = 70
    private const val MIN_HABIT_SAMPLES = 5
    private const val MIN_HABIT_DELTA = 4.0
}
