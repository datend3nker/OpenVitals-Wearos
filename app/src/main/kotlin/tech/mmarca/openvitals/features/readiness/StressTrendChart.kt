package tech.mmarca.openvitals.features.readiness

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import tech.mmarca.healthcalculations.insights.PhysiologicalStressLevel
import tech.mmarca.healthcalculations.insights.StressTrendDay
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.ChartTokens
import tech.mmarca.openvitals.ui.components.ChartYAxisWidth
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.chartSemantics
import tech.mmarca.openvitals.ui.theme.Spacing

private const val ScoreMax = 100f

/** The bar of [day] as a fraction of the plot's height; null for a day with no score. */
internal fun trendBarFraction(day: StressTrendDay): Float? = day.score?.let { (it / ScoreMax).coerceIn(0f, 1f) }

/** The trend card: one bar per day, a span selector, and its reason when no day has a score. */
@Composable
internal fun StressTrendCard(
    state: StressTrendState,
    selectedDays: Int,
    onSelectDays: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            Text(
                text = stringResource(R.string.stress_trend_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.stress_trend_caption),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.sm),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                StressTrendSpans.forEach { days ->
                    FilterChip(
                        selected = days == selectedDays,
                        onClick = { onSelectDays(days) },
                        label = { Text(stringResource(R.string.stress_trend_span_days, days)) },
                    )
                }
            }
            when {
                state is StressTrendState.Loading -> Text(
                    text = stringResource(R.string.stress_trend_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = Spacing.md),
                )
                state is StressTrendState.Ready && state.hasScores() -> TrendBars(state)
                else -> Text(
                    text = stringResource(
                        if (state is StressTrendState.Unavailable) R.string.stress_trend_unavailable else R.string.stress_trend_empty,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = Spacing.md),
                )
            }
        }
    }
}

@Composable
private fun TrendBars(state: StressTrendState.Ready) {
    val trend = state.trend
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
    val scored = trend.count { it.score != null }
    val description = stringResource(
        R.string.stress_trend_description,
        state.days,
        scored,
        trend.mapNotNull { it.score }.average().toInt(),
    )
    val colors = trend.map { stressColor(it.level) }
    val grid = ChartTokens.grid(MaterialTheme.colorScheme.onSurface)
    val empty = ChartTokens.track
    Row(modifier = Modifier.padding(top = Spacing.md).fillMaxWidth().height(ChartTokens.heightBodyEnergy)) {
        Column(
            modifier = Modifier.width(ChartYAxisWidth).fillMaxHeight().padding(end = Spacing.sm),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            listOf("100", "50", "0").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Canvas(modifier = Modifier.weight(1f).fillMaxHeight().chartSemantics(description)) {
            val slot = size.width / trend.size
            val barWidth = slot * 0.7f
            drawLine(grid, Offset(0f, 0f), Offset(size.width, 0f))
            drawLine(grid, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f))
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height))
            trend.forEachIndexed { index, day ->
                val fraction = trendBarFraction(day)
                val x = index * slot + (slot - barWidth) / 2f
                if (fraction == null) {
                    // A day without a score is a thin track, not a zero.
                    drawRoundRect(empty, Offset(x, size.height - 4f), Size(barWidth, 4f), CornerRadius(2f))
                } else {
                    val barHeight = (size.height * fraction).coerceAtLeast(4f)
                    drawRoundRect(colors[index], Offset(x, size.height - barHeight), Size(barWidth, barHeight), CornerRadius(4f))
                }
            }
        }
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
        Spacer(ChartYAxisWidth)
        Text(formatter.format(trend.first().date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(formatter.format(trend.last().date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Spacer(width: androidx.compose.ui.unit.Dp) = androidx.compose.foundation.layout.Spacer(Modifier.width(width))
