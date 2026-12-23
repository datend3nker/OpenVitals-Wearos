package tech.mmarca.openvitals.features.planner

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.FastingPhase
import tech.mmarca.healthcalculations.insights.FastingPlan
import tech.mmarca.healthcalculations.insights.stateAt
import tech.mmarca.openvitals.domain.model.ActiveFast
import tech.mmarca.openvitals.domain.model.FastRecord
import tech.mmarca.openvitals.domain.model.PlannerSettings

/** Starts a fast of the plan's length. Without a daily window there is nothing to time. */
fun PlannerSettings.startFast(start: Instant): PlannerSettings {
    val plan = fasting.plan() as? FastingPlan.DailyWindow ?: return this
    if (activeFast != null) return this
    return copy(activeFast = ActiveFast(start, plan.fastingLength))
}

/** Ends the running fast and keeps it in the history. */
fun PlannerSettings.endFast(end: Instant): PlannerSettings {
    val active = activeFast ?: return this
    // Under a minute is a mis-tap, not a fast.
    if (Duration.between(active.start, end) < Duration.ofMinutes(1)) return discardFast()
    val record = FastRecord(active.start, end, active.target)
    return copy(activeFast = null, history = (listOf(record) + history).take(PlannerSettings.MaxHistory))
}

/** Drops the running fast without a record. */
fun PlannerSettings.discardFast(): PlannerSettings = copy(activeFast = null)

fun PlannerSettings.deleteRecord(record: FastRecord): PlannerSettings = copy(history = history - record)

enum class FastingEventKind { GOAL_REACHED, EATING_OPENS, EATING_CLOSES, LOW_DAY }

data class FastingEvent(val kind: FastingEventKind, val at: Instant)

/** When a 5:2 low-energy day is announced. */
val LowDayReminderTime: LocalTime = LocalTime.of(8, 0)

/**
 * The next thing worth a reminder after [after]. While a fast runs, its goal comes first: an
 * eating window that opens on the clock before then is not announced.
 */
fun PlannerSettings.nextFastingEvent(after: Instant, zone: ZoneId): FastingEvent? {
    val plan = fasting.plan() ?: return null
    val active = activeFast
    if (active != null && active.goalAt > after) {
        return FastingEvent(FastingEventKind.GOAL_REACHED, active.goalAt)
    }
    return when (plan) {
        is FastingPlan.DailyWindow -> {
            val state = plan.stateAt(after, zone)
            val kind = if (state.next == FastingPhase.FASTING) {
                FastingEventKind.EATING_CLOSES
            } else {
                FastingEventKind.EATING_OPENS
            }
            FastingEvent(kind, state.until)
        }
        is FastingPlan.WeeklyLowDays -> {
            val today = after.atZone(zone).toLocalDate()
            (0L..7L).asSequence()
                .map { today.plusDays(it) }
                .filter { it.dayOfWeek in plan.lowDays }
                .map { it.atTime(LowDayReminderTime).atZone(zone).toInstant() }
                .firstOrNull { it > after }
                ?.let { FastingEvent(FastingEventKind.LOW_DAY, it) }
        }
    }
}
