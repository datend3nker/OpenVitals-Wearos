package tech.mmarca.openvitals.features.planner

import com.google.common.truth.Truth.assertThat
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.insights.FastingPlan
import tech.mmarca.healthcalculations.insights.FastingPreset
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.FastingSettings
import tech.mmarca.openvitals.domain.model.PlannerSettings

class FastingTimerTest {

    private val zone = ZoneOffset.UTC

    // 2026-03-02 was a Monday.
    private fun at(day: Int, hour: Int, minute: Int = 0): Instant =
        LocalDateTime.of(2026, 3, day, hour, minute).toInstant(zone)

    /** 16:8 with the window 10:00 to 18:00. */
    private val window = PlannerSettings(
        fasting = FastingSettings(
            kind = FastingKind.WINDOW,
            eatingStart = java.time.LocalTime.of(10, 0),
            eatingEnd = java.time.LocalTime.of(18, 0),
        ),
    )

    @Test
    fun `a fast takes its length from the window`() {
        val started = window.startFast(at(2, 18))

        assertThat(started.activeFast?.target).isEqualTo(Duration.ofHours(16))
        assertThat(started.activeFast?.goalAt).isEqualTo(at(3, 10))
        assertThat(started.startFast(at(2, 20))).isEqualTo(started)
    }

    @Test
    fun `there is nothing to time without a daily window`() {
        assertThat(PlannerSettings().startFast(at(2, 18)).activeFast).isNull()
        val fiveTwo = PlannerSettings(fasting = FastingSettings(kind = FastingKind.LOW_DAYS))
        assertThat(fiveTwo.startFast(at(2, 18)).activeFast).isNull()
    }

    @Test
    fun `ending keeps the fast, completed only at its goal`() {
        val done = window.startFast(at(2, 18)).endFast(at(3, 10))
        assertThat(done.activeFast).isNull()
        assertThat(done.history.single().completed).isTrue()

        val broken = window.startFast(at(2, 18)).endFast(at(3, 9, 59))
        assertThat(broken.history.single().completed).isFalse()
    }

    @Test
    fun `a mis-tap leaves no record`() {
        val ended = window.startFast(at(2, 18)).endFast(at(2, 18).plusSeconds(30))

        assertThat(ended.activeFast).isNull()
        assertThat(ended.history).isEmpty()
    }

    @Test
    fun `the history is newest first and capped`() {
        var settings = window
        repeat(PlannerSettings.MaxHistory + 5) { index ->
            val start = at(2, 18).plus(Duration.ofDays(index.toLong()))
            settings = settings.startFast(start).endFast(start.plus(Duration.ofHours(16)))
        }

        assertThat(settings.history).hasSize(PlannerSettings.MaxHistory)
        assertThat(settings.history.first().start).isGreaterThan(settings.history.last().start)
    }

    @Test
    fun `the next event follows the window`() {
        assertThat(window.nextFastingEvent(at(2, 9), zone))
            .isEqualTo(FastingEvent(FastingEventKind.EATING_OPENS, at(2, 10)))
        assertThat(window.nextFastingEvent(at(2, 10), zone))
            .isEqualTo(FastingEvent(FastingEventKind.EATING_CLOSES, at(2, 18)))
    }

    @Test
    fun `a running fast announces its goal before the window`() {
        // Started late: the goal is at 14:00, past the window's 10:00.
        val settings = window.startFast(at(2, 22))

        assertThat(settings.nextFastingEvent(at(3, 9), zone))
            .isEqualTo(FastingEvent(FastingEventKind.GOAL_REACHED, at(3, 14)))
        assertThat(settings.nextFastingEvent(at(3, 14), zone)?.kind)
            .isEqualTo(FastingEventKind.EATING_CLOSES)
    }

    @Test
    fun `low days are announced in the morning`() {
        val settings = PlannerSettings(fasting = FastingSettings(kind = FastingKind.LOW_DAYS))

        assertThat(settings.nextFastingEvent(at(2, 7), zone))
            .isEqualTo(FastingEvent(FastingEventKind.LOW_DAY, at(2, 8)))
        assertThat(settings.nextFastingEvent(at(2, 8), zone))
            .isEqualTo(FastingEvent(FastingEventKind.LOW_DAY, at(5, 8)))
    }

    @Test
    fun `no plan has no events`() {
        assertThat(PlannerSettings().nextFastingEvent(at(2, 8), zone)).isNull()
    }

    @Test
    fun `presets are recognised from the window`() {
        assertThat(window.fasting.preset()).isEqualTo(FastingPreset.SIXTEEN_EIGHT)
        assertThat(window.fasting.copy(eatingEnd = java.time.LocalTime.of(17, 0)).preset()).isNull()
    }

    @Test
    fun `a weekday with its own times sets that day's fast`() {
        val monday = FastingPlan.EatingTimes(LocalTime.of(12, 0), LocalTime.of(18, 0))
        val settings = window.copy(fasting = window.fasting.copy(dayTimes = mapOf(DayOfWeek.MONDAY to monday)))

        assertThat(settings.startFast(at(2, 18), zone).activeFast?.target).isEqualTo(Duration.ofHours(18))
        assertThat(settings.startFast(at(3, 18), zone).activeFast?.target).isEqualTo(Duration.ofHours(16))
        assertThat(settings.fasting.preset()).isNull()
        assertThat(settings.fasting.withPreset(FastingPreset.FOURTEEN_TEN).dayTimes[DayOfWeek.MONDAY])
            .isEqualTo(FastingPlan.EatingTimes(LocalTime.of(12, 0), LocalTime.of(22, 0)))
    }
}
