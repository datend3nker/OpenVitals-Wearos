package tech.mmarca.openvitals.features.activity

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import tech.mmarca.healthcalculations.insights.HeartRateZones
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.ui.components.ChartXAxisWithYAxis
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.SessionAxis
import tech.mmarca.openvitals.ui.components.SessionAxisLabels
import tech.mmarca.openvitals.ui.components.SessionPause
import tech.mmarca.openvitals.ui.components.formatElapsedChartLabel
import tech.mmarca.openvitals.ui.theme.BodyFatColor
import tech.mmarca.openvitals.ui.theme.CycleColor
import tech.mmarca.openvitals.ui.theme.DistanceColor
import tech.mmarca.openvitals.ui.theme.ElevationColor
import tech.mmarca.openvitals.ui.theme.Emphasis
import tech.mmarca.openvitals.ui.theme.FloorsColor
import tech.mmarca.openvitals.ui.theme.HeartColor
import tech.mmarca.openvitals.ui.theme.HydrationColor
import tech.mmarca.openvitals.ui.theme.MindfulnessColor
import tech.mmarca.openvitals.ui.theme.NutritionColor
import tech.mmarca.openvitals.ui.theme.SleepColor
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.StepsColor
import tech.mmarca.openvitals.ui.theme.VitalsColor
import tech.mmarca.openvitals.ui.theme.WeightColor
import tech.mmarca.openvitals.ui.theme.WorkoutColor

private val ChartHeight = 220.dp
private val ChartPad = 10.dp
private val LineWidth = 2.dp
private val SwatchWidth = 20.dp
private val SwatchHeight = 3.dp
private const val MaxPointsPerSeries = 800

private fun OverlaySeriesId.color(): Color = when (this) {
    OverlaySeriesId.HEART_RATE -> HeartColor
    OverlaySeriesId.SPEED -> DistanceColor
    OverlaySeriesId.ELEVATION -> ElevationColor
    OverlaySeriesId.CADENCE_STEPS -> StepsColor
    OverlaySeriesId.CADENCE_CYCLING -> CycleColor
    OverlaySeriesId.POWER -> WeightColor
    OverlaySeriesId.CONTACT -> SleepColor
    OverlaySeriesId.FLIGHT -> WorkoutColor
    OverlaySeriesId.STEP_VARIABILITY -> FloorsColor
    OverlaySeriesId.IMPACT -> MindfulnessColor
    OverlaySeriesId.SWING -> HydrationColor
    OverlaySeriesId.FOREARM -> BodyFatColor
    OverlaySeriesId.IMPACT_BALANCE -> VitalsColor
    OverlaySeriesId.CONTACT_BALANCE -> NutritionColor
}

/** Colour alone is not enough: each series also has a line style, so two of similar hue still tell apart. */
private fun OverlaySeriesId.dash(density: Float): PathEffect? = when (ordinal % 4) {
    1 -> PathEffect.dashPathEffect(floatArrayOf(14f * density, 8f * density))
    2 -> PathEffect.dashPathEffect(floatArrayOf(2f * density, 6f * density))
    3 -> PathEffect.dashPathEffect(floatArrayOf(14f * density, 6f * density, 2f * density, 6f * density))
    else -> null
}

@Composable
private fun OverlaySeriesId.label(pace: Boolean): String = when (this) {
    OverlaySeriesId.HEART_RATE -> stringResource(R.string.activity_recording_live_heart_rate)
    OverlaySeriesId.SPEED -> stringResource(if (pace) R.string.workout_chart_pace else R.string.workout_chart_speed)
    OverlaySeriesId.ELEVATION -> stringResource(R.string.metric_elevation)
    OverlaySeriesId.CADENCE_STEPS -> stringResource(R.string.metric_steps_cadence)
    OverlaySeriesId.CADENCE_CYCLING -> stringResource(R.string.metric_cycling_cadence)
    OverlaySeriesId.POWER -> stringResource(R.string.activity_recording_live_power)
    else -> stringResource(requireNotNull(dynamicsFigure).label)
}

