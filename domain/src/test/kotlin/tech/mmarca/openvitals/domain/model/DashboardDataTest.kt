package tech.mmarca.openvitals.domain.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import tech.mmarca.healthcalculations.model.DaySignal

class DashboardDataTest {

    @Test fun `DashboardData optional readings default to null`() {
        val data = DashboardData(date = LocalDate.of(2026, 1, 1))

        assertEquals(
            listOf(null, null, null, null, null, null),
            listOf(
                data.weightKg,
                data.weightTime,
                data.heightCm,
                data.heightTime,
                data.floorsClimbed,
                data.elevationGainedMeters,
            ),
        )
    }

    @Test fun `a tile's series follows the pass that reads its metric`() {
        val date = LocalDate.of(2026, 1, 1)
        val week = listOf(DailyHydration(date, 1.5))
        val shown = DashboardData(date = date, hydrationLiters = 1.5, hydrationWeek = week)

        // A pass for another metric leaves the series alone.
        val afterSteps = shown.mergeLoaded(
            DashboardData(date = date, steps = 100, loadedMetrics = setOf(DashboardMetric.STEPS)),
        )
        assertEquals(week, afterSteps.hydrationWeek)

        // A hydration pass that did not ask for the week drops it: the tile is small again.
        val afterHydration = shown.mergeLoaded(
            DashboardData(date = date, hydrationLiters = 1.7, loadedMetrics = setOf(DashboardMetric.HYDRATION)),
        )
        assertEquals(null, afterHydration.hydrationWeek)
        assertEquals(1.7, afterHydration.hydrationLiters, 0.0)
    }

    @Test fun `hydration counts in the day's scores only for someone who logs it, and only while the switch is on`() {
        val date = LocalDate.of(2026, 1, 1)
        val read = DashboardData(date = date, loadedMetrics = setOf(DashboardMetric.HYDRATION))
        fun DashboardData.counts(countHydration: Boolean = true) =
            DaySignal.HYDRATION in toDaySignals(countHydration).loadedMetrics

        // Nothing today and nothing this week: not tracked, not a dehydrated day (#440).
        assertEquals(false, read.counts())
        // Logged earlier in the week, nothing yet today: today is behind.
        assertEquals(true, read.copy(recentHistoryMetrics = setOf(DashboardMetric.HYDRATION)).counts())
        // Logged today.
        assertEquals(true, read.copy(hydrationLiters = 0.4).counts())
        // The switch is off.
        assertEquals(false, read.copy(hydrationLiters = 0.4).counts(countHydration = false))
        // Not read at all, as without the read grant.
        assertEquals(false, DashboardData(date = date, hydrationLiters = 0.4).counts())
    }

    @Test fun `the daytime HRV reaches the day's signals apart from the night's`() {
        val date = LocalDate.of(2026, 1, 1)
        val data = DashboardData(
            date = date,
            hrvRmssdMs = 55.0,
            hrvBaselineRmssdMs = 60.0,
            daytimeHrvRmssdMs = 32.0,
            daytimeHrvBaselineRmssdMs = 40.0,
            daytimeHrvSampleCount = 4,
        )

        val signals = data.toDaySignals()

        assertEquals(32.0, signals.daytimeHrvRmssdMs ?: 0.0, 0.0)
        assertEquals(40.0, signals.daytimeHrvBaselineRmssdMs ?: 0.0, 0.0)
        assertEquals(4, signals.daytimeHrvSampleCount)
        assertEquals(55.0, signals.hrvRmssdMs ?: 0.0, 0.0)
        assertEquals(60.0, signals.hrvBaselineRmssdMs ?: 0.0, 0.0)
    }

    @Test fun `a pass for HRV replaces the daytime fields and another pass keeps them`() {
        val date = LocalDate.of(2026, 1, 1)
        val shown = DashboardData(date = date, daytimeHrvRmssdMs = 32.0, daytimeHrvSampleCount = 4)

        val afterSteps = shown.mergeLoaded(
            DashboardData(date = date, steps = 10, loadedMetrics = setOf(DashboardMetric.STEPS)),
        )
        assertEquals(32.0, afterSteps.daytimeHrvRmssdMs ?: 0.0, 0.0)

        val afterHrv = shown.mergeLoaded(DashboardData(date = date, loadedMetrics = setOf(DashboardMetric.HRV)))
        assertEquals(null, afterHrv.daytimeHrvRmssdMs)
        assertEquals(0, afterHrv.daytimeHrvSampleCount)
    }
}
