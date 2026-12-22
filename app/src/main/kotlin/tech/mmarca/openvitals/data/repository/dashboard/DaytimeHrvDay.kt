package tech.mmarca.openvitals.data.repository.dashboard

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.DaytimeBaselineWindowDays
import tech.mmarca.healthcalculations.insights.DaytimeStressPoint
import tech.mmarca.healthcalculations.insights.daytimeMeanNnBaseline
import tech.mmarca.healthcalculations.insights.daytimeMeanNnByDate
import tech.mmarca.healthcalculations.insights.daytimeMeanNnStressCurve
import tech.mmarca.openvitals.healthconnect.HealthConnectManager

/** What the watch's still daytime HRV windows say about one day, apart from the night's HRV. */
internal data class DaytimeHrvDay(
    /** The day's median mean NN of the at-rest windows, only with at least the minimum windows; null otherwise. */
    val meanNnMs: Double?,
    val baselineMeanNnMs: Double?,
    /** The mean heart rate of the same windows, 60000 / [meanNnMs]. */
    val restHeartRateBpm: Double?,
    val windowCount: Int,
    /** The day's windows as percent from [baselineMeanNnMs]; empty without a baseline. */
    val curve: List<DaytimeStressPoint>,
)

/**
 * One read of the daytime windows from the baseline's days up to [dayEnd] (only the day itself
 * without [withBaseline]), reduced by the library's own rules: a day counts from the minimum windows,
 * and the baseline from the minimum days.
 */
internal suspend fun HealthConnectManager.readDaytimeHrvDay(
    date: LocalDate,
    zone: ZoneId,
    dayEnd: Instant,
    withBaseline: Boolean,
): DaytimeHrvDay {
    val start = date.minusDays(if (withBaseline) DaytimeBaselineWindowDays.toLong() else 0L)
        .atStartOfDay(zone).toInstant()
    val windows = readDaytimeHrvSamples(start, dayEnd)
    val dailyMeanNn = daytimeMeanNnByDate(emptyList(), windows, zone)
    val baseline = daytimeMeanNnBaseline(dailyMeanNn, date)
    val dayWindows = windows.filter { it.time.atZone(zone).toLocalDate() == date }
    val dayMeanNn = dailyMeanNn[date]
    return DaytimeHrvDay(
        meanNnMs = dayMeanNn,
        baselineMeanNnMs = baseline,
        restHeartRateBpm = dayMeanNn?.let { 60_000.0 / it },
        windowCount = if (dayMeanNn != null) dayWindows.count { (it.meanNnMs ?: 0.0) > 0.0 && !it.moving } else 0,
        curve = daytimeMeanNnStressCurve(dayWindows, baseline),
    )
}
