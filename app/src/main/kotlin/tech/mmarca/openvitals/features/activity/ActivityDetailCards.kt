package tech.mmarca.openvitals.features.activity

import android.text.format.DateUtils
import tech.mmarca.openvitals.ui.theme.Spacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.health.connect.client.records.ExerciseSegment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.healthcalculations.model.CaloriesBurnedSource
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.ExerciseLapData
import tech.mmarca.healthcalculations.model.ExerciseRouteData
import tech.mmarca.healthcalculations.model.ExerciseRoutePoint
import tech.mmarca.healthcalculations.model.ExerciseRouteStatus
import tech.mmarca.healthcalculations.model.ExerciseSegmentData
import tech.mmarca.healthcalculations.model.SpeedSample
import java.time.Instant
import tech.mmarca.openvitals.ui.components.SessionPause
import tech.mmarca.healthcalculations.model.movingDurationMs
import tech.mmarca.healthcalculations.model.pausedDurationMs
import tech.mmarca.openvitals.features.activity.maps.OfflineRouteMapOrPreview
import tech.mmarca.openvitals.ui.components.AccentIconChip
import tech.mmarca.openvitals.ui.components.DetailRow
import tech.mmarca.openvitals.ui.components.CollapsibleSectionCard
import tech.mmarca.openvitals.ui.components.DetailSectionCard
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton
import tech.mmarca.openvitals.ui.components.DataSourceEducationLink
import tech.mmarca.openvitals.healthconnect.SyncedSourceOverlay
import tech.mmarca.openvitals.ui.components.SourceChip
import tech.mmarca.openvitals.ui.theme.WorkoutColor
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

