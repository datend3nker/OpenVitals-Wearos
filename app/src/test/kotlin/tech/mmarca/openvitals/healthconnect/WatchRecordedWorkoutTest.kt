package tech.mmarca.openvitals.healthconnect

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.model.ExerciseData

class WatchRecordedWorkoutTest {
    private val end = Instant.parse("2026-12-22T10:00:00Z")

    private fun workout(clientRecordId: String?, minutes: Long = 15) = ExerciseData(
        id = "w",
        title = null,
        exerciseType = 56,
        startTime = end.minusSeconds(minutes * 60),
        endTime = end,
        durationMs = minutes * 60_000,
        source = "tech.mmarca.openwatch.debug",
        clientRecordId = clientRecordId,
    )

    @Test
    fun `a session OpenWatch wrote for its watch's workout is watch recorded`() {
        assertTrue(workout("wearos_workout_abc@salt").isWatchRecorded())
        assertFalse(workout("something_else").isWatchRecorded())
        assertFalse(workout(null).isWatchRecorded())
    }

    @Test
    fun `a watch's workout has its end as the recovery start, another session without a rest segment has none`() {
        assertEquals(end, recoveryWindowOf(workout("wearos_workout_abc"))!!.recoveryStart)
        assertNull(recoveryWindowOf(workout("manual_1")))
        assertNull(recoveryWindowOf(workout("wearos_workout_abc", minutes = 3)))
    }

    @Test
    fun `the unavailable reason follows the same stop as the window`() {
        assertEquals(
            tech.mmarca.healthcalculations.insights.HeartRateRecoveryUnavailable.NO_STOP_DETECTED,
            recoveryUnavailableOf(workout("manual_1"), null),
        )
        assertEquals(
            tech.mmarca.healthcalculations.insights.HeartRateRecoveryUnavailable.NO_HEART_RATE_AT_STOP,
            recoveryUnavailableOf(workout("wearos_workout_abc"), null),
        )
    }
}
