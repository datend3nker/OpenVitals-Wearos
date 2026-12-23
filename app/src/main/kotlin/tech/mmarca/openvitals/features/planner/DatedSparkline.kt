package tech.mmarca.openvitals.features.planner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tech.mmarca.healthcalculations.insights.WeighIn
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.ui.theme.Spacing
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max

/** Smaller than this a week reads as steady: day-to-day water is larger. */
private const val SteadyKgPerWeek = 0.05

internal const val TrendWindowDays = 28L
private const val MinTrendSpanDays = 7L
internal const val MinRangeKg = 1.0
private const val MaxSparklineDots = 10

/** The least-squares change a week over the four weeks before [latest]; null under a week of data. */
internal fun weeklyWeightChangeKg(weights: List<WeighIn>, latest: LocalDate): Double? {
    val window = weights.filter { it.date >= latest.minusDays(TrendWindowDays) }
    if (window.size < 2) return null
    if (ChronoUnit.DAYS.between(window.first().date, window.last().date) < MinTrendSpanDays) return null
    val xs = window.map { ChronoUnit.DAYS.between(window.first().date, it.date).toDouble() }
    val meanX = xs.average()
    val meanY = window.sumOf { it.weightKg } / window.size
    val spread = xs.sumOf { (it - meanX) * (it - meanX) }
    val slope = window.indices.sumOf { (xs[it] - meanX) * (window[it].weightKg - meanY) } / spread
    return slope * 7.0
}

/** Values as one line, placed by date between [from] and [to]. */
@Composable
internal fun DatedSparkline(
    points: List<Pair<LocalDate, Double>>,
    from: LocalDate,
    to: LocalDate,
    /** The smallest span of the y axis, so day-to-day noise does not fill the height. */
    minRange: Double,
    description: String,
) {
    val color = MaterialTheme.colorScheme.primary
    // Each day as a share of the width and height, worked out once.
    val shares = remember(points, from, to, minRange) {
        val days = max(1L, ChronoUnit.DAYS.between(from, to))
        val low = points.minOf { it.second }
        val high = points.maxOf { it.second }
        val range = max(minRange, high - low)
        // A span wider than the data keeps the line in the middle.
        val bottom = (low + high - range) / 2
        points.map { (date, value) ->
            Offset(
                x = ChronoUnit.DAYS.between(from, date).toFloat() / days,
                y = 1f - ((value - bottom) / range).toFloat(),
            )
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(top = Spacing.sm, start = Spacing.xs, end = Spacing.xs)
            .semantics { contentDescription = description },
    ) {
        val offsets = shares.map { Offset(size.width * it.x, size.height * it.y) }
        val path = Path().apply {
            moveTo(offsets.first().x, offsets.first().y)
            offsets.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        // Few values are single measurements; the dots say when they were taken.
        if (offsets.size <= MaxSparklineDots) offsets.forEach { drawCircle(color, radius = 3.dp.toPx(), center = it) }
        drawCircle(color, radius = 3.dp.toPx(), center = offsets.last())
    }
}

/** A four-week trend of the weight in words; null when there are too few weigh-ins for one. */
@Composable
internal fun weightChangeText(changeKgPerWeek: Double?, unitFormatter: UnitFormatter): String = when {
    changeKgPerWeek == null -> stringResource(R.string.planner_weight_no_trend)
    abs(changeKgPerWeek) < SteadyKgPerWeek -> stringResource(R.string.planner_weight_steady)
    changeKgPerWeek < 0 ->
        stringResource(R.string.planner_weight_falling, unitFormatter.bodyMass(-changeKgPerWeek, 2).text)
    else -> stringResource(R.string.planner_weight_rising, unitFormatter.bodyMass(changeKgPerWeek, 2).text)
}

