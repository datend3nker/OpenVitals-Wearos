package tech.mmarca.openvitals.openwatch

import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import tech.mmarca.openlink.OpenLinkFastingEvent
import tech.mmarca.openlink.OpenLinkFastingPlan
import tech.mmarca.openvitals.data.repository.contract.PlannerPreferences
import tech.mmarca.openvitals.features.planner.applyWatchEvent
import tech.mmarca.openvitals.features.planner.reminders.FastingReminderSettings
import tech.mmarca.openvitals.features.planner.watchPlan

/** The fasting plan to OpenWatch's watch and what the watch did with it back (OpenLink `fasting`). */
class OpenWatchSharedFasting @Inject constructor(
    private val planner: PlannerPreferences,
    private val reminders: FastingReminderSettings,
) {
    private sealed interface Step {
        data class Event(val event: OpenLinkFastingEvent) : Step
        data object Send : Step
    }

    /**
     * Runs until cancelled. One collector for both directions, so an event is on disk and
     * acknowledged before the plan it changed goes out; one that could not be kept stays on the
     * watch. The plan is sent on every change, and
     * again each time the app comes to the front, its windows having moved on.
     */
    suspend fun run(
        events: Flow<OpenLinkFastingEvent>,
        foreground: Flow<Boolean>,
        send: (OpenLinkFastingPlan) -> Unit,
        acknowledge: (String) -> Unit,
    ) {
        val changes = combine(
            planner.settings
                .map { listOf(it.fasting, it.activeFast, it.fastingAllowed, it.watchStopped, it.skipWindowsBefore) }
                .distinctUntilChanged(),
            foreground,
        ) { _, _ -> Step.Send }
        fun sendPlan() = send(planner.settings.value.watchPlan(Instant.now(), ZoneId.systemDefault()))
        merge<Step>(events.map { Step.Event(it) }, changes).collect { step ->
            when (step) {
                is Step.Event -> {
                    val kept = planner.updateDurably {
                        it.applyWatchEvent(step.event, Instant.now(), ZoneId.systemDefault())
                    }
                    if (kept) {
                        reminders.applyStoredConfig()
                        acknowledge(step.event.id)
                        // Also when nothing changed, as for a refused start: the watch is corrected.
                        sendPlan()
                    }
                }
                Step.Send -> sendPlan()
            }
        }
    }
}
