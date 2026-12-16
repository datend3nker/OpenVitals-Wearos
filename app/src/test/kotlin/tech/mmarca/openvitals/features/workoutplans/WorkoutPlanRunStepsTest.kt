package tech.mmarca.openvitals.features.workoutplans

import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.PlannedExerciseStep
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.openvitals.domain.model.PlannedExerciseCompletion
import tech.mmarca.openvitals.domain.model.PlannedExercisePerformanceTarget
import tech.mmarca.openvitals.domain.model.PlannedExerciseStepData

class WorkoutPlanRunStepsTest {

    private val zone: ZoneId = ZoneId.of("Europe/Madrid")

    private fun runRow(km: String, fast: String = "", slow: String = "") = WorkoutPlanStepInput(
        kind = WorkoutPlanStepKind.ACTIVE,
        segmentType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_RUNNING,
        goalType = WorkoutPlanGoalType.DISTANCE,
        goalValueText = km,
        targetKind = if (fast.isNotEmpty() || slow.isNotEmpty()) WorkoutPlanTargetKind.PACE else WorkoutPlanTargetKind.NONE,
        paceFastText = fast,
        paceSlowText = slow,
    )

    private fun timedRow(seconds: String, kind: WorkoutPlanTargetKind, first: String = "", second: String = "") = WorkoutPlanStepInput(
        kind = WorkoutPlanStepKind.ACTIVE,
        segmentType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_RUNNING,
        goalType = WorkoutPlanGoalType.DURATION,
        goalValueText = seconds,
        targetKind = kind,
        paceFastText = if (kind == WorkoutPlanTargetKind.PACE) first else "",
        paceSlowText = if (kind == WorkoutPlanTargetKind.PACE) second else "",
        heartLowText = if (kind == WorkoutPlanTargetKind.HEART_RATE) first else "",
        heartHighText = if (kind == WorkoutPlanTargetKind.HEART_RATE) second else "",
    )

    private fun form(vararg rows: WorkoutPlanStepInput) = WorkoutPlanFormInput(
        titleText = "Tempo",
        startDateText = "2026-12-20",
        startTimeText = "7:30",
        durationMinutesText = "60",
        blocks = listOf(WorkoutPlanBlockInput(steps = rows.toList())),
    )

    @Test
    fun `kilometres are typed with a point or a comma and stay whole metres`() {
        assertEquals(2_000L, WorkoutPlanRunSteps.metresOf("2"))
        assertEquals(2_500L, WorkoutPlanRunSteps.metresOf("2,5"))
        assertEquals(1_609L, WorkoutPlanRunSteps.metresOf("1.609"))
        assertNull(WorkoutPlanRunSteps.metresOf("1.6091"))
        assertNull(WorkoutPlanRunSteps.metresOf("0.05"))
        assertNull(WorkoutPlanRunSteps.metresOf("1000"))
        assertNull(WorkoutPlanRunSteps.metresOf("two"))
        assertEquals("2", WorkoutPlanRunSteps.kmText(2_000))
        assertEquals("2.5", WorkoutPlanRunSteps.kmText(2_500))
        assertEquals("1.609", WorkoutPlanRunSteps.kmText(1_609))
    }

    @Test
    fun `a pace is minutes and two digits of seconds per km`() {
        assertEquals(255, WorkoutPlanRunSteps.paceSecondsOf("4:15"))
        assertEquals("4:05", WorkoutPlanRunSteps.paceText(245))
        assertNull(WorkoutPlanRunSteps.paceSecondsOf("4:5"))
        assertNull(WorkoutPlanRunSteps.paceSecondsOf("4:75"))
        assertNull(WorkoutPlanRunSteps.paceSecondsOf("1:00"))
        assertNull(WorkoutPlanRunSteps.paceSecondsOf("17:00"))
        assertEquals(240 to 299, WorkoutPlanRunSteps.paceRange("4:00", "4:59"))
        assertNull(WorkoutPlanRunSteps.paceRange("5:00", "4:00"))
    }

    @Test
    fun `a run step with a pace writes a distance and a speed target and reads back as it was`() {
        val row = runRow("3", "4:00", "4:59")

        val written = requireNotNull(form(row).toWriteRequest(zone, existingId = null)).blocks.single().steps.single()

        assertEquals(PlannedExerciseCompletion.DistanceMeters(3_000.0), written.completion)
        val speed = written.performanceTargets.single() as PlannedExercisePerformanceTarget.Speed
        assertEquals(1000.0 / 299, speed.minMetersPerSecond, 1e-9)
        assertEquals(1000.0 / 240, speed.maxMetersPerSecond, 1e-9)

        val back = written.toStepInput()
        assertEquals(WorkoutPlanGoalType.DISTANCE, back.goalType)
        assertEquals("3", back.goalValueText)
        assertEquals("4:00", back.paceFastText)
        assertEquals("4:59", back.paceSlowText)
        assertTrue(back.performanceTargets.isEmpty())
    }

