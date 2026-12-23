package app.margin.core.domain.coach

import kotlin.math.roundToInt

enum class CoachPromptPreset {
    WHY_RECOVERY,
    TRAIN_TODAY,
    SLEEP_TONIGHT,
    WEEKLY_CHECKIN,
}

data class CoachDriverFact(
    val name: String,
    val score: Int,
    val actual: String?,
    val baseline: String?,
)

data class CoachContextInput(
    val dateLabel: String,
    val languageCode: String = "en",
    val recoveryPercent: Int? = null,
    val drivers: List<CoachDriverFact> = emptyList(),
    val sleepHours: Double? = null,
    val sleepNeedHours: Double? = null,
    val sleepPerformancePercent: Int? = null,
    val sleepDebtMinutes: Int? = null,
    val recommendedBedtime: String? = null,
    val strain21: Double? = null,
    val optimalStrainLow: Double? = null,
    val optimalStrainHigh: Double? = null,
    val hrvMs: Int? = null,
    val rhrBpm: Int? = null,
    val bodyBatteryAtWake: Int? = null,
    val steps: Int? = null,
    val workouts: List<String> = emptyList(),
    val recent7DayRecoveryAvg: Int? = null,
    val habitCorrelations: List<String> = emptyList(),
    val journalNote: String? = null,
)

object CoachContextBuilder {
    fun buildSystemInstruction(input: CoachContextInput): String {
        val isGerman = input.languageCode.lowercase().startsWith("de")
        val languageDirective =
            if (isGerman) {
                "Respond in concise, natural German."
            } else {
                "Respond in concise, natural English."
            }
        val facts = buildFactsBlock(input)
        return buildString {
            appendLine("You are Margin's private on-device recovery and training coach.")
            appendLine(languageDirective)
            appendLine("Rules:")
            appendLine("- Ground every statement strictly in the user's metrics below; never invent numbers.")
            appendLine("- Keep answers practical and concise (3-5 short sentences or up to 3 bullet points).")
            appendLine("- Never give medical diagnoses; suggest rest or a clinician if illness is suspected.")
            appendLine()
            appendLine("User snapshot (${input.dateLabel}):")
            append(facts)
        }.trim()
    }

    internal fun buildFactsBlock(input: CoachContextInput): String =
        buildList {
            input.recoveryPercent?.let { add("Recovery: $it% (${recoveryZone(it)})") }
            input.recent7DayRecoveryAvg?.let { add("7-day avg recovery: $it%") }
            appendSleepFacts(input)
            appendStrainFacts(input)
            appendVitalFacts(input)
            appendDriverFacts(input.drivers)
            if (input.workouts.isNotEmpty()) {
                add("Workouts: ${input.workouts.take(MAX_WORKOUTS).joinToString("; ")}")
            }
            if (input.habitCorrelations.isNotEmpty()) {
                add("Habit impacts: ${input.habitCorrelations.take(MAX_CORRELATIONS).joinToString("; ")}")
            }
            input.journalNote?.trim()?.takeIf { it.isNotEmpty() }?.let { note ->
                add("Journal note: ${note.take(MAX_NOTE_CHARS)}")
            }
        }.ifEmpty { listOf("No biometric metrics synced yet for this day.") }
            .joinToString("\n") { "- $it" }

    private fun MutableList<String>.appendSleepFacts(input: CoachContextInput) {
        val sleepParts =
            buildList {
                input.sleepHours?.let { add("${roundOneDecimal(it)}h") }
                input.sleepNeedHours?.let { add("need ${roundOneDecimal(it)}h") }
                input.sleepPerformancePercent?.let { add("$it% perf") }
                input.sleepDebtMinutes?.takeIf { it > 0 }?.let { add("${it}m 4d debt") }
                input.recommendedBedtime?.let { add("target bedtime $it") }
            }
        if (sleepParts.isNotEmpty()) add("Sleep: ${sleepParts.joinToString(", ")}")
    }

    private fun MutableList<String>.appendStrainFacts(input: CoachContextInput) {
        val strainParts =
            buildList {
                input.strain21?.let { add("${roundOneDecimal(it)} / 21") }
                if (input.optimalStrainLow != null && input.optimalStrainHigh != null) {
                    add("optimal ${roundOneDecimal(input.optimalStrainLow)}-${roundOneDecimal(input.optimalStrainHigh)}")
                }
            }
        if (strainParts.isNotEmpty()) add("Strain: ${strainParts.joinToString(", ")}")
    }

    private fun MutableList<String>.appendVitalFacts(input: CoachContextInput) {
        val vitals =
            buildList {
                input.hrvMs?.let { add("HRV ${it}ms") }
                input.rhrBpm?.let { add("RHR ${it}bpm") }
                input.bodyBatteryAtWake?.let { add("Body Battery $it") }
                input.steps?.let { add("$it steps") }
            }
        if (vitals.isNotEmpty()) add("Vitals: ${vitals.joinToString(", ")}")
    }

    private fun MutableList<String>.appendDriverFacts(drivers: List<CoachDriverFact>) {
        if (drivers.isEmpty()) return
        val top =
            drivers.take(MAX_DRIVERS).joinToString("; ") { d ->
                val detail =
                    when {
                        d.actual != null && d.baseline != null -> "${d.actual} vs ${d.baseline}"
                        d.actual != null -> d.actual
                        else -> "${d.score}/100"
                    }
                "${d.name} ($detail, score ${d.score})"
            }
        add("Key recovery drivers: $top")
    }

    private fun recoveryZone(recovery: Int): String =
        when {
            recovery >= RECOVERY_HIGH -> "Green"
            recovery >= RECOVERY_MED -> "Yellow"
            else -> "Red"
        }

    private fun roundOneDecimal(value: Double): String {
        val tenths = (value * TENTHS_SCALE).roundToInt()
        val whole = tenths / TENTHS_INT
        val frac = kotlin.math.abs(tenths % TENTHS_INT)
        return "$whole.$frac"
    }

    private const val RECOVERY_HIGH = 67
    private const val RECOVERY_MED = 34
    private const val MAX_DRIVERS = 4
    private const val MAX_WORKOUTS = 3
    private const val MAX_CORRELATIONS = 3
    private const val MAX_NOTE_CHARS = 160
    private const val TENTHS_SCALE = 10.0
    private const val TENTHS_INT = 10
}
