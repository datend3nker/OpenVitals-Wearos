package tech.mmarca.openvitals.features.readiness

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import tech.mmarca.healthcalculations.insights.DaytimeBaselineWindowDays
import tech.mmarca.healthcalculations.insights.DaytimeStressPoint
import tech.mmarca.healthcalculations.insights.StressPatternDefaultWindowDays
import tech.mmarca.healthcalculations.insights.StressPatterns
import tech.mmarca.healthcalculations.insights.daytimeMeanNnBaseline
import tech.mmarca.healthcalculations.insights.daytimeMeanNnByDate
import tech.mmarca.healthcalculations.insights.daytimeMeanNnStressCurve
import tech.mmarca.healthcalculations.insights.stressPatterns
import tech.mmarca.healthcalculations.model.HrvSample

/** How many days of daytime windows the patterns read: the look-back plus the baseline's days before it. */
internal const val StressPatternsReadDays: Int = StressPatternDefaultWindowDays + DaytimeBaselineWindowDays

/** How many standing-out buckets the card lists. */
internal const val StressPatternsMaxRows: Int = 4

/** What the card says: still loading, too little data, or the buckets that stand out. */
sealed interface StressPatternsState {
    data object Loading : StressPatternsState
    data object NotEnoughData : StressPatternsState
    data class Ready(val daysUsed: Int, val rows: List<StressPatternRow>) : StressPatternsState
}

/** One bucket that stands out: an hour of the day or a weekday, [difference] in points from the usual. */
data class StressPatternRow(
    val hour: Int?,
    val weekday: DayOfWeek?,
    /** Negative is below the person's usual daytime mean NN (a faster heart at rest), so more strained. */
    val difference: Double,
    val days: Int,
)

/** Each day's curve against the baseline of the days before it, as the day screen draws it. */
internal fun stressCurvesByDay(
    windows: List<HrvSample>,
    endDate: LocalDate,
    zone: ZoneId,
): Map<LocalDate, List<DaytimeStressPoint>> {
    val dailyMeanNn = daytimeMeanNnByDate(emptyList(), windows, zone)
    val byDate = windows.groupBy { it.time.atZone(zone).toLocalDate() }
    return (0 until StressPatternDefaultWindowDays).mapNotNull { offset ->
        val date = endDate.minusDays(offset.toLong())
        val curve = daytimeMeanNnStressCurve(byDate[date].orEmpty(), daytimeMeanNnBaseline(dailyMeanNn, date))
        if (curve.isEmpty()) null else date to curve
    }.toMap()
}

/** The patterns as the card shows them: only buckets that stand out, strongest first, null patterns as no data. */
internal fun StressPatterns?.toState(): StressPatternsState {
    val patterns = this ?: return StressPatternsState.NotEnoughData
    val rows = patterns.byHour.filterValues { it.standsOut }
        .map { (hour, bucket) -> StressPatternRow(hour, null, bucket.differenceFromOverall, bucket.days) } +
        patterns.byWeekday.filterValues { it.standsOut }
            .map { (day, bucket) -> StressPatternRow(null, day, bucket.differenceFromOverall, bucket.days) }
    return StressPatternsState.Ready(
        daysUsed = patterns.daysUsed,
        rows = rows.sortedByDescending { abs(it.difference) }.take(StressPatternsMaxRows),
    )
}

internal fun stressPatternsState(
    windows: List<HrvSample>,
    endDate: LocalDate,
    zone: ZoneId,
): StressPatternsState = stressPatterns(stressCurvesByDay(windows, endDate, zone), zone).toState()

/** The patterns only for the day they were read for, so a switch of day never shows the old day's rows. */
internal fun DailyReadinessUiState.stressPatternsForSelectedDay(): StressPatternsState =
    if (stressPatternsDate == selectedDate) stressPatterns else StressPatternsState.Loading

/** The day graph only for the day it was read for, so a switch of day never shows the old day's curve. */
internal fun DailyReadinessUiState.stressDayGraphForSelectedDay(): StressDayGraphState =
    if (stressDayGraphDate == selectedDate) stressDayGraph else StressDayGraphState.Loading

/** The trend only for the day it ends on, so a switch of day never shows the old span's bars. */
internal fun DailyReadinessUiState.stressTrendForSelectedDay(): StressTrendState =
    if (stressTrendEnd == selectedDate) stressTrend else StressTrendState.Loading
