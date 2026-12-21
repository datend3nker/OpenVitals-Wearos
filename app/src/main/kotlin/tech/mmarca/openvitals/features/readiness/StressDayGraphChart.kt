package tech.mmarca.openvitals.features.readiness

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import java.time.Instant
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import tech.mmarca.healthcalculations.insights.StressDayGraph
import tech.mmarca.healthcalculations.insights.StressDayGraphBucket
import tech.mmarca.healthcalculations.insights.StressDayGraphBucketKind
import tech.mmarca.healthcalculations.insights.StressDayGraphRestingSource
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.ChartTokens
import tech.mmarca.openvitals.ui.components.ChartXAxisWithYAxis
import tech.mmarca.openvitals.ui.components.ChartYAxisWidth
import tech.mmarca.openvitals.ui.components.DayAxisLabels
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.axisFractionOf
import tech.mmarca.openvitals.ui.components.chartSemantics
import tech.mmarca.openvitals.ui.theme.Emphasis
import tech.mmarca.openvitals.ui.theme.SleepColor
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.VitalsColor
import tech.mmarca.openvitals.ui.theme.WorkoutColor

/** A bucket of the plot: where it sits on the day axis and its value over resting. */
internal data class DayGraphBar(val xStart: Float, val xEnd: Float, val value: Double, val kind: StressDayGraphBucketKind)

/** An HRV window as a dot on the axis. [strained] is below the daytime baseline. */
internal data class DayGraphDot(val x: Float, val strained: Boolean)

internal data class DayGraphPlot(
    val bars: List<DayGraphBar>,
    val dots: List<DayGraphDot>,
    val sleep: List<ClosedFloatingPointRange<Float>>,
    val workouts: List<ClosedFloatingPointRange<Float>>,
    val minValue: Double,
    val maxValue: Double,
)

private const val MinimumReachBpm = 20.0
private const val AxisStepBpm = 10.0

/**
 * The graph on the day's axis. The y range follows the waking buckets only (rounded to a step of 10,
 * zero always inside), so a workout's high pulse is clipped and cannot flatten the rest of the day.
 * Null without any bucket.
 */
internal fun dayGraphPlot(graph: StressDayGraph): DayGraphPlot? {
    if (graph.buckets.isEmpty()) return null
    val x = { time: Instant -> axisFractionOf(graph.dayStart, graph.dayEnd, time) }
    val relative = { b: tech.mmarca.healthcalculations.insights.StressDayGraphBucket -> b.aboveRestingBpm ?: b.averageBpm }
    val bars = graph.buckets.map { DayGraphBar(x(it.start), x(it.end), relative(it), it.kind) }
    val waking = bars.filter { it.kind == StressDayGraphBucketKind.DAYTIME }.ifEmpty { bars }
    val top = maxOf(MinimumReachBpm, ceil(waking.maxOf { it.value } / AxisStepBpm) * AxisStepBpm)
    val bottom = minOf(-AxisStepBpm, floor(waking.minOf { it.value } / AxisStepBpm) * AxisStepBpm)
    return DayGraphPlot(
        bars = bars,
        dots = graph.hrvPoints.map { DayGraphDot(x(it.time), it.percentFromBaseline < 0.0) },
        sleep = graph.sleepSpans.map { x(it.start)..x(it.end) },
        workouts = graph.workoutSpans.map { x(it.start)..x(it.end) },
        minValue = if (graph.restingBpm == null) 0.0 else bottom,
        maxValue = top,
    )
}

