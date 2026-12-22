package tech.mmarca.openvitals.features.activity

import androidx.health.connect.client.records.ExerciseSegment
import java.time.Instant
import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.ExerciseSegmentData
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.preferences.UnitSystem

class WorkoutDetailDedupTest {

    private val formatter = UnitFormatter(unitSystemProvider = { UnitSystem.METRIC }, localeProvider = { Locale.US })

    private fun run(
        distance: Double? = 2_500.0,
        heartRate: Long? = 145,
        calories: Double? = 237.0,
        active: Double? = null,
        type: Int = 56,
    ) = ExerciseData(
        id = "a",
        title = null,
        exerciseType = type,
        startTime = Instant.EPOCH,
        endTime = Instant.EPOCH.plusSeconds(1_000),
        durationMs = 1_000_000L,
        source = "test",
        totalDistanceMeters = distance,
        averageHeartRateBpm = heartRate,
        totalCaloriesKcal = calories,
        activeCaloriesKcal = active,
    )

    @Test fun `a run's tiles carry distance, pace, heart rate and calories`() {
        val shown = run().keyStatsShown(formatter)

        assertTrue(shown.distance && shown.pace && shown.heartRate && shown.totalCalories)
        assertFalse(shown.speed)
    }

    @Test fun `without a distance no pace or distance is claimed`() {
        val shown = run(distance = null).keyStatsShown(formatter)

        assertFalse(shown.distance || shown.pace || shown.speed)
    }

    @Test fun `active calories are the tile only when there is no total`() {
        assertFalse(run(active = 100.0).keyStatsShown(formatter).activeCalories)
        assertTrue(run(calories = null, active = 100.0).keyStatsShown(formatter).activeCalories)
    }

    @Test fun `a lone pause is not worth a segments card`() {
        val pause = ExerciseSegmentData(
            startTime = Instant.EPOCH,
            endTime = Instant.EPOCH.plusSeconds(60),
            segmentType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_PAUSE,
            repetitions = 0,
        )
        val running = pause.copy(segmentType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_RUNNING)

        assertFalse(listOf(pause).worthACard())
        assertFalse(emptyList<ExerciseSegmentData>().worthACard())
        assertTrue(listOf(pause, running).worthACard())
    }
}
