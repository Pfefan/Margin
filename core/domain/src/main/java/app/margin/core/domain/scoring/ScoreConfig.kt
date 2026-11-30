package app.margin.core.domain.scoring

object ScoreConfig {
    const val BASELINE_WINDOW_NIGHTS = 28
    const val CALIBRATION_MIN_NIGHTS = 14

    const val RECOVERY_WEIGHT_HRV = 0.40
    const val RECOVERY_WEIGHT_RESTING_HR = 0.20
    const val RECOVERY_WEIGHT_SLEEP_DURATION = 0.16
    const val RECOVERY_WEIGHT_SLEEP_COMPOSITION = 0.08
    const val RECOVERY_WEIGHT_SLEEP_RESPIRATION = 0.06
    const val RECOVERY_WEIGHT_BODY_BATTERY = 0.10

    const val RECOVERY_ZSCORE_FLOOR = -2.5
    const val RECOVERY_ZSCORE_CEILING = 2.5
    const val RECOVERY_ZSCORE_FULL_SCALE = 2.5
    const val SLEEP_DEEP_REM_TARGET_SHARE = 0.40

    const val RECOVERY_HRV_STD_DEV_CALIBRATED = 0.18
    const val RECOVERY_HRV_STD_DEV_UNCALIBRATED = 0.22
    const val RECOVERY_HRV_STD_DEV_THRESHOLD_NIGHTS = 10
    const val RECOVERY_RHR_STD_DEV_CALIBRATED = 4.0
    const val RECOVERY_RHR_STD_DEV_UNCALIBRATED = 5.0
    const val RECOVERY_RHR_STD_DEV_THRESHOLD_NIGHTS = 10

    const val SLEEP_DURATION_STD_DEV_FLOOR_SECONDS = 2700.0
    const val SLEEP_COMPOSITION_STD_DEV_FLOOR = 0.03
    const val SLEEP_RESPIRATION_STD_DEV_FLOOR_BREATHS = 0.4
    const val RECOVERY_Z_MIN_PRIOR_DAYS = 7
    const val RECOVERY_Z_CLIP = 3.0
    const val RECOVERY_MIN_WEIGHT_COVERAGE = 0.4

    const val STRAIN_TRIMP_EXPONENT = 1.92
    const val STRAIN_SAMPLE_INTERVAL_MINUTES = 2.0
    const val STRAIN_MIN_WORKOUT_SECONDS = 180.0
    const val STRAIN_LOG_SCALE = 400.0
    const val STRAIN_LOG_REFERENCE_LOAD = 1500.0
    const val STRAIN_LOG_SCORE_CEILING = 100.0

    const val PARTIAL_DAY_HR_SAMPLE_RATIO = 0.45
    const val FULL_DAY_HR_SAMPLES = 720
    const val FULL_DAY_BB_VALUES = 576

    const val SCORE_FLOOR = 0.0
    const val SCORE_CEILING = 100.0
    const val SCORE_MIDPOINT = 50.0
    const val SECONDS_PER_MINUTE = 60.0
    const val PERCENT_SCALE = 100.0
    const val SECONDS_PER_HOUR = 3600.0
    const val HRV_NOTABLE_CHANGE_PERCENT = 15
    const val SLEEP_NEED_TOLERANCE_SECONDS = 1800

    const val SECONDS_PER_MILLISECOND = 1000.0
    const val ILLNESS_EXCLUDES_FROM_BASELINE = true

    fun hrvStdDev(nightCount: Int): Double =
        if (nightCount >= RECOVERY_HRV_STD_DEV_THRESHOLD_NIGHTS) {
            RECOVERY_HRV_STD_DEV_CALIBRATED
        } else {
            RECOVERY_HRV_STD_DEV_UNCALIBRATED
        }

    fun rhrStdDev(nightCount: Int): Double =
        if (nightCount >= RECOVERY_RHR_STD_DEV_THRESHOLD_NIGHTS) {
            RECOVERY_RHR_STD_DEV_CALIBRATED
        } else {
            RECOVERY_RHR_STD_DEV_UNCALIBRATED
        }

