package app.margin.core.domain.model

enum class ScoreState {
    CALIBRATING,
    SCORED,
    PARTIAL_DAY,
    NO_DATA,
}

data class Score(
    val state: ScoreState,
    val value: Int?,
) {
    companion object {
        val Calibrating = Score(ScoreState.CALIBRATING, null)
        val PartialDay = Score(ScoreState.PARTIAL_DAY, null)
        val NoData = Score(ScoreState.NO_DATA, null)
    }
}
