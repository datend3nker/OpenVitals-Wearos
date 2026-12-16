package tech.mmarca.openvitals.openwatch

import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.PlannedExerciseStep
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tech.mmarca.openvitals.domain.model.PlannedExerciseBlockData
import tech.mmarca.openvitals.domain.model.PlannedExerciseCompletion
import tech.mmarca.openvitals.domain.model.PlannedExerciseData
import tech.mmarca.openvitals.domain.model.PlannedExercisePerformanceTarget
import tech.mmarca.openvitals.domain.model.PlannedExerciseStepData
import tech.mmarca.openvitals.domain.model.restPlanStep

class WatchPlansTest {

    private val clock = Clock.fixed(Instant.parse("2026-12-16T10:00:00Z"), ZoneId.of("UTC"))

    private fun run(meters: Double, fast: Int? = null, slow: Int? = null) = PlannedExerciseStepData(
        exerciseType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_RUNNING,
        exercisePhase = PlannedExerciseStep.EXERCISE_PHASE_ACTIVE,
        description = null,
        completion = PlannedExerciseCompletion.DistanceMeters(meters),
        performanceTargets = if (fast != null && slow != null) {
            listOf(PlannedExercisePerformanceTarget.Speed(1000.0 / slow, 1000.0 / fast))
        } else {
            emptyList()
        },
    )

    private fun reps() = PlannedExerciseStepData(
        exerciseType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_SQUAT,
        exercisePhase = PlannedExerciseStep.EXERCISE_PHASE_ACTIVE,
        description = null,
        completion = PlannedExerciseCompletion.Repetitions(12),
    )

    private fun plan(
        title: String?,
        vararg blocks: PlannedExerciseBlockData,
        start: String = "2026-12-20T07:00:00Z",
        done: Boolean = false,
    ) = PlannedExerciseData(
        id = title.orEmpty() + start,
        title = title,
        exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        startTime = Instant.parse(start),
        endTime = Instant.parse(start).plusSeconds(3_600),
        startZoneOffset = ZoneOffset.UTC,
        hasExplicitTime = true,
        completedExerciseSessionId = if (done) "session" else null,
        notes = null,
        blockCount = blocks.size,
        source = "test",
        blocks = blocks.toList(),
    )

    private fun block(rounds: Int, vararg steps: PlannedExerciseStepData) = PlannedExerciseBlockData(rounds, null, steps.toList())

    @Test
    fun `the user's run, two easy km, two rounds of three at 4 then two easy, is one plan of steps`() {
        val plan = plan(
            "Tempo",
            block(1, run(2_000.0)),
            block(2, run(3_000.0, 240, 299), run(2_000.0)),
        )

        assertEquals("steps:d2000:d3000p240-299:d2000:d3000p240-299:d2000", WatchPlans.goalOf(plan))
    }

    @Test
    fun `a rest is a time and a time can hold a pace`() {
        val timed = PlannedExerciseStepData(
            exerciseType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_RUNNING,
            exercisePhase = PlannedExerciseStep.EXERCISE_PHASE_ACTIVE,
            description = null,
            completion = PlannedExerciseCompletion.DurationSeconds(600),
            performanceTargets = listOf(PlannedExercisePerformanceTarget.Speed(1000.0 / 330, 1000.0 / 300)),
        )

        assertEquals("steps:t600p300-330:t90:d1000", WatchPlans.goalOf(plan("Mix", block(1, timed, restPlanStep(90), run(1_000.0)))))
    }

    @Test
    fun `a time or a distance can hold a heart rate, a pace wins over it, a rest and a half beat hold none`() {
        fun step(completion: PlannedExerciseCompletion, vararg targets: PlannedExercisePerformanceTarget) = PlannedExerciseStepData(
            exerciseType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_RUNNING,
            exercisePhase = PlannedExerciseStep.EXERCISE_PHASE_ACTIVE,
            description = null,
            completion = completion,
            performanceTargets = targets.toList(),
        )
        val heart = PlannedExercisePerformanceTarget.HeartRate(140.0, 155.0)
        val timed = step(PlannedExerciseCompletion.DurationSeconds(300), heart)
        val far = step(PlannedExerciseCompletion.DistanceMeters(3_000.0), heart)
        val both = step(PlannedExerciseCompletion.DurationSeconds(300), PlannedExercisePerformanceTarget.Speed(1000.0 / 299, 1000.0 / 240), heart)
        val half = step(PlannedExerciseCompletion.DurationSeconds(300), PlannedExercisePerformanceTarget.HeartRate(140.5, 155.0))

        assertEquals("steps:t300h140-155:d3000h140-155", WatchPlans.goalOf(plan("Puls", block(1, timed, far))))
        assertEquals("steps:t300p240-299", WatchPlans.goalOf(plan("Beides", block(1, both))))
        assertEquals("steps:t300", WatchPlans.goalOf(plan("Halb", block(1, half))))
    }

    @Test
    fun `a plan with a step that is no distance or time is not a run`() {
        assertNull(WatchPlans.goalOf(plan("Legs", block(3, reps()))))
        assertNull(WatchPlans.goalOf(plan("Mixed", block(1, run(1_000.0), reps()))))
        assertNull(WatchPlans.goalOf(plan("Empty")))
    }

    @Test
    fun `a plan the watch could not take is not offered`() {
        val tooMany = plan("Long", block(21, run(500.0)))
        val twenty = plan("Twenty", block(20, run(500.0)))

        assertNull(WatchPlans.goalOf(tooMany))
        assertEquals(20, WatchPlans.goalOf(twenty)!!.removePrefix("steps:").split(':').size)
        assertNull(WatchPlans.goalOf(plan("Far", block(1, run(2_000_000.0)))))
        assertNull(WatchPlans.goalOf(plan("Odd", block(1, run(1_609.344)))))
    }

    @Test
    fun `what is to do comes first, nearest first, then what was done, newest first, a name once, at most eight`() {
        val offers = WatchPlans.offers(
            listOf(
                plan("Old", block(1, run(1_000.0)), start = "2026-11-01T07:00:00Z", done = true),
                plan("Later", block(1, run(1_000.0)), start = "2026-12-24T07:00:00Z"),
                plan("Today", block(1, run(1_000.0)), start = "2026-12-16T18:00:00Z"),
                plan("Older", block(1, run(1_000.0)), start = "2026-10-01T07:00:00Z", done = true),
                plan("Later", block(1, run(2_000.0)), start = "2026-12-30T07:00:00Z"),
                plan("Legs", block(1, reps())),
                plan(null, block(1, run(1_000.0))),
            ),
            clock,
        )

        assertEquals(listOf("Today", "Later", "Old", "Older"), offers.plans.map { it.name })
        assertEquals("steps:d1000", offers.plans.first().goal)
    }

    @Test
    fun `a long title is cut to what the watch shows`() {
        val offers = WatchPlans.offers(listOf(plan("A very long title for a short run indeed", block(1, run(1_000.0)))), clock)

        assertEquals("A very long title for a", offers.plans.single().name)
    }

    @Test
    fun `a plan goes with the workout type it is for`() {
        val offers = WatchPlans.offers(listOf(plan("Run", block(1, run(1_000.0)))), clock)

        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, offers.plans.single().exerciseType)
    }
}
