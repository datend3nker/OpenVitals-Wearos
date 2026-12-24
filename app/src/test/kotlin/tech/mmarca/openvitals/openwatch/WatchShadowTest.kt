package tech.mmarca.openvitals.openwatch

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.ExerciseRouteData
import tech.mmarca.healthcalculations.model.ExerciseRoutePoint
import tech.mmarca.healthcalculations.model.ExerciseRouteStatus
import tech.mmarca.healthcalculations.model.ExerciseSessionRecord

class WatchShadowTest {
    private val start = Instant.parse("2026-05-01T08:00:00Z")

    /** A run north, a fix every 10 s and 33 m. */
    private fun run(route: ExerciseRouteData = ExerciseRouteData(ExerciseRouteStatus.DATA, points())) = ExerciseData(
        id = "run",
        title = null,
        exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        startTime = start,
        endTime = start.plusSeconds(300),
        durationMs = 300_000,
        source = "test",
        totalDistanceMeters = 1000.0,
        route = route,
    )

    private fun points() = (0..30).map {
        ExerciseRoutePoint(start.plusSeconds(it * 10L), 50.0 + it * 0.0003, 8.0, 100.0, null, null)
    }

    @Test
    fun `a run with its route becomes a reference the contract takes`() {
        val shadow = shadowOf(run(), emptyList(), weightKg = 70.0, zone = ZoneOffset.UTC)!!

        assertEquals("2026-05-01", shadow.label)
        assertEquals(1000, shadow.distanceMeters)
        assertEquals(300, shadow.durationSeconds)
        assertEquals(shadow.pointDistanceMeters.size, shadow.pointPowerWatts.size)
        assertNotNull(shadow.valid())
    }

    @Test
    fun `a workout whose route cannot be read gives none`() {
        assertNull(shadowOf(run(ExerciseRouteData(ExerciseRouteStatus.CONSENT_REQUIRED)), emptyList(), 70.0))
    }

    @Test
    fun `the target is a percent or seconds over the whole distance`() {
        val shadow = shadowOf(run(), emptyList(), null)!!.copy(distanceMeters = 5000, durationSeconds = 1500)

        assertEquals(5, shadow.withTarget(ShadowTargetUnit.PERCENT, 5).targetImprovementPercent)
        assertEquals(50, shadow.withTarget(ShadowTargetUnit.SECONDS_PER_KM, 10).targetImprovementSeconds)
        assertNull(shadow.withTarget(ShadowTargetUnit.PERCENT, 0).targetImprovementPercent)
        assertNotNull(shadow.withTarget(ShadowTargetUnit.PERCENT, 99).valid())
    }
}
