package tech.mmarca.openvitals.features.readiness

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.insights.DaytimeStressPoint
import tech.mmarca.healthcalculations.insights.PhysiologicalStressLevel
import tech.mmarca.healthcalculations.insights.StressDayGraphBucketKind
import tech.mmarca.healthcalculations.insights.StressTrendDay
import tech.mmarca.healthcalculations.insights.stressDayGraph
import tech.mmarca.healthcalculations.model.HeartRateSample

class StressGraphsTest {
    private val date = LocalDate.of(2026, 11, 10)
    private fun at(h: Int, m: Int = 0) = Instant.parse("2026-11-10T%02d:%02d:00Z".format(h, m))
    private fun hr(h: Int, m: Int, bpm: Long) = HeartRateSample(at(h, m), bpm, "test")

    private fun graph(samples: List<HeartRateSample>, hrv: List<DaytimeStressPoint> = emptyList()) =
        stressDayGraph(date, ZoneOffset.UTC, samples, 60L, emptyList(), emptyList(), hrv)

    @Test
    fun `no buckets gives no plot`() {
        assertNull(dayGraphPlot(graph(emptyList())))
    }

    @Test
    fun `plot puts buckets on the day axis and the y range keeps zero inside`() {
        val plot = dayGraphPlot(graph(listOf(hr(12, 1, 75), hr(12, 5, 75))))!!
        val bar = plot.bars.single()
        assertEquals(0.5f, bar.xStart, 0.001f)
        assertEquals(15.0, bar.value, 0.001)
        assertEquals(StressDayGraphBucketKind.DAYTIME, bar.kind)
        assertEquals(20.0, plot.maxValue, 0.001)
        assertTrue(plot.minValue <= -10.0)
    }

    @Test
    fun `hrv below the baseline is a strained dot`() {
        val plot = dayGraphPlot(
            graph(
                listOf(hr(12, 1, 75), hr(12, 5, 75)),
                listOf(DaytimeStressPoint(at(9), -12.0), DaytimeStressPoint(at(15), 4.0)),
            ),
        )!!
        assertEquals(listOf(true, false), plot.dots.map { it.strained })
    }

    @Test
    fun `the reason names what is missing`() {
        val noHrv = graph(listOf(hr(12, 1, 75), hr(12, 5, 75)))
        assertNotNull(stressDayGraphReason(noHrv))
        val full = graph(listOf(hr(12, 1, 75), hr(12, 5, 75)), listOf(DaytimeStressPoint(at(9), -1.0)))
        assertNull(stressDayGraphReason(full))
    }

    @Test
    fun `a trend day without a score has no bar`() {
        val gap = StressTrendDay(date, null, PhysiologicalStressLevel.NEEDS_MORE_DATA)
        val day = StressTrendDay(date, 40, PhysiologicalStressLevel.LOW)
        assertNull(trendBarFraction(gap))
        assertEquals(0.4f, trendBarFraction(day)!!, 0.001f)
    }

    @Test
    fun `the trend shows only for the day it ends on`() {
        val ready = StressTrendState.Ready(7, emptyList())
        val state = DailyReadinessUiState(selectedDate = date, stressTrend = ready, stressTrendEnd = date.minusDays(1))
        assertEquals(StressTrendState.Loading, state.stressTrendForSelectedDay())
        assertEquals(ready, state.copy(stressTrendEnd = date).stressTrendForSelectedDay())
    }

    @Test
    fun `the day graph shows only for the day it was read for`() {
        val ready = StressDayGraphState.Unavailable
        val state = DailyReadinessUiState(selectedDate = date, stressDayGraph = ready, stressDayGraphDate = date.minusDays(1))
        assertEquals(StressDayGraphState.Loading, state.stressDayGraphForSelectedDay())
        assertEquals(ready, state.copy(stressDayGraphDate = date).stressDayGraphForSelectedDay())
    }

    @Test
    fun `without scored days the trend reports none`() {
        val gap = StressTrendDay(date, null, PhysiologicalStressLevel.NEEDS_MORE_DATA)
        assertTrue(!StressTrendState.Ready(7, listOf(gap)).hasScores())
    }
}
