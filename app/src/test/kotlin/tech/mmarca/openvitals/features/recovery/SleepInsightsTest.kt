package tech.mmarca.openvitals.features.recovery

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.model.SleepData

class SleepInsightsTest {

    private val end = LocalDate.of(2026, 12, 18)

    private fun night(wakeDate: LocalDate, hours: Long, wakeHour: Int = 7): SleepData {
        val wake = wakeDate.atTime(wakeHour, 0).toInstant(ZoneOffset.UTC)
        return SleepData(
            id = "n-$wakeDate",
            startTime = wake.minus(Duration.ofHours(hours)),
            endTime = wake,
            durationMs = Duration.ofHours(hours).toMillis(),
            source = "test",
        )
    }

    private fun nights(days: Int, hoursOn: (LocalDate) -> Long) =
        (0 until days).map { end.minusDays(it.toLong()) }.map { night(it, hoursOn(it)) }

    private fun insights(sessions: List<SleepData>, stated: Int? = null, ageYears: Int? = 30) =
        sleepInsightsFor(sessions, end, ageYears, stated, zone = ZoneOffset.UTC)

    @Test
    fun `the stopgap marks only Saturday and Sunday wake-ups as unconstrained`() {
        val week = (0L..6L).map { LocalDate.of(2026, 12, 14).plusDays(it) }
        val free = week.filter { isUnconstrainedNight(it) }.map { it.dayOfWeek }

        assertEquals(listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), free)
    }

    @Test
    fun `no sleep gives the age band, no debt and no regularity`() {
        val result = insights(emptyList())

        assertEquals(SleepNeedSource.AGE_BAND, result.needSource)
        assertNull(result.personalNeed)
        assertNull(result.debt)
        assertNull(result.regularity)
        assertNull(result.timing)
        assertTrue(result.needLowMinutes < result.needHighMinutes)
    }

    @Test
    fun `a stated need is a half hour band around the stated minutes`() {
        val result = insights(nights(7) { 7 }, stated = 480)

        assertEquals(SleepNeedSource.STATED, result.needSource)
        assertEquals(450.0, result.needLowMinutes, 0.001)
        assertEquals(480.0, result.needMedianMinutes, 0.001)
        assertEquals(510.0, result.needHighMinutes, 0.001)
        assertEquals(480.0, result.personalNeed?.medianMinutes ?: 0.0, 0.001)
        // Seven nights of 7 h against 8 h leave a debt, though less than 7 h as the older nights decay.
        assertTrue(result.debt!!.debtMinutes > 0.0)
    }

    @Test
    fun `enough long free nights estimate a personal need above the age band`() {
        // Weekdays 8 h, weekends 10 h, for eight weeks: the free nights follow rested nights and say 10 h.
        val sessions = nights(56) { if (isUnconstrainedNight(it)) 10 else 8 }

        val result = insights(sessions)

        assertEquals(SleepNeedSource.ESTIMATED, result.needSource)
        assertNotNull(result.personalNeed)
        assertTrue(result.qualifyingNights >= 14)
        assertEquals(600.0, result.needMedianMinutes, 0.001)
    }

    @Test
    fun `a replaced unconstrained flag decides the estimate`() {
        val sessions = nights(56) { if (isUnconstrainedNight(it)) 10 else 8 }

        val result = sleepInsightsFor(
            sessions, end, 30, null, zone = ZoneOffset.UTC, isUnconstrained = { false },
        )

        assertEquals(SleepNeedSource.AGE_BAND, result.needSource)
    }

    @Test
    fun `identical nights are fully regular`() {
        val result = insights(nights(7) { 8 }, stated = 480)

        assertEquals(100.0, result.regularity!!.index, 0.001)
        assertEquals(0.0, result.timing!!.onsetSdMinutes, 0.001)
        assertEquals(0.0, result.timing!!.wakeSdMinutes, 0.001)
        assertFalse(result.debt!!.debtMinutes > 0.5)
    }
}
