package tech.mmarca.openvitals.features.recovery

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tech.mmarca.healthcalculations.insights.SleepScoreConfidence
import tech.mmarca.healthcalculations.insights.SleepScoreEstimate
import tech.mmarca.openvitals.features.dashboard.SleepScoreRating

class SleepScoreBreakdownTest {

    private val staged = SleepScoreEstimate(
        score = 82,
        confidence = SleepScoreConfidence.HIGH,
        durationPoints = 30.0,
        qualityPoints = 36.0,
        recoveryPoints = 16.0,
        efficiencyPoints = 15.0,
        continuityPoints = 12.0,
        stageBalancePoints = 9.0,
        usesSleepStages = true,
    )

    @Test
    fun thePillarsAddUpToOneHundredAndTheQualityPartsToTheQualityPillar() {
        val parts = sleepScoreParts(staged)
        val pillars = parts.filterNot { it.isSubPart }
        val qualityParts = parts.filter { it.isSubPart }

        assertThat(pillars.sumOf { it.maxPoints }).isEqualTo(100.0)
        assertThat(qualityParts.sumOf { it.maxPoints })
            .isEqualTo(parts.single { it.kind == SleepScorePart.Kind.QUALITY }.maxPoints)
    }

    @Test
    fun withoutStagesTheStageRowGoesAndItsShareMovesToTheOtherTwoParts() {
        val parts = sleepScoreParts(staged.copy(usesSleepStages = false))

        assertThat(parts.map { it.kind }).doesNotContain(SleepScorePart.Kind.STAGES)
        assertThat(parts.filter { it.isSubPart }.sumOf { it.maxPoints }).isEqualTo(40.0)
    }

    @Test
    fun aBarFillsByPointsOverMaximumAndStaysInsideItsTrack() {
        val parts = sleepScoreParts(staged.copy(durationPoints = 45.0, recoveryPoints = -2.0))

        assertThat(parts.first { it.kind == SleepScorePart.Kind.DURATION }.fraction).isEqualTo(1f)
        assertThat(parts.first { it.kind == SleepScorePart.Kind.RECOVERY }.fraction).isEqualTo(0f)
        assertThat(parts.first { it.kind == SleepScorePart.Kind.QUALITY }.fraction).isEqualTo(0.9f)
    }

    @Test
    fun theHeroSaysNothingWithoutAScore() {
        assertThat(sleepScoreRatingOrNull(SleepScoreEstimate.NoData)).isNull()
        assertThat(sleepScoreRatingOrNull(staged)).isEqualTo(SleepScoreRating.GOOD)
    }
}