    val RECOVERY_WEIGHTS_RATIONALE =
        mapOf(
            ::RECOVERY_WEIGHT_HRV.name to "HRV ln-z: dominant recovery signal, high day-to-day sensitivity to load.",
            ::RECOVERY_WEIGHT_RESTING_HR.name to "Resting HR inverted: rises with cumulative fatigue.",
            ::RECOVERY_WEIGHT_SLEEP_DURATION.name to "Sleep duration vs need: direct recovery input.",
            ::RECOVERY_WEIGHT_SLEEP_COMPOSITION.name to "Deep + REM share: restorative stage quality.",
            ::RECOVERY_WEIGHT_SLEEP_RESPIRATION.name to "Sleep respiration deviation: instability proxy.",
            ::RECOVERY_WEIGHT_BODY_BATTERY.name to "Body Battery at wake: Garmin's own recovery energy.",
        )

    val STRAIN_WEIGHTS_RATIONALE =
        mapOf(
            ::STRAIN_TRIMP_EXPONENT.name to
                "Banister TRIMP exponent for men; the exponential makes high-intensity minutes dominate.",
            ::STRAIN_SAMPLE_INTERVAL_MINUTES.name to
                "dailyHeartRate samples arrive on a 2-minute grid; each sample carries its interval.",
            ::STRAIN_MIN_WORKOUT_SECONDS.name to
                "Workouts under 3 minutes are noise (false starts, saves); they never reach the score or display.",
            ::STRAIN_LOG_SCALE.name to "Softens the curve so a hard day is not 10x a rest day.",
            ::STRAIN_LOG_REFERENCE_LOAD.name to
                "Load at which the log scale reads ~mid-range; anchors 0-100 against the observed day curve.",
        )

    val THRESHOLDS_RATIONALE =
        mapOf(
            ::BASELINE_WINDOW_NIGHTS.name to "28 nights: monthly cycle, enough for a stable personal mean.",
            ::CALIBRATION_MIN_NIGHTS.name to "14 nights: half a window gives a usable but still warming baseline.",
            ::PARTIAL_DAY_HR_SAMPLE_RATIO.name to "Below 45% of a full day's samples the night is too gappy to score.",
            ::FULL_DAY_HR_SAMPLES.name to "720 = 24h at 2-min cadence, the dailyHeartRate grid.",
            ::FULL_DAY_BB_VALUES.name to "576 = 288 chunks x 2 (low + high) per the bodyBattery descriptor.",
            ::SCORE_CEILING.name to "Scores and percentages are bounded to 0-100 by design.",
            ::SCORE_MIDPOINT.name to "Average day maps to 50: z-scores are zero-centered.",
            ::SECONDS_PER_MINUTE.name to "Garmin zone times arrive in seconds; load is counted per minute.",
            ::SECONDS_PER_MILLISECOND.name to "Garmin durations are seconds; workout windows are epoch millis.",
            ::SECONDS_PER_HOUR.name to "Sleep totals arrive in seconds; summaries speak hours.",
            ::HRV_NOTABLE_CHANGE_PERCENT.name to "15% vs baseline is the smallest change a user would notice.",
            ::SLEEP_NEED_TOLERANCE_SECONDS.name to "Half an hour either way still counts as meeting the sleep need.",
            ::SLEEP_DURATION_STD_DEV_FLOOR_SECONDS.name to "0.75 h (45 min): prevents typical short nights from flooring to 0.",
            ::SLEEP_COMPOSITION_STD_DEV_FLOOR.name to "3 share points: deep+REM share moves less between normal nights.",
            ::SLEEP_RESPIRATION_STD_DEV_FLOOR_BREATHS.name to "0.4 breaths: resolution of Garmin's respiration estimate.",
            ::RECOVERY_Z_MIN_PRIOR_DAYS.name to "Below 7 prior days a z-score against the baseline is meaningless.",
            ::RECOVERY_Z_CLIP.name to "Clamp z to +-3: a single wild night must not pin the score to 0 or 100.",
        )
}
