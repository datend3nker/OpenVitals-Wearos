package tech.mmarca.openvitals.features.recovery

import androidx.annotation.StringRes
import tech.mmarca.healthcalculations.insights.SleepScoreConfidence
import tech.mmarca.healthcalculations.insights.SleepScoreEstimate
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.features.dashboard.SleepScoreRating
import tech.mmarca.openvitals.features.dashboard.sleepScoreRatingFor

/**
 * The points each part of the sleep score can earn. They mirror the weights the score is
 * calculated with in health-calculations (`SleepScore.kt`: duration 40 + quality 40 + overnight
 * recovery 20, quality = efficiency 15 + continuity 15 + stage balance 10). The screen only
 * shows them; the calculation is not changed here.
 */
internal object SleepScoreMaxPoints {
    const val DURATION = 40.0
    const val QUALITY = 40.0
    const val RECOVERY = 20.0
    const val EFFICIENCY = 15.0
    const val CONTINUITY = 15.0
    const val STAGES = 10.0
}

/** One bar of the breakdown: [points] out of [maxPoints], [fraction] of the bar to fill. */
internal data class SleepScorePart(
    @StringRes val labelRes: Int,
    val points: Double,
    val maxPoints: Double,
    val kind: Kind,
    /** A part of the quality pillar is drawn under it, indented. */
    val isSubPart: Boolean = false,
) {
    enum class Kind { DURATION, QUALITY, RECOVERY, EFFICIENCY, CONTINUITY, STAGES }

    val fraction: Float get() = if (maxPoints <= 0.0) 0f else (points / maxPoints).coerceIn(0.0, 1.0).toFloat()
}

/**
 * The three pillars in the order of the formula, the quality pillar followed by its parts.
 * Without sleep stages the stage share is redistributed over efficiency and continuity (20 each,
 * as the calculation does), and the stage row is left out.
 */
internal fun sleepScoreParts(estimate: SleepScoreEstimate): List<SleepScorePart> {
    val staged = estimate.usesSleepStages
    val unstagedShare = SleepScoreMaxPoints.EFFICIENCY + SleepScoreMaxPoints.STAGES / 2.0
    val efficiencyMax = if (staged) SleepScoreMaxPoints.EFFICIENCY else unstagedShare
    val continuityMax = if (staged) SleepScoreMaxPoints.CONTINUITY else unstagedShare
    return buildList {
        add(SleepScorePart(R.string.sleep_score_component_duration, estimate.durationPoints, SleepScoreMaxPoints.DURATION, SleepScorePart.Kind.DURATION))
        add(SleepScorePart(R.string.sleep_score_component_quality, estimate.qualityPoints, SleepScoreMaxPoints.QUALITY, SleepScorePart.Kind.QUALITY))
        add(SleepScorePart(R.string.sleep_score_component_efficiency, estimate.efficiencyPoints, efficiencyMax, SleepScorePart.Kind.EFFICIENCY, isSubPart = true))
        add(SleepScorePart(R.string.sleep_score_component_continuity, estimate.continuityPoints, continuityMax, SleepScorePart.Kind.CONTINUITY, isSubPart = true))
        if (staged) {
            add(SleepScorePart(R.string.sleep_score_component_stages, estimate.stageBalancePoints, SleepScoreMaxPoints.STAGES, SleepScorePart.Kind.STAGES, isSubPart = true))
        }
        add(SleepScorePart(R.string.sleep_score_component_recovery, estimate.recoveryPoints, SleepScoreMaxPoints.RECOVERY, SleepScorePart.Kind.RECOVERY))
    }
}

/** The words under the hero number: the dashboard's rating for the score, null without a score. */
internal fun sleepScoreRatingOrNull(estimate: SleepScoreEstimate): SleepScoreRating? =
    if (estimate.confidence == SleepScoreConfidence.NO_DATA) null else sleepScoreRatingFor(estimate.score)

@StringRes
internal fun sleepScoreRatingLabelRes(rating: SleepScoreRating): Int = when (rating) {
    SleepScoreRating.EXCELLENT -> R.string.sleep_score_rating_excellent
    SleepScoreRating.GOOD -> R.string.sleep_score_rating_good
    SleepScoreRating.FAIR -> R.string.sleep_score_rating_fair
    SleepScoreRating.POOR -> R.string.sleep_score_rating_poor
}
