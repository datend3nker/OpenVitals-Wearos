package tech.mmarca.openvitals.features.readiness

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tech.mmarca.healthcalculations.insights.DaytimeStressPoint

class DaytimeStressCurveChartTest {
    private val zone = ZoneId.of("UTC")
    private val date = LocalDate.of(2026, 6, 10)

    private fun point(hour: Int, percent: Double) =
        DaytimeStressPoint(Instant.parse("2026-06-10T%02d:00:00Z".format(hour)), percent)

    @Test fun `no points means no plot`() {
        assertNull(daytimeStressPlot(emptyList(), date, zone))
    }

    @Test fun `points sit on the day's axis and the baseline is the middle of a symmetric range`() {
        val plot = daytimeStressPlot(listOf(point(18, 12.0), point(6, -33.0)), date, zone)!!

        assertEquals(listOf(0.25f, 0.75f), plot.points.map { it.xFraction })
        assertEquals(listOf(-33.0, 12.0), plot.points.map { it.value })
        assertEquals(-40.0, plot.minValue, 0.0)
        assertEquals(40.0, plot.maxValue, 0.0)
    }

    @Test fun `a flat day keeps the minimum range`() {
        val plot = daytimeStressPlot(listOf(point(12, 2.0)), date, zone)!!

        assertEquals(-20.0, plot.minValue, 0.0)
        assertEquals(20.0, plot.maxValue, 0.0)
    }
}