/** The day graph card: heart rate over the day above the resting rate, with its reason when empty. */
@Composable
internal fun StressDayGraphCard(
    state: StressDayGraphState,
    modifier: Modifier = Modifier,
) {
    if (state == StressDayGraphState.Loading) return
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            Text(
                text = stringResource(R.string.stress_day_graph_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            val graph = (state as? StressDayGraphState.Ready)?.graph
            val plot = remember(graph) { graph?.let(::dayGraphPlot) }
            if (graph == null || plot == null) {
                Text(
                    text = stringResource(
                        if (state is StressDayGraphState.Unavailable) {
                            R.string.stress_day_graph_unavailable
                        } else {
                            R.string.stress_day_graph_empty
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
                return@Column
            }
            Text(
                text = stringResource(R.string.stress_day_graph_caption),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.md),
            )
            val reason = stressDayGraphReason(graph)
            if (reason != null) {
                Text(
                    text = stringResource(reason),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = Spacing.sm),
                )
            }
            val description = stringResource(
                R.string.stress_day_graph_description,
                graph.daytimeBuckets.size,
                graph.hrvPoints.size,
            )
            DayGraphPlotView(plot = plot, modifier = Modifier.chartSemantics(description))
            ChartXAxisWithYAxis(modifier = Modifier.padding(top = Spacing.xs)) {
                DayAxisLabels(modifier = Modifier.fillMaxWidth())
            }
            DayGraphLegend(plot = plot, modifier = Modifier.padding(top = Spacing.md))
            if (graph.restingSource == StressDayGraphRestingSource.ESTIMATED) {
                Text(
                    text = stringResource(R.string.stress_day_graph_note_estimated),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
            }
        }
    }
}

/** The one-line reason a day has a curve but not the full picture; null when there is nothing to add. */
internal fun stressDayGraphReason(graph: StressDayGraph): Int? = when {
    graph.daytimeBuckets.isEmpty() -> R.string.stress_day_graph_reason_no_waking
    graph.hrvPoints.isEmpty() -> R.string.stress_day_graph_reason_no_hrv
    else -> null
}

@Composable
private fun DayGraphPlotView(plot: DayGraphPlot, modifier: Modifier = Modifier) {
    val surfaceGrid = ChartTokens.grid(MaterialTheme.colorScheme.onSurface)
    val lineColor = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    val dotCalm = MaterialTheme.colorScheme.tertiary
    val density = LocalDensity.current
    val strokePx = with(density) { ChartTokens.traceStroke.toPx() }
    val dotPx = with(density) { ChartTokens.pointRadius.toPx() }
    val span = (plot.maxValue - plot.minValue).coerceAtLeast(1.0)
    Row(modifier = modifier.fillMaxWidth().height(ChartTokens.heightBodyEnergy)) {
        Column(
            modifier = Modifier.width(ChartYAxisWidth).fillMaxHeight().padding(end = Spacing.sm),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            listOf(plot.maxValue, 0.0, plot.minValue).forEach { value ->
                Text(
                    text = bpmLabel(value),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Canvas(modifier = Modifier.weight(1f).fillMaxHeight()) {
            val w = size.width
            val h = size.height
            val yOf = { v: Double -> (h * (1.0 - (v.coerceIn(plot.minValue, plot.maxValue) - plot.minValue) / span)).toFloat() }
            plot.sleep.forEach {
                drawRect(SleepColor.copy(alpha = Emphasis.wash), Offset(it.start * w, 0f), Size((it.endInclusive - it.start) * w, h))
            }
            plot.workouts.forEach {
                drawRect(WorkoutColor.copy(alpha = Emphasis.subtle), Offset(it.start * w, 0f), Size((it.endInclusive - it.start) * w, h))
            }
            drawLine(surfaceGrid, Offset(0f, 0f), Offset(w, 0f))
            drawLine(surfaceGrid, Offset(0f, h), Offset(w, h))
            drawLine(outline, Offset(0f, yOf(0.0)), Offset(w, yOf(0.0)), strokeWidth = 1f)
            // Waking buckets as one line, broken where a bucket is a gap, a workout or sleep.
            val waking = plot.bars.filter { it.kind == StressDayGraphBucketKind.DAYTIME }
            var path = Path()
            var previousEnd = -1f
            waking.forEach { bar ->
                val cx = (bar.xStart + bar.xEnd) / 2f * w
                if (previousEnd < 0f || bar.xStart - previousEnd > 1e-4f) {
                    if (previousEnd >= 0f) drawPath(path, lineColor, style = Stroke(strokePx, cap = StrokeCap.Round))
                    path = Path().apply { moveTo(cx, yOf(bar.value)) }
                } else {
                    path.lineTo(cx, yOf(bar.value))
                }
                previousEnd = bar.xEnd
            }
            if (waking.isNotEmpty()) drawPath(path, lineColor, style = Stroke(strokePx, cap = StrokeCap.Round))
            // Single-bucket stretches would draw nothing as a path: a dot each.
            waking.forEach { bar ->
                val cx = (bar.xStart + bar.xEnd) / 2f * w
                drawCircle(lineColor, radius = strokePx, center = Offset(cx, yOf(bar.value)))
            }
            // Excluded buckets faded: they are there, but not read as stress.
            plot.bars.filter { it.kind != StressDayGraphBucketKind.DAYTIME }.forEach { bar ->
                val cx = (bar.xStart + bar.xEnd) / 2f * w
                drawCircle(lineColor.copy(alpha = Emphasis.subtle), radius = strokePx, center = Offset(cx, yOf(bar.value)))
            }
            // HRV windows on a strip along the bottom: below baseline in the strain colour.
            plot.dots.forEach { dot ->
                drawCircle(
                    if (dot.strained) VitalsColor else dotCalm,
                    radius = dotPx,
                    center = Offset(dot.x * w, h - dotPx * 2f),
                )
            }
        }
    }
}

@Composable
private fun DayGraphLegend(plot: DayGraphPlot, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        LegendRow(MaterialTheme.colorScheme.primary, R.string.stress_day_graph_legend_pulse)
        if (plot.dots.isNotEmpty()) {
            LegendRow(VitalsColor, R.string.stress_day_graph_legend_hrv_low)
            LegendRow(MaterialTheme.colorScheme.tertiary, R.string.stress_day_graph_legend_hrv_ok)
        }
        if (plot.sleep.isNotEmpty()) LegendRow(SleepColor.copy(alpha = Emphasis.fill), R.string.stress_day_graph_legend_sleep)
        if (plot.workouts.isNotEmpty()) LegendRow(WorkoutColor.copy(alpha = Emphasis.fill), R.string.stress_day_graph_legend_workout)
    }
}

@Composable
internal fun LegendRow(color: Color, label: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Box(Modifier.size(Spacing.sm).background(color, CircleShape))
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun bpmLabel(value: Double): String {
    val rounded = value.roundToInt()
    return if (rounded > 0) "+$rounded" else "$rounded"
}
