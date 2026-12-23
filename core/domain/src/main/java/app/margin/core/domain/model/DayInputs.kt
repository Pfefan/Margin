package app.margin.core.domain.model

data class SleepNight(
    val calendarDate: LocalDate,
    val totalSleepSeconds: Int?,
    val deepSleepSeconds: Int?,
    val remSleepSeconds: Int?,
    val lightSleepSeconds: Int?,
    val awakeSleepSeconds: Int?,
    val sleepNeedSeconds: Int?,
    val overallSleepScore: Int?,
    val sleepScoreComponents: Map<String, Int>,
    val averageRespiration: Double?,
    val averageHeartRate: Double?,
    val averageSleepStress: Double?,
    val awakeCount: Int?,
    val sleepStartEpochMillis: Long? = null,
    val sleepEndEpochMillis: Long? = null,
)

data class HrvNight(
    val calendarDate: LocalDate,
    val lastNightAvgMs: Int?,
    val weeklyAvgMs: Int?,
    val baselineLowMs: Int?,
    val baselineBalancedLowMs: Int?,
    val baselineBalancedUpperMs: Int?,
    val baselineHighMs: Int?,
    val status: String?,
)

data class HeartRateDay(
    val calendarDate: LocalDate,
    val restingHeartRate: Int?,
    val samples: List<TimedHeartRate>,
    val sampleCount: Int = samples.size,
    val precomputedTrimpLoad: Double? = null,
) {
    val effectiveSampleCount: Int
        get() = if (samples.isNotEmpty()) samples.size else sampleCount

    data class TimedHeartRate(
        val epochMillis: Long,
        val beatsPerMinute: Int,
    )
}

data class BodyBatteryDay(
    val calendarDate: LocalDate,
    val levelAtWake: Int?,
    val levelAtSleep: Int?,
    val series: List<TimedLevel>,
    val sampleCount: Int = series.size,
) {
    val effectiveSampleCount: Int
        get() = if (series.isNotEmpty()) series.size else sampleCount

    data class TimedLevel(
        val epochMillis: Long,
        val level: Int,
    )
}

data class ActivityWorkout(
    val activityId: Long,
    val calendarDate: LocalDate,
    val name: String?,
    val beginTimestampMillis: Long,
    val durationSeconds: Double?,
    val elapsedDurationSeconds: Double?,
    val secondsInZone: List<Int>,
    val activityTrainingLoad: Double?,
    val aerobicTrainingEffect: Double?,
    val anaerobicTrainingEffect: Double?,
    val bodyBatteryDrain: Int?,
)

data class HeartRateZones(
    val calendarDate: LocalDate,
    val zoneFloors: List<Int>,
    val maxHeartRate: Int?,
    val restingHeartRate: Int?,
)

data class DayMetrics(
    val calendarDate: LocalDate,
    val sleep: SleepNight?,
    val hrv: HrvNight?,
    val heartRate: HeartRateDay?,
    val bodyBattery: BodyBatteryDay?,
    val workouts: List<ActivityWorkout>,
    val heartRateZones: HeartRateZones?,
    val steps: Int?,
    val averageStress: Int?,
) {
    val hasAnySignal: Boolean
        get() =
            sleep != null || hrv != null || heartRate != null ||
                bodyBattery != null || workouts.isNotEmpty()
}

data class JournalDay(
    val calendarDate: LocalDate,
    val entries: Map<JournalHabit, HabitEntry>,
    val morningRating: Int?,
    val customEntries: Map<String, HabitEntry> = emptyMap(),
    val note: String? = null,
)

enum class JournalHabit {
    ALCOHOL,
    LATE_CAFFEINE,
    LATE_MEAL,
    SCREENS_BEFORE_BED,
    ILLNESS,
    INJURED,
}

@kotlinx.serialization.Serializable
data class CustomHabitDefinition(
    val id: String,
    val name: String,
    val supportsQuantity: Boolean = false,
    val supportsTime: Boolean = false,
)

@kotlinx.serialization.Serializable
data class HabitEntry(
    val logged: Boolean,
    val quantity: Int? = null,
    val timeMinutesOfDay: Int? = null,
) {
    companion object {
        val NotLogged = HabitEntry(logged = false, quantity = null, timeMinutesOfDay = null)
    }
}