private fun OverlaySeriesId.format(value: Double, unitFormatter: UnitFormatter, pace: Boolean, locale: java.util.Locale): String =
    when (this) {
        OverlaySeriesId.HEART_RATE -> unitFormatter.heartRate(Math.round(value)).text
        OverlaySeriesId.SPEED -> if (pace) paceText(value, unitFormatter) else unitFormatter.speed(value).text
        OverlaySeriesId.ELEVATION -> unitFormatter.elevation(value).text
        OverlaySeriesId.CADENCE_STEPS -> "${unitFormatter.decimal(value, 0)} spm"
        OverlaySeriesId.CADENCE_CYCLING -> unitFormatter.cadence(value).text
        OverlaySeriesId.POWER -> unitFormatter.power(value).text
        else -> requireNotNull(dynamicsFigure).let { String.format(locale, it.format, value) + " " + it.unit }
    }

private fun paceText(metersPerSecond: Double, unitFormatter: UnitFormatter): String =
    if (metersPerSecond < MinPaceSpeed) {
        "–"
    } else {
        unitFormatter.averagePace(distanceMeters = 1.0, durationMs = (1_000.0 / metersPerSecond).toLong())?.text ?: "–"
    }

/** Slower than this (about 55 min/km) is standing, not a pace. */
private const val MinPaceSpeed = 0.3

/** One series as the chart plots it. */
private class PlottedSeries(val data: OverlayData, val points: List<OverlayPlotPoint>)

