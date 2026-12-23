package tech.mmarca.openvitals.features.planner

import com.google.common.truth.Truth.assertThat
import io.mockk.mockk
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import tech.mmarca.openlink.OpenLinkFastingAction
import tech.mmarca.openlink.OpenLinkFastingEvent
import tech.mmarca.openlink.OpenLinkFastingPlan
import tech.mmarca.openlink.OpenLinkFastingWindow
import tech.mmarca.openvitals.data.repository.contract.PlannerPreferences
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.FastingSettings
import tech.mmarca.openvitals.domain.model.PlannerSettings
import tech.mmarca.openvitals.openwatch.OpenWatchSharedFasting

class FastingWatchTest {

    private val zone = ZoneOffset.UTC

    private fun at(day: Int, hour: Int, minute: Int = 0): Instant =
        LocalDateTime.of(2026, 3, day, hour, minute).toInstant(zone)

    private fun window(day: Int, fromHour: Int, toDay: Int, toHour: Int) =
        OpenLinkFastingWindow(at(day, fromHour).toEpochMilli(), at(toDay, toHour).toEpochMilli())

    /** 16:8, eating 10:00 to 18:00. */
    private val settings = PlannerSettings(
        fasting = FastingSettings(
            kind = FastingKind.WINDOW,
            eatingStart = LocalTime.of(10, 0),
            eatingEnd = LocalTime.of(18, 0),
        ),
        fastingAllowed = true,
    )

    private fun event(action: OpenLinkFastingAction, at: Instant, id: String = "e1") =
        OpenLinkFastingEvent(id, action, at.toEpochMilli())

    private fun PlannerSettings.apply(action: OpenLinkFastingAction, at: Instant, id: String = "e1") =
        applyWatchEvent(event(action, at, id), now = at, zone = zone)

    @Test
    fun `the plan is the current and coming fasting windows`() {
        val plan = settings.watchPlan(at(2, 20), zone)

        assertThat(plan.windows).hasSize(OpenLinkFastingPlan.MAX_WINDOWS)
        assertThat(plan.windows.take(2)).containsExactly(window(2, 18, 3, 10), window(3, 18, 4, 10)).inOrder()
        assertThat(plan.label).isEqualTo("16:8")
        assertThat(plan.mealReminderMillis).isEmpty()
        assertThat(plan.valid()).isEqualTo(plan)
    }

    @Test
    fun `a running fast comes first and nothing overlaps it`() {
        val plan = settings.startFast(at(2, 22)).watchPlan(at(3, 9), zone)

        assertThat(plan.windows.take(2)).containsExactly(window(2, 22, 3, 14), window(3, 18, 4, 10)).inOrder()
    }

    @Test
    fun `meal reminders are the window ends when reminders are on`() {
        val plan = settings.copy(fasting = settings.fasting.copy(remindersEnabled = true)).watchPlan(at(2, 20), zone)

        assertThat(plan.mealReminderMillis.first()).isEqualTo(at(3, 10).toEpochMilli())
    }

    @Test
    fun `nothing goes to the watch when screened out, stopped or without a window`() {
        val lowDays = settings.copy(fasting = FastingSettings(kind = FastingKind.LOW_DAYS))

        val plans = listOf(settings.copy(fastingAllowed = false), settings.copy(watchStopped = true), lowDays)
            .map { it.watchPlan(at(2, 20), zone) }

        assertThat(plans).containsExactlyElementsIn(List(3) { OpenLinkFastingPlan.EMPTY })
    }

    @Test
    fun `a start on the watch starts the timer once`() {
        val started = settings.apply(OpenLinkFastingAction.START, at(2, 19))
        val again = started.endFast(at(2, 20), zone).apply(OpenLinkFastingAction.START, at(2, 19))

        assertThat(started.activeFast?.start).isEqualTo(at(2, 19))
        assertThat(again.activeFast).isNull()
    }

