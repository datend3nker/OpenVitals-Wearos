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

    private fun wake(date: LocalDate, hour: Int = 7) = date.atTime(hour, 0).toInstant(ZoneOffset.UTC)

    private val monday = LocalDate.of(2026, 12, 14)

    @Test
    fun `a night is unconstrained when the latest alarm sample before its wake-up says none`() {
        val rule = alarmUnconstrainedNights(
            sessions = listOf(night(monday, 8)),
            samples = listOf(
                AlarmSample(wake(monday).minusSeconds(7200), alarmSet = true),
                AlarmSample(wake(monday).minusSeconds(3600), alarmSet = false),
            ),
            zone = ZoneOffset.UTC,
        )

        assertTrue(rule(monday))
    }

    @Test
    fun `an alarm sample makes a Saturday constrained against the weekend rule`() {
        val saturday = LocalDate.of(2026, 12, 19)
        val rule = alarmUnconstrainedNights(
            listOf(night(saturday, 8)), listOf(AlarmSample(wake(saturday).minusSeconds(3600), alarmSet = true)), ZoneOffset.UTC,
        )

        assertFalse(rule(saturday))
    }

    @Test
    fun `a sample after the wake-up or too old does not count and the weekend rule decides`() {
        val saturday = LocalDate.of(2026, 12, 19)
        val after = AlarmSample(wake(saturday).plusSeconds(60), alarmSet = true)
        val old = AlarmSample(wake(monday).minus(AlarmSampleReach).minusSeconds(1), alarmSet = false)
        val rule = alarmUnconstrainedNights(
            listOf(night(saturday, 8), night(monday, 8)), listOf(after, old), ZoneOffset.UTC,
        )

        assertTrue(rule(saturday))
        assertFalse(rule(monday))
    }

    @Test
    fun `without any sample or a session the weekend rule is the answer`() {
        val none = alarmUnconstrainedNights(listOf(night(monday, 8)), emptyList(), ZoneOffset.UTC)
        val noSession = alarmUnconstrainedNights(emptyList(), listOf(AlarmSample(wake(monday), false)), ZoneOffset.UTC)

        assertFalse(none(monday))
        assertFalse(noSession(monday))
        assertTrue(none(LocalDate.of(2026, 12, 20)))
    }

    private fun answer(date: LocalDate, natural: Boolean, hourAfterWake: Long = 1) =
        AlarmSample(wake(date).plusSeconds(hourAfterWake * 3600), alarmSet = !natural, confirmed = true)

    @Test
    fun `the wearer's answer beats an alarm sample and the weekend rule`() {
        val saturday = LocalDate.of(2026, 12, 19)
        val rule = alarmUnconstrainedNights(
            sessions = listOf(night(saturday, 8), night(monday, 8)),
            samples = listOf(
                AlarmSample(wake(saturday).minusSeconds(3600), alarmSet = false),
                answer(saturday, natural = false),
                AlarmSample(wake(monday).minusSeconds(3600), alarmSet = true),
                answer(monday, natural = true),
            ),
            zone = ZoneOffset.UTC,
        )

        assertFalse(rule(saturday))
        assertTrue(rule(monday))
    }

    @Test
    fun `a later correction wins and an answer before the wake-up or too late is not one`() {
        val rule = alarmUnconstrainedNights(
            listOf(night(monday, 8)),
            listOf(answer(monday, natural = false, hourAfterWake = 1), answer(monday, natural = true, hourAfterWake = 3)),
            ZoneOffset.UTC,
        )
        val early = alarmUnconstrainedNights(
            listOf(night(monday, 8)), listOf(AlarmSample(wake(monday).minusSeconds(3600), alarmSet = false, confirmed = true)), ZoneOffset.UTC,
        )
        val late = alarmUnconstrainedNights(
            listOf(night(monday, 8)), listOf(answer(monday, natural = true, hourAfterWake = 37)), ZoneOffset.UTC,
        )
        val slightlyEarly = alarmUnconstrainedNights(
            listOf(night(monday, 8)), listOf(AlarmSample(wake(monday).minusSeconds(600), alarmSet = false, confirmed = true)), ZoneOffset.UTC,
        )

        assertTrue(rule(monday))
        assertFalse(early(monday))
        assertFalse(late(monday))
        assertTrue(slightlyEarly(monday))
    }

    @Test
    fun `an answer given after the next wake-up is the next night's, a late one for the first night is not taken for it`() {
        val tuesday = monday.plusDays(1)
        val sessions = listOf(night(monday, 8), night(tuesday, 8))
        // Monday's question answered at 06:00 on Tuesday, before Tuesday's wake-up at 07:00: still Monday's.
        val onMonday = AlarmSample(wake(tuesday).minusSeconds(3600), alarmSet = false, confirmed = true)
        val rule = alarmUnconstrainedNights(sessions, listOf(onMonday, AlarmSample(wake(tuesday).plusSeconds(3600), alarmSet = true, confirmed = true)), ZoneOffset.UTC)

        assertTrue(rule(monday))
        assertFalse(rule(tuesday))
    }

    @Test
    fun `a night without an answer keeps the alarm sample or the weekend rule beside answered nights`() {
        val tuesday = monday.plusDays(1)
        val rule = alarmUnconstrainedNights(
            listOf(night(monday, 8), night(tuesday, 8)),
            listOf(answer(monday, natural = true), AlarmSample(wake(tuesday).minusSeconds(60), alarmSet = false)),
            ZoneOffset.UTC,
        )

        assertTrue(rule(tuesday))
    }

    @Test
    fun `the free nights the wearer confirmed are counted`() {
        val sessions = nights(56) { if (isUnconstrainedNight(it)) 10 else 8 }
        val answers = (0L until 10).map { end.minusDays(it) }.filter { isUnconstrainedNight(it) }.map { answer(it, natural = true) }

        val result = sleepInsightsFor(sessions, end, 30, null, zone = ZoneOffset.UTC, alarmSamples = answers)

        assertEquals(SleepNeedSource.ESTIMATED, result.needSource)
        assertEquals(answers.size, result.confirmedFreeNights)
        assertTrue(answers.isNotEmpty())
    }

    @Test
    fun `answers alone make a weekday free and a stated need counts none`() {
        val sessions = nights(56) { 8 }
        val answers = (0L until 56).map { end.minusDays(it) }.map { answer(it, natural = true) }

        val result = sleepInsightsFor(sessions, end, 30, null, zone = ZoneOffset.UTC, alarmSamples = answers)
        val stated = sleepInsightsFor(sessions, end, 30, 480, zone = ZoneOffset.UTC, alarmSamples = answers)

        assertEquals(SleepNeedSource.ESTIMATED, result.needSource)
        assertEquals(0, stated.confirmedFreeNights)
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