    @Test
    fun `a run step without a pace writes no target`() {
        val written = requireNotNull(form(runRow("2")).toWriteRequest(zone, existingId = null)).blocks.single().steps.single()

        assertEquals(PlannedExerciseCompletion.DistanceMeters(2_000.0), written.completion)
        assertTrue(written.performanceTargets.isEmpty())
    }

    @Test
    fun `a distance another app wrote that is not whole metres stays a step this builder only keeps`() {
        val step = PlannedExerciseStepData(
            exerciseType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_RUNNING,
            exercisePhase = PlannedExerciseStep.EXERCISE_PHASE_ACTIVE,
            description = null,
            completion = PlannedExerciseCompletion.DistanceMeters(1_609.344),
        )

        assertEquals(WorkoutPlanStepKind.UNSUPPORTED, step.toStepInput().kind)
    }

    @Test
    fun `a pace is both fields or neither, a pace each, the fastest first`() {
        fun errors(row: WorkoutPlanStepInput) = validateWorkoutPlan(form(row)).map { it.kind }

        assertTrue(errors(runRow("2")).isEmpty())
        assertTrue(errors(runRow("2", "4:00", "4:59")).isEmpty())
        assertEquals(listOf(WorkoutPlanValidationErrorKind.STEP_PACE_INVALID), errors(runRow("2", "4:00", "")))
        assertEquals(listOf(WorkoutPlanValidationErrorKind.STEP_PACE_INVALID), errors(runRow("2", "5:00", "4:00")))
        assertEquals(listOf(WorkoutPlanValidationErrorKind.STEP_GOAL_INVALID), errors(runRow("0.01")))
    }

    @Test
    fun `a timed step holds a heart rate range and reads back as it was`() {
        val row = timedRow("300", WorkoutPlanTargetKind.HEART_RATE, "140", "155")

        val written = requireNotNull(form(row).toWriteRequest(zone, existingId = null)).blocks.single().steps.single()

        assertEquals(PlannedExerciseCompletion.DurationSeconds(300), written.completion)
        assertEquals(PlannedExercisePerformanceTarget.HeartRate(140.0, 155.0), written.performanceTargets.single())
        val back = written.toStepInput()
        assertEquals(WorkoutPlanTargetKind.HEART_RATE, back.targetKind)
        assertEquals("140", back.heartLowText)
        assertEquals("155", back.heartHighText)
        assertTrue(back.performanceTargets.isEmpty())
    }

    @Test
    fun `a timed step can hold a pace too, and a target the step cannot hold is not written`() {
        val pace = timedRow("300", WorkoutPlanTargetKind.PACE, "4:00", "4:59")
        val written = requireNotNull(form(pace).toWriteRequest(zone, existingId = null)).blocks.single().steps.single()
        assertTrue(written.performanceTargets.single() is PlannedExercisePerformanceTarget.Speed)
        assertEquals(WorkoutPlanTargetKind.PACE, written.toStepInput().targetKind)

        val reps = pace.copy(goalType = WorkoutPlanGoalType.REPETITIONS, goalValueText = "10")
        val repsWritten = requireNotNull(form(reps).toWriteRequest(zone, existingId = null)).blocks.single().steps.single()
        assertTrue(repsWritten.performanceTargets.isEmpty())
    }

    @Test
    fun `a heart rate is two whole beats within range, the lowest first, and only the chosen kind is checked`() {
        fun errors(row: WorkoutPlanStepInput) = validateWorkoutPlan(form(row)).map { it.kind }
        val invalid = listOf(WorkoutPlanValidationErrorKind.STEP_HEART_RATE_INVALID)

        assertTrue(errors(timedRow("300", WorkoutPlanTargetKind.HEART_RATE, "140", "155")).isEmpty())
        assertEquals(invalid, errors(timedRow("300", WorkoutPlanTargetKind.HEART_RATE, "155", "140")))
        assertEquals(invalid, errors(timedRow("300", WorkoutPlanTargetKind.HEART_RATE, "140", "")))
        assertEquals(invalid, errors(timedRow("300", WorkoutPlanTargetKind.HEART_RATE, "20", "100")))
        assertEquals(invalid, errors(timedRow("300", WorkoutPlanTargetKind.HEART_RATE, "100", "260")))
        assertTrue(errors(timedRow("300", WorkoutPlanTargetKind.NONE).copy(heartLowText = "x")).isEmpty())
    }

    @Test
    fun `what a pace means for a length`() {
        assertEquals(840L to 897L, WorkoutPlanRunSteps.secondsFor(3_000, 280, 299))
        assertEquals(1_003L to 1_071L, WorkoutPlanRunSteps.metresFor(300, 280, 299))
    }
}
