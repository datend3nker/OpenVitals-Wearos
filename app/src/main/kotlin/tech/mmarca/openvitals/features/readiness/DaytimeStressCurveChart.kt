package tech.mmarca.openvitals.features.readiness

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import tech.mmarca.healthcalculations.insights.DaytimeStressPoint
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.ChartGuideLine
import tech.mmarca.openvitals.ui.components.ChartTokens
import tech.mmarca.openvitals.ui.components.ChartXAxisWithYAxis
import tech.mmarca.openvitals.ui.components.DayAxisLabels
import tech.mmarca.openvitals.ui.components.MetricLinePlot
import tech.mmarca.openvitals.ui.components.MetricLinePlotPoint
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.Spacing

/** The curve's points on the day's x axis, and the y range that keeps the baseline (0) in the middle. */
internal data class DaytimeStressPlot(
    val points: List<MetricLinePlotPoint>,
    val minValue: Double,
    val maxValue: Double,
)

/** Smallest half range of the y axis, in percent: a flat day does not look like a swing. */
private const val MinimumHalfRangePercent = 20.0

/**
 * The curve as plot points over [date]'s local day, the baseline at 0 and the y axis symmetric around
 * it, rounded up to a step of 10. Null without points, so the screen shows nothing then.
 */
internal fun daytimeStressPlot(
    curve: List<DaytimeStressPoint>,
    date: LocalDate,
    zone: ZoneId,
): DaytimeStressPlot? {
    if (curve.isEmpty()) return null
    val points = curve.sortedBy { it.time }.map { point ->
        MetricLinePlotPoint(xFraction = dayFractionOf(point.time, date, zone), value = point.percentFromBaseline)
    }
    val reach = points.maxOf { abs(it.value) }
    val half = maxOf(MinimumHalfRangePercent, ceil(reach / 10.0) * 10.0)
    return DaytimeStressPlot(points = points, minValue = -half, maxValue = half)
}

private const val SecondsPerDay = 86_400f

/**
 * Where [time] sits on [date]'s `00:00 … 24:00` axis, by the wall clock like the axis labels, so a
 * 23 or 25 hour day's points still agree with them; outside the day it is clamped to the edge.
 */
internal fun dayFractionOf(time: Instant, date: LocalDate, zone: ZoneId): Float {
    val local = time.atZone(zone)
    return when {
        local.toLocalDate().isBefore(date) -> 0f
        local.toLocalDate().isAfter(date) -> 1f
        else -> local.toLocalTime().toSecondOfDay() / SecondsPerDay
    }
}

/** The stress screen's within-day curve: the still daytime windows as percent from the daytime baseline. */
@Composable
internal fun DaytimeStressCurveCard(
    curve: List<DaytimeStressPoint>,
    date: LocalDate,
    modifier: Modifier = Modifier,
) {
    val zone = remember { ZoneId.systemDefault() }
    val plot = remember(curve, date) { daytimeStressPlot(curve, date, zone) } ?: return
    val timeFormatter = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val formatPercent = { value: Double ->
        val rounded = value.roundToInt()
        if (rounded > 0) "+$rounded %" else "$rounded %"
    }
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            Text(
                text = stringResource(R.string.stress_daytime_curve_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.stress_daytime_curve_caption),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.md),
            )
            MetricLinePlot(
                points = plot.points,
                minValue = plot.minValue,
                maxValue = plot.maxValue,
                accentColor = MaterialTheme.colorScheme.primary,
                chartHeight = ChartTokens.heightBodyEnergy,
                valueFormatter = formatPercent,
                guides = listOf(ChartGuideLine(0.0, MaterialTheme.colorScheme.outline)),
                drawPoints = plot.points.size <= 40,
                scrubLabel = { point ->
                    val at = LocalTime.ofSecondOfDay((point.xFraction * SecondsPerDay).toLong().coerceIn(0L, 86_399L))
                    formatPercent(point.value) to at.format(timeFormatter)
                },
                title = stringResource(R.string.stress_daytime_curve_title),
            )
            ChartXAxisWithYAxis(modifier = Modifier.padding(top = Spacing.xs)) {
                DayAxisLabels(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
