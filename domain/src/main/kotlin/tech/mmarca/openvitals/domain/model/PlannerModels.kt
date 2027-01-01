package tech.mmarca.openvitals.domain.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import tech.mmarca.healthcalculations.insights.ActivityLevel
import tech.mmarca.healthcalculations.insights.DietGoal
import tech.mmarca.healthcalculations.insights.DietOverrides
import tech.mmarca.healthcalculations.insights.FastingPlan
import tech.mmarca.healthcalculations.insights.FastingPreset
import tech.mmarca.healthcalculations.insights.PlannerHealthAnswers

/**
 * Everything the diet and fasting planner keeps, and nothing else does: the screening answers,
 * the chosen plan and the fasts. It stays on the phone. A later step sends the plan to the
 * watch from here.
 */
data class PlannerSettings(
    /** Null until the health questions were answered; nothing is planned before. */
    val answers: PlannerHealthAnswers? = null,
    /** Null until a goal was picked. */
    val goal: DietGoal? = null,
    val activity: ActivityLevel = ActivityLevel.SEDENTARY,
    /** Kept per goal, so numbers set for a loss never apply to a gain. */
    val overrides: Map<DietGoal, DietOverrides> = emptyMap(),
    val fasting: FastingSettings = FastingSettings(),
    val activeFast: ActiveFast? = null,
    /** Newest first, at most [MaxHistory]. */
    val history: List<FastRecord> = emptyList(),
    /**
     * What screening said the last time the planner could check it. A reminder runs in the
     * background, where weight and height may not be readable, so it asks this.
     */
    val fastingAllowed: Boolean = false,
    /** The watch turned its timer off; no plan goes there until the user starts or changes one. */
    val watchStopped: Boolean = false,
    /** A fast was ended inside a fasting window: the windows that began before this are over. */
    val skipWindowsBefore: Instant? = null,
    /** When a fast was last ended or discarded: a start the watch made before that is over. */
    val fastClosedAt: Instant? = null,
    /** When the plan's times last changed: what the watch did before was for other windows. */
    val planChangedAt: Instant? = null,
    /** The ids of the watch's actions already applied, newest last, at most [MaxWatchEvents]. */
    val appliedWatchEvents: List<String> = emptyList(),
    /** The day the current plan began; null without a plan, or for one older than this field. */
    val planStartedOn: LocalDate? = null,
) {
    fun overridesFor(goal: DietGoal): DietOverrides = overrides[goal] ?: DietOverrides()

    /** A diet goal or a fasting plan is set. */
    val hasPlan: Boolean get() = goal != null || fasting.kind != FastingKind.NONE

    /** These settings, changed from [before] on [today]: a first plan starts today, no plan has no start. */
    fun datingPlanFrom(before: PlannerSettings, today: LocalDate): PlannerSettings = when {
        !hasPlan -> copy(planStartedOn = null)
        !before.hasPlan -> copy(planStartedOn = today)
        else -> this
    }

    companion object {
        const val MaxHistory = 200
        const val MaxWatchEvents = 64
    }
}

enum class FastingKind { NONE, WINDOW, LOW_DAYS }

data class FastingSettings(
    val kind: FastingKind = FastingKind.NONE,
    val eatingStart: LocalTime = FastingPreset.DefaultEatingStart,
    val eatingEnd: LocalTime = FastingPreset.DefaultEatingStart.plusHours(10),
    val lowDays: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY),
    val remindersEnabled: Boolean = false,
    /** Weekdays whose window has its own times. */
    val dayTimes: Map<DayOfWeek, FastingPlan.EatingTimes> = emptyMap(),
) {
    /** The plan as the library knows it; null when none is chosen. */
    fun plan(): FastingPlan? = when (kind) {
        FastingKind.NONE -> null
        // Times that no longer fit together fall back to the usual window.
        FastingKind.WINDOW -> FastingPlan.DailyWindow.of(eatingStart, eatingEnd, dayTimes)
            ?: FastingPlan.DailyWindow.of(eatingStart, eatingEnd)
        FastingKind.LOW_DAYS -> FastingPlan.WeeklyLowDays.of(lowDays)
    }

    /** The preset the plan matches; null for a window of the user's own length. */
    fun preset(): FastingPreset? = when (val plan = plan()) {
        is FastingPlan.WeeklyLowDays -> FastingPreset.FIVE_TWO
        is FastingPlan.DailyWindow -> FastingPreset.entries.firstOrNull { preset ->
            val length = (preset.plan(plan.eatingStart) as? FastingPlan.DailyWindow)?.fastingLength
            DayOfWeek.entries.all { plan.fastingLengthOn(it) == length }
        }
        null -> null
    }

    /** The preset from the current window start, keeping the reminders. */
    fun withPreset(preset: FastingPreset): FastingSettings =
        when (val plan = preset.plan(eatingStart, lowDays)) {
            is FastingPlan.DailyWindow -> {
                // The own days keep their opening time and take the preset's length, if the week still fits.
                val moved = dayTimes.mapValues { (_, times) ->
                    FastingPlan.EatingTimes(times.start, times.start.plus(plan.eatingLength))
                }
                copy(
                    kind = FastingKind.WINDOW,
                    eatingStart = plan.eatingStart,
                    eatingEnd = plan.eatingEnd,
                    dayTimes = moved.takeIf {
                        FastingPlan.DailyWindow.isValidWeek(plan.eatingStart, plan.eatingEnd, it)
                    }.orEmpty(),
                )
            }
            is FastingPlan.WeeklyLowDays -> copy(kind = FastingKind.LOW_DAYS)
            null -> this
        }
}

/** A fast the user started and has not ended. */
data class ActiveFast(val start: Instant, val target: Duration) {
    val goalAt: Instant get() = start.plus(target)
}

/** A fast that ended. [completed] is false when it was broken before its goal. */
data class FastRecord(val start: Instant, val end: Instant, val target: Duration) {
    val length: Duration get() = Duration.between(start, end)
    val completed: Boolean get() = length >= target
}
