package app.margin.core.domain.summary

import app.margin.core.domain.model.JournalHabit
import java.util.Locale

/** Sentence templates for the daily summary and trend alerts, kept free of Android resources. */
interface SummaryTexts {
    val noData: String

    fun hrvBuilding(ms: Int): String

    fun hrvBelow(percent: Int): String

    fun hrvAbove(percent: Int): String

    val hrvClose: String

    fun sleptShort(
        hours: Double,
        shortBy: Double,
    ): String

    fun sleptLong(hours: Double): String

    fun sleptClose(hours: Double): String

    fun logged(habits: List<JournalHabit>): String

    fun alertSleepDebt(hours: Int): String

    fun alertFallingHrv(percent: Int): String

    fun alertHardDays(days: Int): String

    fun alertIllnessSignal(signals: Int): String

    fun correlation(
        habit: JournalHabit,
        points: Int,
        higher: Boolean,
        samples: Int,
    ): String

    companion object {
        val English: SummaryTexts = EnglishTexts
        val German: SummaryTexts = GermanTexts

        fun forLanguage(language: String): SummaryTexts = if (language == Locale.GERMAN.language) German else English
    }
}

private fun Double.oneDecimal(locale: Locale): String = String.format(locale, "%.1f", this)

private object EnglishTexts : SummaryTexts {
    private val locale = Locale.ENGLISH

    override val noData = "No data yet for this day."

    override fun hrvBuilding(ms: Int) = "HRV $ms ms, baseline still building."

    override fun hrvBelow(percent: Int) = "Overnight HRV is $percent% below your baseline."

    override fun hrvAbove(percent: Int) = "Overnight HRV is $percent% above your baseline."

    override val hrvClose = "Overnight HRV is close to your baseline."

    override fun sleptShort(
        hours: Double,
        shortBy: Double,
    ) = "Slept ${hours.oneDecimal(locale)} hours, ${shortBy.oneDecimal(locale)} hours short of your need."

    override fun sleptLong(hours: Double) = "Slept ${hours.oneDecimal(locale)} hours, longer than your sleep need."

    override fun sleptClose(hours: Double) = "Slept ${hours.oneDecimal(locale)} hours, close to your sleep need."

    override fun logged(habits: List<JournalHabit>) = "Logged: ${habits.joinToString(", ") { name(it) }}."

    override fun alertSleepDebt(hours: Int) = "Sleep debt over the last week: $hours hours behind your need."

    override fun alertFallingHrv(percent: Int) = "Overnight HRV has fallen $percent% over the last few nights."

    override fun alertHardDays(days: Int) = "$days hard days in a row; consider a recovery day."

    override fun alertIllnessSignal(signals: Int) =
        "$signals of 3 recovery markers (HRV, resting HR, breathing) are off baseline — possible strain or illness."

    override fun correlation(
        habit: JournalHabit,
        points: Int,
        higher: Boolean,
        samples: Int,
    ) = "${name(habit).replaceFirstChar { it.uppercase() }}: recovery $points pts ${if (higher) "higher" else "lower"} " +
        "when logged (n=$samples)"

    private fun name(habit: JournalHabit): String =
        when (habit) {
            JournalHabit.ALCOHOL -> "alcohol"
            JournalHabit.LATE_CAFFEINE -> "late caffeine"
            JournalHabit.LATE_MEAL -> "late meal"
            JournalHabit.SCREENS_BEFORE_BED -> "screens before bed"
            JournalHabit.ILLNESS -> "illness"
            JournalHabit.INJURED -> "injury"
        }
}

private object GermanTexts : SummaryTexts {
    private val locale = Locale.GERMAN

    override val noData = "Für diesen Tag gibt es noch keine Daten."

    override fun hrvBuilding(ms: Int) = "HRV $ms ms, die Referenz wird noch aufgebaut."

    override fun hrvBelow(percent: Int) = "Die nächtliche HRV liegt $percent % unter deiner Referenz."

    override fun hrvAbove(percent: Int) = "Die nächtliche HRV liegt $percent % über deiner Referenz."

    override val hrvClose = "Die nächtliche HRV liegt nahe an deiner Referenz."

    override fun sleptShort(
        hours: Double,
        shortBy: Double,
    ) = "${hours.oneDecimal(locale)} Stunden geschlafen, ${shortBy.oneDecimal(locale)} Stunden weniger als dein Bedarf."

    override fun sleptLong(hours: Double) = "${hours.oneDecimal(locale)} Stunden geschlafen, mehr als dein Schlafbedarf."

    override fun sleptClose(hours: Double) = "${hours.oneDecimal(locale)} Stunden geschlafen, nahe an deinem Schlafbedarf."

    override fun logged(habits: List<JournalHabit>) = "Eingetragen: ${habits.joinToString(", ") { name(it) }}."

    override fun alertSleepDebt(hours: Int) = "Schlafdefizit der letzten Woche: $hours Stunden unter deinem Bedarf."

    override fun alertFallingHrv(percent: Int) = "Die nächtliche HRV ist in den letzten Nächten um $percent % gefallen."

    override fun alertHardDays(days: Int) = "$days harte Tage in Folge; plane einen Erholungstag ein."

    override fun alertIllnessSignal(signals: Int) =
        "$signals von 3 Erholungswerten (HRV, Ruhepuls, Atmung) weichen deutlich ab – mögliche Belastung oder Krankheit."

    override fun correlation(
        habit: JournalHabit,
        points: Int,
        higher: Boolean,
        samples: Int,
    ) = "${name(habit).replaceFirstChar { it.uppercase() }}: Erholung $points Punkte ${if (higher) "höher" else "niedriger"}, " +
        "wenn eingetragen (n=$samples)"

    private fun name(habit: JournalHabit): String =
        when (habit) {
            JournalHabit.ALCOHOL -> "Alkohol"
            JournalHabit.LATE_CAFFEINE -> "spätes Koffein"
            JournalHabit.LATE_MEAL -> "spätes Essen"
            JournalHabit.SCREENS_BEFORE_BED -> "Bildschirme vor dem Schlafen"
            JournalHabit.ILLNESS -> "Krankheit"
            JournalHabit.INJURED -> "Verletzung"
        }
}