    @Test
    fun `screening holds for the watch's start button`() {
        val after = settings.copy(fastingAllowed = false).apply(OpenLinkFastingAction.START, at(2, 19))

        assertThat(after.activeFast).isNull()
        assertThat(after.appliedWatchEvents).containsExactly("e1")
    }

    @Test
    fun `a break of the window on the watch is kept and the window not sent again`() {
        val after = settings.apply(OpenLinkFastingAction.BREAK, at(3, 7))

        assertThat(after.history.single().start).isEqualTo(at(2, 18))
        assertThat(after.history.single().completed).isFalse()
        assertThat(after.watchPlan(at(3, 7), zone).windows.first()).isEqualTo(window(3, 18, 4, 10))
    }

    @Test
    fun `ending on the phone inside a window also drops it from the plan`() {
        val after = settings.startFast(at(2, 19)).endFast(at(3, 7), zone)

        assertThat(after.watchPlan(at(3, 7), zone).windows.first()).isEqualTo(window(3, 18, 4, 10))
    }

    @Test
    fun `a stop ends the fast and keeps the watch quiet until a new start`() {
        val stopped = settings.startFast(at(2, 18)).apply(OpenLinkFastingAction.STOP, at(3, 7))

        assertThat(stopped.activeFast).isNull()
        assertThat(stopped.history).hasSize(1)
        assertThat(stopped.watchPlan(at(3, 7), zone)).isEqualTo(OpenLinkFastingPlan.EMPTY)
        assertThat(stopped.startFast(at(3, 18)).watchStopped).isFalse()
    }

    @Test
    fun `a start from before a discard does not come back`() {
        val discarded = settings.startFast(at(2, 19)).discardFast(at(2, 20), zone)

        val after = discarded.applyWatchEvent(event(OpenLinkFastingAction.START, at(2, 19, 5)), at(2, 21), zone)

        assertThat(after.activeFast).isNull()
    }

    @Test
    fun `a stop from before the running fast leaves it on the watch`() {
        val running = settings.startFast(at(2, 20))

        val after = running.applyWatchEvent(event(OpenLinkFastingAction.STOP, at(2, 19)), at(2, 21), zone)

        assertThat(after.activeFast).isEqualTo(running.activeFast)
        assertThat(after.watchStopped).isFalse()
    }

    @Test
    fun `what the watch did before the times changed does not touch the new plan`() {
        val changed = settings.copy(planChangedAt = at(3, 8))

        val broken = changed.applyWatchEvent(event(OpenLinkFastingAction.BREAK, at(3, 7)), at(3, 9), zone)
        val stopped = changed.applyWatchEvent(event(OpenLinkFastingAction.STOP, at(3, 7)), at(3, 9), zone)

        assertThat(broken.history).isEmpty()
        assertThat(stopped.watchStopped).isFalse()
    }

    @Test
    fun `an event is kept and acknowledged before the plan it changed is sent`() = runTest {
        val stored = MutableStateFlow(settings)
        val preferences = object : PlannerPreferences {
            override val settings = stored
            override fun update(transform: (PlannerSettings) -> PlannerSettings) {
                stored.value = transform(stored.value)
            }
            override fun updateDurably(transform: (PlannerSettings) -> PlannerSettings): Boolean {
                update(transform)
                return true
            }
        }
        val log = mutableListOf<String>()
        val events = flow {
            kotlinx.coroutines.delay(1)
            emit(event(OpenLinkFastingAction.STOP, at(2, 20)))
        }

        val job = launch {
            OpenWatchSharedFasting(preferences, mockk(relaxed = true)).run(
                events = events,
                foreground = flowOf(true),
                send = { log += if (it.isEmpty) "empty" else "plan" },
                acknowledge = { log += "ack ${stored.value.watchStopped}" },
            )
        }
        testScheduler.advanceTimeBy(10)
        runCurrent()
        job.cancel()

        assertThat(log).containsExactly("plan", "ack true", "empty", "empty").inOrder()
    }
}
