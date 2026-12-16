package tech.mmarca.openvitals.openwatch

import java.time.Clock
import java.time.LocalDate
import tech.mmarca.openlink.OpenLinkPlan
import tech.mmarca.openlink.OpenLinkPlans
import tech.mmarca.openvitals.domain.model.PlannedExerciseCompletion
import tech.mmarca.openvitals.domain.model.PlannedExerciseData
import tech.mmarca.openvitals.domain.model.PlannedExercisePerformanceTarget
import tech.mmarca.openvitals.domain.model.PlannedExerciseStepData
import tech.mmarca.openvitals.domain.model.isRestStep
import tech.mmarca.openvitals.features.workoutplans.WorkoutPlanRunSteps

/**
 * The plans OpenWatch hands to a watch to run without the phone (OpenLink `plans`, openlink/docs/spec.md):
 * the workout plans that are runs, every step a distance or a time, with a pace to hold where a step has a
 * speed target. A plan with a step of reps, steps, energy or anything else is not a run and stays here.
 */
internal object WatchPlans {

    private const val MAX_STEPS = 20
    private const val MAX_SECONDS = 86_400L

    /**
     * The goal id of [plan] as a plan of steps (`steps:d2000:d3000p240-299:t300h140-155:d2000`), blocks unrolled by their
     * rounds, or null when it is not a run the watch can take: no step, a step the watch cannot run, or
     * more than 20 steps once unrolled.
     */
    fun goalOf(plan: PlannedExerciseData): String? {
        val steps = buildList {
            for (block in plan.blocks) {
                repeat(block.repetitions.coerceAtLeast(1)) {
                    for (step in block.steps) {
                        add(tokenOf(step) ?: return null)
                        if (size > MAX_STEPS) return null
                    }
                }
            }
        }
        return steps.takeIf { it.isNotEmpty() }?.joinToString(separator = ":", prefix = "steps:")
    }

    /**
     * What to hand over: the runs among [plans], those still to do (today first, then later ones, nearest first),
     * then the done ones, newest first, a name once, at most [OpenLinkPlans.MAX_PLANS].
     */
    fun offers(plans: List<PlannedExerciseData>, clock: Clock): OpenLinkPlans {
        val today = LocalDate.now(clock)
        fun dayOf(plan: PlannedExerciseData) = plan.startTime.atZone(plan.startZoneOffset ?: clock.zone).toLocalDate()
        val ordered = plans.sortedWith(
            compareBy<PlannedExerciseData> { it.completedExerciseSessionId != null || dayOf(it).isBefore(today) }
                .thenBy { if (it.completedExerciseSessionId != null || dayOf(it).isBefore(today)) -it.startTime.toEpochMilli() else it.startTime.toEpochMilli() },
        )
        return OpenLinkPlans(
            ordered.mapNotNull { plan ->
                val name = plan.title?.trim()?.take(OpenLinkPlan.MAX_NAME_CHARS)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                OpenLinkPlan(name, goalOf(plan) ?: return@mapNotNull null, plan.exerciseType)
            },
        ).valid()
    }

    private fun tokenOf(step: PlannedExerciseStepData): String? {
        val completion = step.completion
        val amount = when {
            completion is PlannedExerciseCompletion.DistanceMeters && !step.isRestStep() ->
                "d" + (completion.meters.takeIf { it == Math.rint(it) && it >= 1.0 && it <= WorkoutPlanRunSteps.MAX_METRES }?.toLong() ?: return null)
            completion is PlannedExerciseCompletion.DurationSeconds ->
                "t" + (completion.seconds.takeIf { it in 1..MAX_SECONDS } ?: return null)
            else -> return null
        }
        val speed = step.performanceTargets.filterIsInstance<PlannedExercisePerformanceTarget.Speed>().firstOrNull()
        val pace = speed?.takeUnless { step.isRestStep() }?.let(WorkoutPlanRunSteps::paceOf)
        if (pace != null) return amount + "p%03d-%03d".format(pace.first, pace.second)
        // A pace to hold wins over a heart rate: a step holds one.
        val heart = step.performanceTargets.filterIsInstance<PlannedExercisePerformanceTarget.HeartRate>().firstOrNull()
            ?.takeUnless { step.isRestStep() }?.let(WorkoutPlanRunSteps::heartOf)
        return if (heart != null) amount + "h${heart.first}-${heart.second}" else amount
    }
}