/**
 * The one chart of a workout: every series the workout has as a chip, the chosen ones drawn over each other on a
 * shared axis, each scaled to its own range (so the shapes compare, the values come from the readout).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActivityOverlayChartCard(
    series: List<OverlayData>,
    selection: Set<OverlaySeriesId>,
    onSelectionChange: (Set<OverlaySeriesId>) -> Unit,
    sessionStart: Instant,
    sessionEnd: Instant,
    pauses: List<SessionPause>,
    distanceTrack: OverlayDistanceTrack?,
    usePace: Boolean,
    heartRateZones: HeartRateZones.Bounds?,
    unitFormatter: UnitFormatter,
    modifier: Modifier = Modifier,
) {
    if (series.isEmpty()) return
    val axis = remember(sessionStart, sessionEnd, pauses) { SessionAxis(sessionStart, sessionEnd, pauses) }
    var byDistance by remember(distanceTrack) { mutableStateOf(false) }
    var focus by remember(series) { mutableStateOf<OverlaySeriesId?>(null) }
    var cursor by remember(series) { mutableStateOf<Float?>(null) }
    val distanceMode = byDistance && distanceTrack != null
    val plotted = remember(series, selection, axis, pauses, distanceMode, distanceTrack) {
        series.filter { it.id in selection }.map { data ->
            val xOf: (Instant) -> Float = if (distanceMode && distanceTrack != null) distanceTrack::fractionAt else axis::fractionOf
            PlottedSeries(data, decimateOverlayPoints(overlayPlotPoints(data, pauses, xOf), MaxPointsPerSeries))
        }
    }
    val locale = LocalLocale.current.platformLocale
    val focused = plotted.firstOrNull { it.data.id == focus } ?: plotted.lastOrNull()
    val title = stringResource(R.string.workout_chart_title)
    val summary = chartSummary(plotted, usePace, unitFormatter, locale)

    OpenVitalsCard(modifier = modifier) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (series.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    series.forEach { data ->
                        val on = data.id in selection
                        val state = stringResource(if (on) R.string.workout_chart_shown else R.string.workout_chart_hidden)
                        FilterChip(
                            selected = on,
                            onClick = {
                                if (on) {
                                    onSelectionChange(selection - data.id)
                                } else {
                                    focus = data.id
                                    onSelectionChange(selection + data.id)
                                }
                            },
                            label = { Text(data.id.label(usePace)) },
                            leadingIcon = { Swatch(data.id) },
                            modifier = Modifier.semantics { stateDescription = state },
                        )
                    }
                }
            }
            if (distanceTrack != null) {
                DomainToggle(byDistance, onChange = { byDistance = it })
            }
            if (plotted.isEmpty()) {
                Text(
                    stringResource(R.string.workout_chart_none_selected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                focused?.let { RangeLine(it, usePace, unitFormatter, locale) }
                OverlayPlot(
                    plotted = plotted,
                    cursor = cursor,
                    onCursor = { cursor = it },
                    zones = if (plotted.any { it.data.id == OverlaySeriesId.HEART_RATE }) heartRateZones else null,
                    description = "$title. $summary",
                )
                ChartXAxisWithYAxis {
                    if (distanceMode && distanceTrack != null) {
                        DistanceAxisLabels(distanceTrack.totalMeters, unitFormatter)
                    } else {
                        SessionAxisLabels(axis = axis)
                    }
                }
                cursor?.let { at ->
                    Readout(plotted, at, axis, distanceMode, distanceTrack, usePace, unitFormatter, locale)
                }
            }
        }
    }
}

@Composable
private fun chartSummary(plotted: List<PlottedSeries>, pace: Boolean, unitFormatter: UnitFormatter, locale: java.util.Locale): String {
    val template = stringResource(R.string.workout_chart_summary_item, "%1\$s", "%2\$s", "%3\$s")
    val labels = plotted.map { it.data.id.label(pace) }
    return plotted.indices.joinToString(". ") { i ->
        val s = plotted[i]
        template.replace("%1\$s", labels[i])
            .replace("%2\$s", s.data.id.format(s.data.min, unitFormatter, pace, locale))
            .replace("%3\$s", s.data.id.format(s.data.max, unitFormatter, pace, locale))
    }
}

@Composable
private fun Swatch(id: OverlaySeriesId) {
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val color = id.color()
    Canvas(Modifier.size(width = SwatchWidth, height = SwatchHeight + Spacing.xs)) {
        val y = size.height / 2
        drawLine(
            color = color,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = SwatchHeight.toPx(),
            pathEffect = id.dash(density / 2),
        )
    }
}

@Composable
private fun DomainToggle(byDistance: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        FilterChip(selected = !byDistance, onClick = { onChange(false) }, label = { Text(stringResource(R.string.workout_chart_axis_time)) })
        FilterChip(selected = byDistance, onClick = { onChange(true) }, label = { Text(stringResource(R.string.workout_chart_axis_distance)) })
    }
}

@Composable
private fun DistanceAxisLabels(totalMeters: Double, unitFormatter: UnitFormatter) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(0.0, totalMeters / 2, totalMeters).forEach {
            Text(unitFormatter.distance(it).text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RangeLine(series: PlottedSeries, pace: Boolean, unitFormatter: UnitFormatter, locale: java.util.Locale) {
    val id = series.data.id
    Text(
        text = stringResource(
            R.string.workout_chart_range,
            id.label(pace),
            id.format(series.data.min, unitFormatter, pace, locale),
            id.format(series.data.max, unitFormatter, pace, locale),
        ),
        style = MaterialTheme.typography.labelMedium,
        color = id.color(),
    )
}

@Composable
private fun Readout(
    plotted: List<PlottedSeries>,
    at: Float,
    axis: SessionAxis,
    byDistance: Boolean,
    track: OverlayDistanceTrack?,
    pace: Boolean,
    unitFormatter: UnitFormatter,
    locale: java.util.Locale,
) {
    val position = if (byDistance && track != null) {
        unitFormatter.distance(track.totalMeters * at).text
    } else {
        formatElapsedChartLabel(axis.elapsedAt(at))
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs), modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Text(position, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        plotted.forEach { s ->
            val near = nearestOverlayPoint(s.points, at)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Swatch(s.data.id)
                Spacer(Modifier.width(Spacing.sm))
                Text(s.data.id.label(pace), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    near?.let { s.data.id.format(it.value, unitFormatter, pace, locale) } ?: "–",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun OverlayPlot(
    plotted: List<PlottedSeries>,
    cursor: Float?,
    onCursor: (Float?) -> Unit,
    zones: HeartRateZones.Bounds?,
    description: String,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val cursorColor = MaterialTheme.colorScheme.onSurface
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(ChartHeight)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                detectTapGestures { onCursor((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { onCursor((it.x / size.width).coerceIn(0f, 1f)) },
                    onHorizontalDrag = { change, _ -> onCursor((change.position.x / size.width).coerceIn(0f, 1f)) },
                )
            },
    ) {
        val pad = ChartPad.toPx()
        val usable = size.height - 2 * pad
        fun y(norm: Float) = size.height - pad - norm * usable
        listOf(0f, 0.5f, 1f).forEach {
            drawLine(grid.copy(alpha = Emphasis.subtle), Offset(0f, y(it)), Offset(size.width, y(it)), strokeWidth = 1f)
        }
        plotted.firstOrNull { it.data.id == OverlaySeriesId.HEART_RATE }?.let { hr -> drawZoneLines(hr.data, zones, grid, ::y) }
        // The height profile is the ground: filled, behind the lines.
        plotted.sortedBy { it.data.id != OverlaySeriesId.ELEVATION }.forEach { drawSeries(it, ::y, density) }
        cursor?.let {
            drawLine(cursorColor.copy(alpha = Emphasis.strong), Offset(it * size.width, 0f), Offset(it * size.width, size.height), strokeWidth = 2f)
            plotted.forEach { s ->
                nearestOverlayPoint(s.points, it)?.let { p ->
                    drawCircle(s.data.id.color(), radius = 4.dp.toPx(), center = Offset(p.x * size.width, y(normalizeOverlayValue(p.value, s.data.min, s.data.max))))
                }
            }
        }
    }
}

private fun DrawScope.drawZoneLines(hr: OverlayData, zones: HeartRateZones.Bounds?, color: Color, y: (Float) -> Float) {
    zones ?: return
    zones.lowerBpm.forEach { bpm ->
        if (bpm > hr.min && bpm < hr.max) {
            val yy = y(normalizeOverlayValue(bpm.toDouble(), hr.min, hr.max))
            drawLine(
                color.copy(alpha = Emphasis.disabled),
                Offset(0f, yy),
                Offset(size.width, yy),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f)),
            )
        }
    }
}

private fun DrawScope.drawSeries(series: PlottedSeries, y: (Float) -> Float, density: Float) {
    val id = series.data.id
    val color = id.color()
    val line = Path()
    val area = Path()
    var open = false
    var lastX = 0f
    series.points.forEach { p ->
        val x = p.x * size.width
        val yy = y(normalizeOverlayValue(p.value, series.data.min, series.data.max))
        if (!open || p.gapBefore) {
            if (open && id == OverlaySeriesId.ELEVATION) {
                area.lineTo(lastX, y(0f))
                area.close()
            }
            line.moveTo(x, yy)
            if (id == OverlaySeriesId.ELEVATION) {
                area.moveTo(x, y(0f))
                area.lineTo(x, yy)
            }
            open = true
        } else {
            line.lineTo(x, yy)
            if (id == OverlaySeriesId.ELEVATION) area.lineTo(x, yy)
        }
        lastX = x
    }
    if (open && id == OverlaySeriesId.ELEVATION) {
        area.lineTo(lastX, y(0f))
        area.close()
        drawPath(area, color.copy(alpha = Emphasis.wash))
    }
    drawPath(line, color, style = Stroke(width = LineWidth.toPx(), cap = StrokeCap.Round, pathEffect = id.dash(density)))
}
