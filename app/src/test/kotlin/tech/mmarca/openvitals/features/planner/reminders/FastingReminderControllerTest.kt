package tech.mmarca.openvitals.features.planner.reminders

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import java.time.Instant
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
    private val asked = PlannerSettings(
        fasting = FastingSettings(kind = FastingKind.WINDOW, remindersEnabled = true),
        fastingAllowed = true,
    )
    private val stored = MutableStateFlow(asked)
    private val preferences = object : PlannerPreferences {
        override val settings = stored
        override fun update(transform: (PlannerSettings) -> PlannerSettings) {
            stored.value = transform(stored.value)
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

    @Test
    fun `an alarm that rang is shown and the next one planned`() {
        controller.handleReminderAlarm(FastingEventKind.EATING_OPENS, Instant.now())

        verify { notifications.show(any()) }
        verify { alarms.schedule(any()) }
    }

    @Test
    fun `a stale alarm is not shown`() {
        controller.handleReminderAlarm(FastingEventKind.EATING_OPENS, Instant.now().minusSeconds(3 * 3600))

        verify(exactly = 0) { notifications.show(any()) }
        verify { alarms.schedule(any()) }
    }

    @Test
    fun `a screened out plan stays silent`() {
        stored.value = asked.copy(fastingAllowed = false)

        controller.handleReminderAlarm(FastingEventKind.EATING_OPENS, Instant.now())
        controller.applyStoredConfig()

        verify(exactly = 0) { notifications.show(any()) }
        verify(exactly = 0) { alarms.schedule(any()) }
        verify { alarms.cancel() }
    }
}
