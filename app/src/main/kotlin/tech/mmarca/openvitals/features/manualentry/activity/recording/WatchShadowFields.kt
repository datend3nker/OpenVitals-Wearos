package tech.mmarca.openvitals.features.manualentry.activity.recording

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.openlink.OpenLinkDevice
import tech.mmarca.openlink.OpenLinkRecordingFeature
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.openwatch.ShadowTargetUnit
import tech.mmarca.openvitals.openwatch.offers
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton

/** The shadow choice for a workout of [exerciseType] on [device]; null where the watch cannot run against one. */
@Composable
internal fun watchShadowSetup(device: OpenLinkDevice?, exerciseType: Int): ShadowSetupState? {
    if (device == null || !device.offers(OpenLinkRecordingFeature.SHADOW)) return null
    val state by hiltViewModel<WatchWorkoutViewModel>().shadow.collectAsStateWithLifecycle()
    return state.takeIf { it.exerciseType == exerciseType } ?: ShadowSetupState(exerciseType = exerciseType)
}

/** Whether a shadow is chosen or being read: it takes the typed plan's place. */
internal val ShadowSetupState?.chosen: Boolean
    get() = this != null && (selected != null || loading)

/**
 * What a workout on the watch aims at: an earlier workout to run against, where the watch can ([shadow]), else or
 * without one a typed plan.
 */
@Composable
internal fun WatchGoalFields(
    shadow: ShadowSetupState?,
    unitFormatter: UnitFormatter,
    planText: String,
    planInvalid: Boolean,
    onPlanChange: (String) -> Unit,
) {
    if (shadow != null) {
        val viewModel = hiltViewModel<WatchWorkoutViewModel>()
        ShadowFields(
            state = shadow,
            unitFormatter = unitFormatter,
            onOpen = { viewModel.loadShadowCandidates(shadow.exerciseType) },
            onSelect = viewModel::selectShadow,
            onTarget = viewModel::setShadowTarget,
        )
    }
    if (!shadow.chosen) WatchWorkoutPlanField(text = planText, invalid = planInvalid, onTextChange = onPlanChange)
}

@Composable
private fun ShadowFields(
    state: ShadowSetupState,
    unitFormatter: UnitFormatter,
    onOpen: () -> Unit,
    onSelect: (String?) -> Unit,
    onTarget: (ShadowTargetUnit, String) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val selected = state.selected
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OpenVitalsOutlinedButton(
            onClick = {
                onOpen()
                picking = true
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(
                if (selected == null) {
                    stringResource(R.string.shadow_pick)
                } else {
                    stringResource(
                        R.string.shadow_chosen,
                        selected.label,
                        unitFormatter.distance(selected.distanceMeters.toDouble()).text,
                        clock(selected.durationSeconds),
                    )
                },
            )
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.unusable) {
            Text(stringResource(R.string.shadow_unusable), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (selected != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.unit == ShadowTargetUnit.PERCENT,
                    onClick = { onTarget(ShadowTargetUnit.PERCENT, state.amount) },
                    label = { Text(stringResource(R.string.shadow_unit_percent)) },
                )
                FilterChip(
                    selected = state.unit == ShadowTargetUnit.SECONDS_PER_KM,
                    onClick = { onTarget(ShadowTargetUnit.SECONDS_PER_KM, state.amount) },
                    label = { Text(stringResource(R.string.shadow_unit_seconds_per_km)) },
                )
            }
            OutlinedTextField(
                value = state.amount,
                onValueChange = { onTarget(state.unit, it) },
                label = { Text(stringResource(R.string.shadow_target_label)) },
                placeholder = { Text("0") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (picking) {
        ShadowDialog(
            state = state,
            unitFormatter = unitFormatter,
            onSelect = {
                picking = false
                onSelect(it)
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun ShadowDialog(state: ShadowSetupState, unitFormatter: UnitFormatter, onSelect: (String?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.shadow_title)) },
        text = {
            val candidates = state.candidates
            Column {
                if (candidates == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    if (candidates.isEmpty() && !state.routesWithheld) Text(stringResource(R.string.shadow_none))
                    if (state.routesWithheld) Text(stringResource(R.string.shadow_routes_withheld), style = MaterialTheme.typography.bodySmall)
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(candidates, key = { it.id }) { ShadowChoice(it, unitFormatter) { onSelect(it.id) } }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        dismissButton = { TextButton(onClick = { onSelect(null) }) { Text(stringResource(R.string.shadow_without)) } },
    )
}

@Composable
private fun ShadowChoice(workout: ExerciseData, unitFormatter: UnitFormatter, onClick: () -> Unit) {
    val date = workout.startTime.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        Text(listOfNotNull(date, workout.title?.takeIf { it.isNotBlank() }).joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
        Text(
            listOfNotNull(workout.totalDistanceMeters?.let { unitFormatter.distance(it).text }, clock((workout.durationMs / 1000).toInt()))
                .joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
