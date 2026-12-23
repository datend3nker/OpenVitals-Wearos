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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import tech.mmarca.healthcalculations.insights.WeighIn
import tech.mmarca.openvitals.ui.theme.Spacing

/** Smaller than this a week reads as steady: day-to-day water is larger. */
internal const val SteadyKgPerWeek = 0.05

private const val TrendWindowDays = 28L
private const val MinTrendSpanDays = 7L
private const val MinRangeKg = 1.0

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

/** The daily weights as one line, placed by date. */
@Composable
internal fun WeightSparkline(weights: List<WeighIn>, description: String) {
    val color = MaterialTheme.colorScheme.primary
    // Each day as a share of the width and height, worked out once.
    val shares = remember(weights) {
        val first = weights.first().date
        val days = max(1L, ChronoUnit.DAYS.between(first, weights.last().date))
        val low = weights.minOf { it.weightKg }
        val range = max(MinRangeKg, weights.maxOf { it.weightKg } - low)
        weights.map {
            Offset(
                x = ChronoUnit.DAYS.between(first, it.date).toFloat() / days,
                y = 1f - ((it.weightKg - low) / range).toFloat(),
            )
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(top = Spacing.sm)
            .semantics { contentDescription = description },
    ) {
        val points = shares.map { Offset(size.width * it.x, size.height * it.y) }
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, radius = 3.dp.toPx(), center = points.last())
    }
}
