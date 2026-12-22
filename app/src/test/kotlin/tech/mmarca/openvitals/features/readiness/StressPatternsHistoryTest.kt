package tech.mmarca.openvitals.features.readiness

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.insights.StressPatternBucket
import tech.mmarca.healthcalculations.insights.StressPatterns
import tech.mmarca.healthcalculations.model.HrvSample

class StressPatternsHistoryTest {
    private val zone = ZoneOffset.UTC
    private val end = LocalDate.of(2026, 12, 18)

    /** RMSSD is constant: only the mean NN varies, since that is what daytime stress reads. */
    private fun sample(date: LocalDate, hour: Int, meanNnMs: Double) =
        HrvSample(date.atTime(hour, 0).toInstant(zone), 30.0, "watch", meanNnMs = meanNnMs)

    @Test
    fun `no windows is no data`() {
        assertEquals(StressPatternsState.NotEnoughData, stressPatternsState(emptyList(), end, zone))
    }

    @Test
    fun `a thin history is no data`() {
        val windows = (0L until 5L).flatMap { d -> listOf(9, 12, 15).map { sample(end.minusDays(d), it, 1000.0) } }
        assertEquals(StressPatternsState.NotEnoughData, stressPatternsState(windows, end, zone))
    }

    @Test
    fun `a steady history gives a ready state with no bucket standing out`() {
        val windows = (0L until 50L).flatMap { d -> listOf(9, 12, 15).map { sample(end.minusDays(d), it, 1000.0) } }
        val state = stressPatternsState(windows, end, zone) as StressPatternsState.Ready
        assertTrue(state.rows.isEmpty())
        assertTrue(state.daysUsed >= 20)
    }

    @Test
    fun `a low hour on every day stands out as more strained`() {
        val windows = (0L until 50L).flatMap { d ->
            listOf(9 to 1000.0, 12 to 1000.0, 15 to 1000.0, 17 to 400.0).map { (h, v) -> sample(end.minusDays(d), h, v) }
        }
        val state = stressPatternsState(windows, end, zone) as StressPatternsState.Ready
        val row = state.rows.first { it.hour == 17 }
        assertTrue(row.difference < 0)
    }

    @Test
    fun `rows are the standing-out buckets, strongest first and capped`() {
        fun bucket(diff: Double, standsOut: Boolean) = StressPatternBucket(diff, 6, diff, standsOut)
        val patterns = StressPatterns(
            byHour = (0..5).associateWith { bucket(-(it + 11).toDouble(), true) } + (6 to bucket(2.0, false)),
            byWeekday = emptyMap(),
            overallMedianPercentFromBaseline = 0.0,
            daysUsed = 20,
        )
        val state = patterns.toState() as StressPatternsState.Ready
        assertEquals(StressPatternsMaxRows, state.rows.size)
        assertEquals(listOf(5, 4, 3, 2), state.rows.map { it.hour })
        assertEquals(20, state.daysUsed)
    }

    @Test
    fun `null patterns is no data`() {
        assertEquals(StressPatternsState.NotEnoughData, (null as StressPatterns?).toState())
    }
}
