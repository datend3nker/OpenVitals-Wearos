package tech.mmarca.openvitals.features.sleep

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.DailyHrv
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.preferences.SleepWindow
import tech.mmarca.openvitals.sharing.source.sleepScoreRows

/** The sleep screen, the home card, the score's detail and the shared rows give one night one number (synthetic night). */
class SleepScoreForDayTest {
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 10, 1)
    private val night = SleepData(
        id = "n",
        startTime = Instant.parse("2026-09-30T23:20:00Z"),
        endTime = Instant.parse("2026-10-01T04:00:00Z"),
        durationMs = 280 * 60_000L,
        source = "app",
    )
    private val nap = SleepData(
        id = "p",
        startTime = Instant.parse("2026-10-01T06:50:00Z"),
        endTime = Instant.parse("2026-10-01T07:25:00Z"),
        durationMs = 35 * 60_000L,
        source = "app",
    )
    private val hrv = (0L..6L).map { DailyHrv(day.minusDays(it), if (it == 0L) 30.0 else 55.0) }

    @Test
    fun `the shared rows carry the score the screens show for the same inputs`() {
        val sessions = listOf(night, nap)
        val screens = sleepScoreForDay(day, sessions, SleepWindow.Default, 30, hrv, null, zone).score
        val shared = sleepScoreRows(
            sessions = sessions,
            dailyHrv = hrv,
            start = day,
            end = day,
            sleepWindow = SleepWindow.Default,
            zone = zone,
            ageFor = { 30 },
        ).first { it.metric == "sleep_score" }.value

        assertThat(shared).isEqualTo(screens.toDouble())
    }

    @Test
    fun `the recovery pillar reads the daily HRV, so a low night lowers the score`() {
        val flat = hrv.map { DailyHrv(it.date, 55.0) }
        val withHrv = sleepScoreForDay(day, listOf(night), SleepWindow.Default, 30, hrv, null, zone).score
        val without = sleepScoreForDay(day, listOf(night), SleepWindow.Default, 30, flat, null, zone).score

        assertThat(withHrv).isNotEqualTo(without)
    }

    @Test
    fun `a debt over the nights before lifts the band for a long night, and the night itself adds none`() {
        fun nightOf(date: LocalDate, minutes: Long) = SleepData(
            id = "d-$date",
            startTime = date.atTime(6, 0).toInstant(zone).minusSeconds(minutes * 60),
            endTime = date.atTime(6, 0).toInstant(zone),
            durationMs = minutes * 60_000L,
            source = "app",
        )
        val short = (1L..6L).map { nightOf(day.minusDays(it), 5 * 60) }
        val indebted = sleepScoreForDay(day, short + nightOf(day, 10 * 60 + 14), SleepWindow.Default, 30, emptyList(), null, zone)
        assertThat(indebted.sleepDebtBandExtraHours).isGreaterThan(1.25)
        assertThat(indebted.durationPoints).isEqualTo(40.0)

        val rested = (1L..6L).map { nightOf(day.minusDays(it), 8 * 60) }
        val none = sleepScoreForDay(day, rested + nightOf(day, 3 * 60), SleepWindow.Default, 30, emptyList(), null, zone)
        assertThat(none.sleepDebtBandExtraHours).isEqualTo(0.0)
    }
}
