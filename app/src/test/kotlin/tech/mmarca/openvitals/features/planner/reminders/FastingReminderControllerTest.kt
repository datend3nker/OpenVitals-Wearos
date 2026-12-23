package tech.mmarca.openvitals.features.planner.reminders

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Test
import tech.mmarca.openvitals.core.reminders.hasNotificationPermission
import tech.mmarca.openvitals.data.repository.contract.PlannerPreferences
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.FastingSettings
import tech.mmarca.openvitals.domain.model.PlannerSettings
import tech.mmarca.openvitals.features.planner.FastingEventKind

class FastingReminderControllerTest {

    private val context = mockk<Context>()
    private val notifications = mockk<FastingReminderNotificationService>(relaxed = true)
    private val alarms = mockk<FastingReminderAlarmManager>(relaxed = true)
    // The default plan's eating window opens at this local time.
    private val now = LocalDateTime.of(2026, 3, 2, 10, 0).atZone(ZoneId.systemDefault()).toInstant()
    private val stored = MutableStateFlow(PlannerSettings())
    private val preferences = object : PlannerPreferences {
        override val settings = stored
        override fun update(transform: (PlannerSettings) -> PlannerSettings) {
            stored.value = transform(stored.value)
        }
        override fun updateDurably(transform: (PlannerSettings) -> PlannerSettings): Boolean {
            update(transform)
            return true
        }
    }
    private val controller = FastingReminderController(context, preferences, notifications, alarms)

    @Before
    fun setUp() {
        mockkStatic("tech.mmarca.openvitals.core.reminders.ReminderPlatformKt")
        every { hasNotificationPermission(context) } returns true
    }

    @After
    fun tearDown() = unmockkStatic("tech.mmarca.openvitals.core.reminders.ReminderPlatformKt")

    private fun plan(allowed: Boolean, reminders: Boolean) = PlannerSettings(
        fasting = FastingSettings(kind = FastingKind.WINDOW, remindersEnabled = reminders),
        fastingAllowed = allowed,
    )

    @Test
    fun `an alarm that rang is shown and the next one planned`() {
        stored.value = plan(allowed = true, reminders = true)

        controller.handleReminderAlarm(FastingEventKind.EATING_OPENS, at = now, now = now)

        verify { notifications.show(any()) }
        verify { alarms.schedule(any()) }
    }

    @Test
    fun `a stale alarm is not shown`() {
        stored.value = plan(allowed = true, reminders = true)

        controller.handleReminderAlarm(FastingEventKind.EATING_OPENS, at = now.minusSeconds(3 * 3600), now = now)

        verify(exactly = 0) { notifications.show(any()) }
        verify { alarms.schedule(any()) }
    }

    @Test
    fun `an alarm of a replaced plan is not shown`() {
        stored.value = plan(allowed = true, reminders = true)

        controller.handleReminderAlarm(FastingEventKind.EATING_OPENS, at = now.minusSeconds(600), now = now)

        verify(exactly = 0) { notifications.show(any()) }
    }

    @Test
    fun `a screened out plan stays silent`() {
        stored.value = plan(allowed = false, reminders = true)

        controller.handleReminderAlarm(FastingEventKind.EATING_OPENS, at = now, now = now)
        controller.applyStoredConfig()

        verify(exactly = 0) { notifications.show(any()) }
        verify(exactly = 0) { alarms.schedule(any()) }
        verify { alarms.cancel() }
    }
}