@Composable
internal fun WorkoutSummaryCard(
    workout: ExerciseData,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    onManageDataSources: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val zone = ZoneId.systemDefault()
    val start = workout.startTime.atZone(zone)
    val end = workout.endTime.atZone(zone)

    OpenVitalsCard(
        modifier = modifier,

    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentIconChip(
                        icon = exerciseTypeIcon(workout.exerciseType, workout.notes),
                        color = WorkoutColor,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            text = workout.title ?: exerciseTypeLabel(workout.exerciseType, workout.notes),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        // Without a title of its own the type is the title already: say it once.
                        if (workout.title != null) {
                            Text(
                                text = exerciseTypeLabel(workout.exerciseType, workout.notes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                SourceChip(
                    source = workout.source,
                    synced = SyncedSourceOverlay.isSyncedRecord(workout.clientRecordId),
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = unitFormatter.duration(workout.durationMs),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = WorkoutColor,
            )
            Text(
                text = "${formatDateTime(start, dateTimeFormatterProvider)} – ${formatDateTime(end, dateTimeFormatterProvider)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DataSourceEducationLink(
                onManageDataSources = onManageDataSources,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/**
 * The figures the headline tiles already carry, which the grid below them does not repeat: the duration is the
 * summary's, a distance, pace or speed, heart rate and calories are [WorkoutKeyStats]'s.
 */
internal data class KeyStatsShown(
    val distance: Boolean,
    val pace: Boolean,
    val speed: Boolean,
    val heartRate: Boolean,
    val totalCalories: Boolean,
    val activeCalories: Boolean,
)

internal fun ExerciseData.keyStatsShown(unitFormatter: UnitFormatter): KeyStatsShown {
    val paceOrSpeed = averagePaceOrSpeed(unitFormatter) != null
    val total = totalCaloriesKcal?.takeIf { it > 0.0 } != null
    return KeyStatsShown(
        distance = totalDistanceMeters?.takeIf { it > 0.0 } != null,
        pace = paceOrSpeed && readByPace(),
        speed = paceOrSpeed && !readByPace(),
        heartRate = averageHeartRateBpm?.takeIf { it > 0 } != null,
        totalCalories = total,
        activeCalories = !total && activeCaloriesKcal?.takeIf { it > 0.0 } != null,
    )
}

/** Whether the segments hold more than a pause: a lone pause is the moving time's business, not a card. */
internal fun List<ExerciseSegmentData>.worthACard(): Boolean =
    any { it.segmentType != ExerciseSegment.EXERCISE_SEGMENT_TYPE_PAUSE }

/** What the table of further metrics holds: a value each, nothing the tiles carry and no row without a value. */
@Composable
internal fun MetricsCard(
    workout: ExerciseData,
    unitFormatter: UnitFormatter,
    modifier: Modifier = Modifier,
) {
    val shown = workout.keyStatsShown(unitFormatter)
    val cells = mutableListOf<Pair<String, String>>()
    fun cell(label: String, value: String?) {
        if (value != null) cells += label to value
    }
    if (workout.pausedDurationMs() > 0L) {
        cell(stringResource(R.string.detail_moving_time), unitFormatter.duration(workout.movingDurationMs()))
    }
    cell(stringResource(R.string.metric_steps), workout.steps?.let { unitFormatter.count(it) })
    if (!shown.distance) {
        // A non-positive total is no distance: the route card's laps row then shows the laps' total instead.
        cell(stringResource(R.string.metric_distance), workout.totalDistanceMeters?.takeIf { it > 0.0 }?.let { unitFormatter.distance(it).text })
    }
    if (!shown.speed) {
        cell(stringResource(R.string.metric_average_speed), workout.averageSpeed(unitFormatter)?.text.takeIf { !shown.pace })
    }
    cell(stringResource(R.string.metric_recorded_speed), workout.averageSpeedMetersPerSecond?.let { unitFormatter.speed(it).text })
    if (!shown.heartRate) {
        cell(stringResource(R.string.metric_average_heart_rate), workout.averageHeartRateBpm?.let { unitFormatter.heartRate(it).text })
    }
    cell(stringResource(R.string.metric_average_power), workout.averagePowerWatts?.let { unitFormatter.power(it).text })
    cell(stringResource(R.string.metric_steps_cadence), workout.averageStepsCadenceRate?.let { unitFormatter.cadence(it).text })
    cell(stringResource(R.string.metric_cycling_cadence), workout.averageCyclingCadenceRpm?.let { unitFormatter.cadence(it).text })
    // The tile says the total; an estimate's mark lives here.
    val estimated = workout.totalCaloriesSource == CaloriesBurnedSource.ESTIMATED_ACTIVE_AND_BMR
    if (!shown.totalCalories || estimated) {
        cell(
            stringResource(R.string.metric_calories_burned),
            workout.totalCaloriesKcal?.let { calories ->
                val value = unitFormatter.energy(calories).text
                if (estimated) stringResource(R.string.calories_estimated_value, value) else value
            },
        )
    }
    if (!shown.activeCalories) {
        cell(stringResource(R.string.metric_active_calories), workout.activeCaloriesKcal?.let { unitFormatter.energy(it).text })
    }
    cell(stringResource(R.string.metric_wheelchair_pushes), workout.wheelchairPushes?.takeIf { it > 0 }?.let { unitFormatter.count(it) })
    cell(stringResource(R.string.metric_floors_climbed), workout.floorsClimbed?.let { unitFormatter.count(it) })
    cell(stringResource(R.string.metric_elevation_gained), workout.elevationGainedMeters?.let { unitFormatter.elevation(it).text })
    if (cells.isEmpty()) return
    CollapsibleSectionCard(title = stringResource(R.string.detail_metrics), modifier = modifier) {
        FigureGrid(cells)
    }
}

/** Figures three to a row, each its value over its label. */
@Composable
internal fun FigureGrid(cells: List<Pair<String, String>>) {
    Column {
        cells.chunked(3).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
                row.forEach { (label, value) ->
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun SessionDetailsCard(
    workout: ExerciseData,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    modifier: Modifier = Modifier,
) {
    val zone = ZoneId.systemDefault()
    val start = workout.startTime.atZone(zone)
    val end = workout.endTime.atZone(zone)
    val device = workout.device
    val notAvailable = stringResource(R.string.not_available)

    CollapsibleSectionCard(title = stringResource(R.string.detail_session_details), modifier = modifier) {
        DetailRow(stringResource(R.string.detail_type), exerciseTypeLabel(workout.exerciseType, workout.notes))
        DetailRow(stringResource(R.string.detail_started), formatDateTime(start, dateTimeFormatterProvider))
        DetailRow(stringResource(R.string.detail_ended), formatDateTime(end, dateTimeFormatterProvider))
        DetailRow(stringResource(R.string.detail_start_zone), workout.startZoneOffset?.id ?: notAvailable)
        DetailRow(stringResource(R.string.detail_end_zone), workout.endZoneOffset?.id ?: notAvailable)
        DetailRow(stringResource(R.string.detail_recording), recordingMethodLabel(workout.recordingMethod))
        DetailRow(stringResource(R.string.detail_source_package), workout.source)
        DetailRow(stringResource(R.string.detail_device_type), deviceTypeLabel(device?.type))
        DetailRow(stringResource(R.string.detail_device_maker), device?.manufacturer ?: notAvailable)
        DetailRow(stringResource(R.string.detail_device_model), device?.model ?: notAvailable)
        DetailRow(stringResource(R.string.detail_last_modified), workout.lastModifiedTime?.atZone(zone)?.let {
            formatDateTime(it, dateTimeFormatterProvider)
        } ?: notAvailable)
        DetailRow(stringResource(R.string.detail_record_id), workout.id)
        DetailRow(stringResource(R.string.detail_client_record_id), workout.clientRecordId ?: notAvailable)
        DetailRow(stringResource(R.string.detail_client_version), workout.clientRecordVersion?.toString() ?: notAvailable)
        DetailRow(stringResource(R.string.detail_planned_session_id), workout.plannedExerciseSessionId ?: notAvailable)
        DetailRow(stringResource(R.string.detail_notes), workout.notes?.takeIf { it.isNotBlank() } ?: notAvailable)
    }
}

@Composable
internal fun SegmentsCard(
    segments: List<ExerciseSegmentData>,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    modifier: Modifier = Modifier,
) {
    DetailSectionCard(title = stringResource(R.string.detail_segments), modifier = modifier) {
        if (segments.isEmpty()) {
            Text(
                text = stringResource(R.string.message_no_segments),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            segments.sortedBy { it.startTime }.forEachIndexed { index, segment ->
                if (index > 0) Spacer(Modifier.height(12.dp))
                SegmentBlock(
                    segment = segment,
                    unitFormatter = unitFormatter,
                    dateTimeFormatterProvider = dateTimeFormatterProvider,
                )
            }
        }
    }
}

@Composable
internal fun LapsCard(
    laps: List<ExerciseLapData>,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    modifier: Modifier = Modifier,
) {
    DetailSectionCard(title = stringResource(R.string.detail_laps), modifier = modifier) {
        if (laps.isEmpty()) {
            Text(
                text = stringResource(R.string.message_no_laps),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            laps.sortedBy { it.startTime }.forEachIndexed { index, lap ->
                if (index > 0) Spacer(Modifier.height(12.dp))
                LapBlock(
                    index = index,
                    lap = lap,
                    unitFormatter = unitFormatter,
                    dateTimeFormatterProvider = dateTimeFormatterProvider,
                )
            }
        }
    }
}

@Composable
internal fun RouteCard(
    route: ExerciseRouteData,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    onOpenRouteInMap: (() -> Unit)? = null,
    routeGapMeters: Int? = null,
    sessionStart: Instant? = null,
    sessionEnd: Instant? = null,
    pauses: List<SessionPause> = emptyList(),
    speedSamples: List<SpeedSample> = emptyList(),
    modifier: Modifier = Modifier,
) {
    // The breaks the recorder drew, found again: a pause or a lost fix is not a straight line.
    val points = remember(route.points) { route.points.sortedBy { it.time } }
    val routeBreakIndexes = remember(points, routeGapMeters) { points.routeGapBreakIndexes(routeGapMeters) }
    DetailSectionCard(title = stringResource(R.string.detail_route), modifier = modifier) {
        when (route.status) {
            ExerciseRouteStatus.DATA -> {
                if (route.points.isEmpty()) {
                    Text(
                        text = stringResource(R.string.message_no_route_points),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    OfflineRouteMapOrPreview(
                        points = points,
                        routeBreakIndexes = routeBreakIndexes,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    if (points.first().time < points.last().time) {
                        ExploreRouteButton(
                            points = points,
                            breaks = routeBreakIndexes,
                            start = sessionStart ?: points.first().time,
                            end = sessionEnd ?: points.last().time,
                            pauses = pauses,
                            speeds = speedSamples,
                            units = unitFormatter,
                        )
                    }
                    if (onOpenRouteInMap != null) {
                        OpenVitalsOutlinedButton(
                            onClick = onOpenRouteInMap,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Map,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.activity_route_open_in_map),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                    DetailRow(stringResource(R.string.detail_points), route.points.size.toString())
                    route.points.minByOrNull { it.time }?.let { point ->
                        DetailRow(stringResource(R.string.detail_start_point), formatRoutePoint(point, unitFormatter, dateTimeFormatterProvider))
                    }
                    route.points.maxByOrNull { it.time }?.let { point ->
                        DetailRow(stringResource(R.string.detail_end_point), formatRoutePoint(point, unitFormatter, dateTimeFormatterProvider))
                    }
                }
            }
            ExerciseRouteStatus.CONSENT_REQUIRED -> {
                Text(
                    text = stringResource(R.string.message_route_consent_required),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExerciseRouteStatus.NO_DATA -> {
                Text(
                    text = stringResource(R.string.message_no_route_data),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SegmentBlock(
    segment: ExerciseSegmentData,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
) {
    val zone = ZoneId.systemDefault()
    val start = segment.startTime.atZone(zone)
    val end = segment.endTime.atZone(zone)

    Text(
        text = exerciseSegmentLabel(segment.segmentType),
        style = MaterialTheme.typography.titleSmall,
    )
    DetailRow(stringResource(R.string.detail_time), formatTimeRange(start, end, dateTimeFormatterProvider))
    segment.setIndex?.let { setIndex ->
        DetailRow(stringResource(R.string.detail_set), unitFormatter.count(setIndex + 1))
    }
    // With seconds: a plan's step may last 25 of them.
    DetailRow(stringResource(R.string.detail_duration), DateUtils.formatElapsedTime(segment.durationMs / 1_000))
    DetailRow(
        stringResource(R.string.detail_repetitions),
        if (segment.repetitions > 0) unitFormatter.count(segment.repetitions) else stringResource(R.string.not_recorded),
    )
    segment.weightKg?.let { weightKg ->
        DetailRow(stringResource(R.string.detail_weight), unitFormatter.weight(weightKg).text)
    }
}

@Composable
private fun LapBlock(
    index: Int,
    lap: ExerciseLapData,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
) {
    val zone = ZoneId.systemDefault()
    val start = lap.startTime.atZone(zone)
    val end = lap.endTime.atZone(zone)

    Text(
        text = stringResource(R.string.detail_lap, index + 1),
        style = MaterialTheme.typography.titleSmall,
    )
    DetailRow(stringResource(R.string.detail_time), formatTimeRange(start, end, dateTimeFormatterProvider))
    DetailRow(stringResource(R.string.detail_duration), unitFormatter.duration(lap.durationMs))
    DetailRow(
        stringResource(R.string.detail_length),
        lap.lengthMeters?.let { unitFormatter.distance(it).text } ?: stringResource(R.string.not_recorded),
    )
}

private fun formatDateTime(
    value: ZonedDateTime,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
): String = dateTimeFormatterProvider.mediumDateTime().format(value)

private fun formatTimeRange(
    start: ZonedDateTime,
    end: ZonedDateTime,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
): String =
    if (start.toLocalDate() == end.toLocalDate()) {
        "${dateTimeFormatterProvider.shortTime().format(start)} – ${dateTimeFormatterProvider.shortTime().format(end)}"
    } else {
        "${formatDateTime(start, dateTimeFormatterProvider)} – ${formatDateTime(end, dateTimeFormatterProvider)}"
    }

@Composable
private fun formatRoutePoint(
    point: ExerciseRoutePoint,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
): String {
    val zone = ZoneId.systemDefault()
    val parts = mutableListOf(
        String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude),
        formatDateTime(point.time.atZone(zone), dateTimeFormatterProvider),
    )
    val altitudeMeters = point.altitudeMeters
    if (altitudeMeters != null) {
        parts += stringResource(R.string.detail_altitude, unitFormatter.elevation(altitudeMeters).text)
    }
    val horizontalAccuracyMeters = point.horizontalAccuracyMeters
    if (horizontalAccuracyMeters != null) {
        parts += stringResource(
            R.string.detail_horizontal_accuracy,
            unitFormatter.elevation(horizontalAccuracyMeters).text,
        )
    }
    val verticalAccuracyMeters = point.verticalAccuracyMeters
    if (verticalAccuracyMeters != null) {
        parts += stringResource(
            R.string.detail_vertical_accuracy,
            unitFormatter.elevation(verticalAccuracyMeters).text,
        )
    }
    return parts.joinToString("\n")
}
