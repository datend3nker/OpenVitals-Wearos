package tech.mmarca.openvitals.data.repository.dashboard

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.DaytimeBaselineWindowDays
import tech.mmarca.healthcalculations.insights.DaytimeStressPoint
import tech.mmarca.healthcalculations.insights.daytimeRmssdBaseline
import tech.mmarca.healthcalculations.insights.daytimeRmssdByDate
import tech.mmarca.healthcalculations.insights.daytimeStressCurve
import tech.mmarca.openvitals.healthconnect.HealthConnectManager

/** What the watch's still daytime HRV windows say about one day, apart from the night's HRV. */
internal data class DaytimeHrvDay(
    /** The day's median, only with at least the minimum windows; null otherwise. */
    val rmssdMs: Double?,
    val baselineRmssdMs: Double?,
    val windowCount: Int,
    /** The day's windows as percent from [baselineRmssdMs]; empty without a baseline. */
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
    val dailyRmssd = daytimeRmssdByDate(emptyList(), windows, zone)
    val baseline = daytimeRmssdBaseline(dailyRmssd, date)
    val dayWindows = windows.filter { it.time.atZone(zone).toLocalDate() == date }
    return DaytimeHrvDay(
        rmssdMs = dailyRmssd[date],
        baselineRmssdMs = baseline,
        windowCount = if (dailyRmssd[date] != null) dayWindows.count { it.rmssdMs > 0.0 } else 0,
        curve = daytimeStressCurve(dayWindows, baseline),
    )
}
