package app.margin.core.domain.journal

import app.margin.core.domain.model.DayMetrics
import app.margin.core.domain.model.JournalDay
import app.margin.core.domain.scoring.BaselineBuilder
import app.margin.core.domain.scoring.RecoveryScorer
import kotlin.math.roundToInt

data class RatingBucket(
    val rating: Int,
    val meanRecovery: Int,
    val count: Int,
)

data class RatingCalibrationState(
    val ratedCount: Int,
    val ready: Boolean,
    val buckets: List<RatingBucket>,
)

object MorningRatingCalibration {
    const val MIN_RATED_DAYS = 5

    fun compute(days: List<Pair<DayMetrics, JournalDay?>>): RatingCalibrationState {
        val history = days.map { it.first to null }
        val paired =
            days.mapNotNull { (day, journal) ->
                val rating = journal?.morningRating ?: return@mapNotNull null
                val recovery =
                    RecoveryScorer.score(day, BaselineBuilder.build(history, day.calendarDate)).value
                        ?: return@mapNotNull null
                rating to recovery
            }
        if (paired.size < MIN_RATED_DAYS) {
            return RatingCalibrationState(ratedCount = paired.size, ready = false, buckets = emptyList())
        }
        val buckets =
            paired
                .groupBy({ it.first }, { it.second })
                .entries
                .sortedBy { it.key }
                .map { (rating, scores) ->
                    RatingBucket(
                        rating = rating,
                        meanRecovery = scores.average().roundToInt(),
                        count = scores.size,
                    )
                }
        return RatingCalibrationState(ratedCount = paired.size, ready = true, buckets = buckets)
    }
}
