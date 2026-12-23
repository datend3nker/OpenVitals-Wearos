package tech.mmarca.openvitals.features.planner.reminders

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.openvitals.core.reminders.hasNotificationPermission
import tech.mmarca.openvitals.data.repository.contract.PlannerPreferences
import tech.mmarca.openvitals.domain.model.PlannerSettings
import tech.mmarca.openvitals.features.planner.FastingEvent
import tech.mmarca.openvitals.features.planner.FastingEventKind
import tech.mmarca.openvitals.features.planner.nextFastingEvent

/** A reminder this late is about a moment long gone and is not shown. */
private val MaxDelay: Duration = Duration.ofHours(2)

/** Whether fasting may be announced at all: chosen, asked for, and not screened out. */
internal fun PlannerSettings.remindsAboutFasting(): Boolean =
    fastingAllowed && fasting.remindersEnabled && fasting.plan() != null

@Singleton
class FastingReminderController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val planner: PlannerPreferences,
    private val notifications: FastingReminderNotificationService,
    private val alarms: FastingReminderAlarmManager,
) : FastingReminderSettings {

    // Screening, the planner and the watch re-plan from different threads.
    @Synchronized
    override fun applyStoredConfig() = schedule(Instant.now())

    /** The alarm for [kind] at [at] rang. */
    fun handleReminderAlarm(kind: FastingEventKind, at: Instant, now: Instant = Instant.now()) {
        val settings = planner.settings.value
        // An alarm already on its way may belong to a plan or a timer that has since been replaced.
        val planned = settings.nextFastingEvent(at.minusMillis(1), ZoneId.systemDefault())
        val current = planned?.kind == kind && planned.at.toEpochMilli() == at.toEpochMilli()
        if (current && settings.remindsAboutFasting() && hasNotificationPermission(context) &&
            Duration.between(at, now) < MaxDelay
        ) {
            notifications.show(FastingEvent(kind, at))
        }
        // From the event, not the clock: an early alarm must not be planned a second time.
        schedule(maxOf(now, at))
    }

    private fun schedule(after: Instant) {
        val settings = planner.settings.value
        val event = settings
            .takeIf { it.remindsAboutFasting() && hasNotificationPermission(context) }
            ?.nextFastingEvent(after, ZoneId.systemDefault())
        if (event == null) {
            alarms.cancel()
            if (!settings.remindsAboutFasting()) notifications.cancel()
        } else {
            alarms.schedule(event)
        }
    }
}
