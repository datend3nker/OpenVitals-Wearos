package tech.mmarca.openvitals.features.activity

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tech.mmarca.healthcalculations.insights.HeartRateRecoveryUnavailable
import tech.mmarca.healthcalculations.insights.calculateHeartRateRecovery
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.ExerciseSegment
import tech.mmarca.healthcalculations.model.ExerciseSegmentData
import tech.mmarca.healthcalculations.model.HeartRateSample

class HeartRateRecoveryCardUnavailableTest {
    private val stop: Instant = Instant.parse("2026-07-14T18:30:00Z")
    private fun hr(seconds: Int, bpm: Long) = HeartRateSample(stop.plusSeconds(seconds.toLong()), bpm, "w")

    private fun workout(minutes: Long, withRest: Boolean = false) = ExerciseData(
        id = "w", title = "t", exerciseType = 0,
        startTime = stop.minus(Duration.ofMinutes(minutes)), endTime = stop,
        durationMs = Duration.ofMinutes(minutes).toMillis(), source = "s",
        segments = if (withRest) {
            listOf(ExerciseSegmentData(stop.minusSeconds(300), stop, ExerciseSegment.EXERCISE_SEGMENT_TYPE_REST, 0))
        } else {
            emptyList()
        },
    )

    private val samples = (-60..300 step 5).map { hr(it, 150) }

    @Test
    fun `a workout with heart rate and no rest segment names the missing stop`() {
        assertEquals(
            HeartRateRecoveryUnavailable.NO_STOP_DETECTED,
            heartRateRecoveryCardUnavailable(workout(40), null, samples, emptyList()),
        )
    }

    @Test
    fun `a workout without heart rate has no card to explain`() {
        assertNull(heartRateRecoveryCardUnavailable(workout(40), null, emptyList(), emptyList()))
    }

    @Test
    fun `a short workout has no card to explain`() {
        assertNull(heartRateRecoveryCardUnavailable(workout(5), null, samples, emptyList()))
    }

    @Test
    fun `a card with a peak says its own reason`() {
        val reading = calculateHeartRateRecovery(stop, samples, 55, 40, 190, null)
        assertNull(heartRateRecoveryCardUnavailable(workout(40, withRest = true), reading, samples, emptyList()))
    }

    @Test
    fun `a rest segment with no heart rate at the stop names it`() {
        assertEquals(
            HeartRateRecoveryUnavailable.NO_HEART_RATE_AT_STOP,
            heartRateRecoveryCardUnavailable(workout(40, withRest = true), null, listOf(hr(-3000, 120)), emptyList()),
        )
    }
}
