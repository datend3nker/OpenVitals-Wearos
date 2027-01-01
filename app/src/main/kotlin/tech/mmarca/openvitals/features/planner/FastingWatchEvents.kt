package tech.mmarca.openvitals.features.planner

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.FastingPhase
import tech.mmarca.healthcalculations.insights.FastingPlan
import tech.mmarca.healthcalculations.insights.stateAt
import tech.mmarca.openlink.OpenLinkFastingAction
import tech.mmarca.openlink.OpenLinkFastingEvent
import tech.mmarca.openlink.OpenLinkFastingPlan
import tech.mmarca.openlink.OpenLinkFastingWindow
import tech.mmarca.openvitals.domain.model.FastRecord
import tech.mmarca.openvitals.domain.model.PlannerSettings

/** A start older than the longest window a watch may show is history, not a running fast. */
private val MaxStartAge: Duration = Duration.ofHours(48)

/**
 * What the watch did with the timer, applied once by the event's id. The watch's clock may run
 * ahead, so no time lies after [now].
 */
fun PlannerSettings.applyWatchEvent(
    event: OpenLinkFastingEvent,
    now: Instant,
    zone: ZoneId,
): PlannerSettings {
    if (event.id in appliedWatchEvents) return this
    val at = minOf(Instant.ofEpochMilli(event.atMillis), now)
    val applied = when (event.action) {
        OpenLinkFastingAction.START -> startedOnWatch(at, now, zone)
        OpenLinkFastingAction.BREAK -> brokenOnWatch(at, zone)
        // Off until a new plan: whatever ran is ended, and nothing is sent back.
        // A stop older than the running fast was for an earlier one.
        OpenLinkFastingAction.STOP ->
            if (activeFast?.start?.isAfter(at) == true || planChangedAfter(at)) {
                brokenOnWatch(at, zone)
            } else {
                brokenOnWatch(at, zone).copy(watchStopped = true)
            }
    }
    return applied.copy(
        appliedWatchEvents = (appliedWatchEvents + event.id).takeLast(PlannerSettings.MaxWatchEvents),
    )
}

private fun PlannerSettings.startedOnWatch(at: Instant, now: Instant, zone: ZoneId): PlannerSettings {
    // Screening holds for the watch's button too.
    if (!fastingAllowed || Duration.between(at, now) > MaxStartAge) return this
    if (fastClosedAt?.isAfter(at) == true || history.any { it.end > at }) return this
    return startFast(at, zone)
}

private fun PlannerSettings.planChangedAfter(at: Instant): Boolean = planChangedAt?.isAfter(at) == true

/** Ends the running fast, or the fast of the fasting window the watch was showing. */
private fun PlannerSettings.brokenOnWatch(at: Instant, zone: ZoneId): PlannerSettings {
    val active = activeFast
    if (active != null) return if (at < active.start) this else endFast(at, zone)
    // Without a timer the window is worked out from the plan, which must be the one the watch had.
    if (planChangedAfter(at)) return this
    val plan = fasting.plan() as? FastingPlan.DailyWindow ?: return this
    val state = plan.stateAt(at, zone)
    val over = skipWindowsBefore?.let { state.since < it } ?: false
    if (!fastingAllowed || state.phase != FastingPhase.FASTING || over) return this
    val skipped = skippingWindowAt(at, zone)
    if (Duration.between(state.since, at) < Duration.ofMinutes(1)) return skipped
    return skipped.withRecord(FastRecord(state.since, at, plan.fastingLengthOn(state.since.minusSeconds(1).atZone(zone).dayOfWeek)))
}

/**
 * The plan as the watch is to show it: the running fast and the fasting windows to come, as
 * fixed times, so the watch runs on without the phone. Empty, which clears the watch, when
 * fasting is not offered, was stopped there, or has no daily window (5:2 has no times to show).
 * No food, weight or health figure goes with it.
 */
fun PlannerSettings.watchPlan(now: Instant, zone: ZoneId): OpenLinkFastingPlan {
    val plan = fasting.plan() as? FastingPlan.DailyWindow
    if (plan == null || !fastingAllowed || watchStopped) return OpenLinkFastingPlan.EMPTY
    val windows = mutableListOf<OpenLinkFastingWindow>()
    var freeFrom = skipWindowsBefore ?: Instant.EPOCH
    activeFast?.let {
        windows += OpenLinkFastingWindow(it.start.toEpochMilli(), it.goalAt.toEpochMilli())
        freeFrom = maxOf(freeFrom, it.goalAt)
    }
    var at = now
    while (windows.size < OpenLinkFastingPlan.MAX_WINDOWS) {
        val state = plan.stateAt(at, zone)
        if (state.phase == FastingPhase.FASTING && state.since >= freeFrom) {
            windows += OpenLinkFastingWindow(state.since.toEpochMilli(), state.until.toEpochMilli())
        }
        at = state.until
    }
    val meals = if (fasting.remindersEnabled) windows.map { it.endMillis }.filter { it > now.toEpochMilli() } else emptyList()
    return OpenLinkFastingPlan(
        windows = windows,
        label = fasting.preset()?.label().orEmpty(),
        mealReminderMillis = meals,
    )
}
