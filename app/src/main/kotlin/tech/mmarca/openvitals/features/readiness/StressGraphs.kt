package tech.mmarca.openvitals.features.readiness

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tech.mmarca.healthcalculations.insights.DaytimeBaselineWindowDays
import tech.mmarca.healthcalculations.insights.StressDayGraph
import tech.mmarca.healthcalculations.insights.StressTrendBaselineDays
import tech.mmarca.healthcalculations.insights.StressTrendDay
import tech.mmarca.healthcalculations.insights.stressDayGraph
import tech.mmarca.healthcalculations.insights.stressTrend
import tech.mmarca.openvitals.data.repository.dashboard.readDaytimeHrvDay
import tech.mmarca.openvitals.healthconnect.HealthConnectManager

/** The day graph on the stress screen: heart rate over the day, which a watch always writes. */
sealed interface StressDayGraphState {
    data object Loading : StressDayGraphState

    /** The read failed or there is no Health Connect: the card says so instead of hiding. */
    data object Unavailable : StressDayGraphState

    data class Ready(val graph: StressDayGraph) : StressDayGraphState
}

/** The score of each of the last [days] days, oldest first. */
sealed interface StressTrendState {
    data object Loading : StressTrendState

    data object Unavailable : StressTrendState

    data class Ready(val days: Int, val trend: List<StressTrendDay>) : StressTrendState
}

/** The spans the trend can show, in days. */
internal val StressTrendSpans: List<Int> = listOf(7, 14, 30)

internal const val StressTrendDefaultDays: Int = 14

/** Whether the trend has at least one scored day, or only gaps. */
internal fun StressTrendState.Ready.hasScores(): Boolean = trend.any { it.score != null }

/**
 * Reads the day's heart rate, sleep, workouts and daytime HRV windows and buckets them. The reads
 * suspend on the Health Connect manager's own dispatcher; the bucketing runs on [Dispatchers.Default],
 * never the main thread.
 */
internal suspend fun HealthConnectManager.loadStressDayGraph(date: LocalDate, zone: ZoneId): StressDayGraph {
    val start = date.atStartOfDay(zone).toInstant()
    val end = date.plusDays(1).atStartOfDay(zone).toInstant()
    val heartRate = readRawHeartRateSamples(start, end)
    // Last night's sleep starts the day before; the day's own windows are tested against it.
    val sleep = readSleepSessions(start.minusSeconds(SleepLookBackSeconds), end)
    val workouts = readExerciseSessions(start, end)
    val resting = readRestingHeartRate(date)
    val hrv = readDaytimeHrvDay(date, zone, end, withBaseline = true).curve
    return withContext(Dispatchers.Default) {
        stressDayGraph(date, zone, heartRate, resting, sleep, workouts, hrv)
    }
}

/**
 * The stress score of each of the last [days] days from range reads: one read per kind for the whole
 * span plus the baseline's days, so the cost grows with the range, not with a day read per day.
 */
internal suspend fun HealthConnectManager.loadStressTrend(
    endDate: LocalDate,
    days: Int,
    zone: ZoneId,
): List<StressTrendDay> {
    val firstDay = endDate.minusDays((days - 1).toLong())
    val readFrom = firstDay.minusDays(maxOf(StressTrendBaselineDays, DaytimeBaselineWindowDays).toLong())
    val readStart = readFrom.atStartOfDay(zone).toInstant()
    val readEnd = endDate.plusDays(1).atStartOfDay(zone).toInstant()
    val resting = readDailyRestingHR(readFrom, endDate)
    val hrv = readDailyHRV(readFrom, endDate)
    val means = readDailyHeartRateMeans(firstDay, endDate).orEmpty()
    val windows = readDaytimeHrvSamples(readStart, readEnd)
    val sleep = readSleepSessions(readStart, readEnd)
    val workouts = readExerciseSessions(firstDay.atStartOfDay(zone).toInstant(), readEnd)
    return withContext(Dispatchers.Default) {
        stressTrend(endDate, days, zone, resting, hrv, means, windows, sleep, workouts)
    }
}

private const val SleepLookBackSeconds = 12L * 3600L
