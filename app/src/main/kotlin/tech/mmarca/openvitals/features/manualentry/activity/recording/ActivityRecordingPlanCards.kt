package tech.mmarca.openvitals.features.manualentry.activity.recording

import tech.mmarca.openvitals.features.manualentry.*
import tech.mmarca.openvitals.features.manualentry.activity.*
import tech.mmarca.openvitals.features.manualentry.activity.recording.*
import tech.mmarca.openvitals.features.manualentry.activity.routeimport.*
import tech.mmarca.openvitals.features.manualentry.body.*
import tech.mmarca.openvitals.features.manualentry.hydration.*
import tech.mmarca.openvitals.features.manualentry.mindfulness.*
import tech.mmarca.openvitals.features.manualentry.vitals.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.ui.components.OpenVitalsButton
import tech.mmarca.openvitals.ui.components.OpenVitalsSurface
import androidx.compose.foundation.layout.PaddingValues
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.features.workoutplans.durationText

/** The plan about to run: what it is, how long, and every step in order. */
@Composable
internal fun ActivityPlanRunSetupCard(
    guidedPlan: ActivityGuidedPlan,
    recordingState: ActivityRecordingState,
    unitFormatter: UnitFormatter,
    modifier: Modifier = Modifier,
) {
    val plannedMinutes = java.time.Duration.ofMillis(guidedPlan.plan.durationMs).toMinutes().coerceAtLeast(1L)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = stringResource(
                R.string.activity_recording_plan_setup_title,
                guidedPlan.plan.title ?: stringResource(guidedPlan.activityType.labelRes),
            ),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(
                R.string.activity_recording_plan_setup_summary,
                pluralStringResource(R.plurals.workout_plan_step_count, guidedPlan.steps.size, guidedPlan.steps.size),
                plannedMinutes,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(
                if (guidedPlan.isTimed) R.string.activity_recording_plan_setup_timed_body else R.string.activity_recording_plan_setup_body,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OpenVitalsSurface(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(Spacing.md),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                guidedPlan.steps.forEachIndexed { index, step ->
                    val rest = step.restSeconds.takeIf { it > 0L }?.let { restSeconds ->
                        val minutes = wholeMinutesOrNull(restSeconds)
                        if (minutes != null) {
                            stringResource(R.string.activity_recording_plan_setup_rest_minutes, minutes)
                        } else {
                            stringResource(R.string.activity_recording_plan_setup_rest, restSeconds)
                        }
                    }
                    val goal = when (step.goalKind) {
                        ActivityPlanGoalKind.REPS -> pluralStringResource(R.plurals.activity_entry_plan_preview_reps, step.goalValue.toInt(), step.goalValue.toInt())
                        ActivityPlanGoalKind.SECONDS -> durationText(step.goalValue)
                    }
                    val weight = step.weightKg?.let { unitFormatter.load(it).text }
                    Text(
                        text = "${index + 1}. " + listOfNotNull(step.displayLabel(), goal, weight, rest).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        guidedPlan.steps.mapNotNull { activityEntryTypeById(it.sensorTypeId) }.distinctBy { it.id }.forEach { type ->
            RecordingGuidancePanel(activityType = type, sensorReadiness = rememberRecordingSensorReadiness(type))
        }
        ActivityRecordingSensorStatusCard(deviceStatuses = recordingState.bleDeviceStatuses)
    }
}

@Composable
internal fun TodayPlanShortcutCard(
    plan: tech.mmarca.openvitals.domain.model.PlannedExerciseData,
    enabled: Boolean,
    onStart: () -> Unit,
) {
    OpenVitalsSurface(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.activity_recording_today_plan_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = plan.title ?: stringResource(R.string.activity_entry_linked_plan_untitled),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            OpenVitalsButton(onClick = onStart, enabled = enabled) {
                Text(stringResource(R.string.activity_entry_hub_start_plan))
            }
        }
    }
}
