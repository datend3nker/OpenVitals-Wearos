package tech.mmarca.openvitals.features.workoutplans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.preferences.UnitQuantity
import tech.mmarca.openvitals.features.manualentry.activity.rememberLoadInput
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.Emphasis
import tech.mmarca.openvitals.features.manualentry.activity.FieldErrorText
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton

private val GoalFieldWidth = 96.dp

@Composable
internal fun WorkoutPlanBlockCard(
    index: Int,
    block: WorkoutPlanBlockInput,
    state: WorkoutPlanBuilderUiState,
    enabled: Boolean,
    unitFormatter: UnitFormatter,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onNameChanged: (String) -> Unit,
    onRoundsChanged: (String) -> Unit,
    onMoveBlock: (Int) -> Unit,
    onRemoveBlock: () -> Unit,
    onAddExercise: () -> Unit,
    onAddRest: () -> Unit,
    onStepGoalTypeChanged: (String, WorkoutPlanGoalType) -> Unit,
    onStepGoalValueChanged: (String, String) -> Unit,
    onStepDurationUnitChanged: (String, WorkoutPlanDurationUnit) -> Unit,
    onStepSetsChanged: (String, String) -> Unit,
    onStepSetRestChanged: (String, String) -> Unit,
    onStepSetRestUnitChanged: (String, WorkoutPlanDurationUnit) -> Unit,
    onStepWeightChanged: (String, String) -> Unit,
    onStepPaceChanged: (stepId: String, fast: String, slow: String) -> Unit,
    onStepHeartRateChanged: (stepId: String, low: String, high: String) -> Unit,
    onStepTargetKindChanged: (stepId: String, kind: WorkoutPlanTargetKind) -> Unit,
    onStepDescriptionChanged: (String, String) -> Unit,
    onMoveStep: (Int, Int) -> Unit,
    onRemoveStep: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val blockError = state.blockError(block.id)
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.workout_plan_block_title, index + 1),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onMoveBlock(-1) }, enabled = enabled && canMoveUp) {
                    Icon(Icons.Outlined.ArrowUpward, contentDescription = stringResource(R.string.workout_plan_move_up))
                }
                IconButton(onClick = { onMoveBlock(1) }, enabled = enabled && canMoveDown) {
                    Icon(Icons.Outlined.ArrowDownward, contentDescription = stringResource(R.string.workout_plan_move_down))
                }
                IconButton(onClick = onRemoveBlock, enabled = enabled) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.workout_plan_remove))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = block.nameText,
                    onValueChange = onNameChanged,
                    enabled = enabled,
                    singleLine = true,
                    label = { Text(stringResource(R.string.workout_plan_block_name_label)) },
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = block.roundsText,
                    onValueChange = onRoundsChanged,
                    enabled = enabled,
                    singleLine = true,
                    isError = blockError?.kind == WorkoutPlanValidationErrorKind.BLOCK_ROUNDS_INVALID,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(R.string.workout_plan_block_rounds_label)) },
                    modifier = Modifier.width(GoalFieldWidth),
                )
            }
            FieldErrorText(blockError?.message())

            block.steps.forEachIndexed { stepIndex, step ->
                if (stepIndex > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = Emphasis.fill))
                }
                WorkoutPlanStepRow(
                    step = step,
                    errors = state.stepErrors(step.id),
                    enabled = enabled,
                    unitFormatter = unitFormatter,
                    canMoveUp = stepIndex > 0,
                    canMoveDown = stepIndex < block.steps.lastIndex,
                    onGoalTypeChanged = { onStepGoalTypeChanged(step.id, it) },
                    onGoalValueChanged = { onStepGoalValueChanged(step.id, it) },
                    onDurationUnitChanged = { onStepDurationUnitChanged(step.id, it) },
                    onSetsChanged = { onStepSetsChanged(step.id, it) },
                    onSetRestChanged = { onStepSetRestChanged(step.id, it) },
                    onSetRestUnitChanged = { onStepSetRestUnitChanged(step.id, it) },
                    onWeightChanged = { onStepWeightChanged(step.id, it) },
                    onPaceChanged = { fast, slow -> onStepPaceChanged(step.id, fast, slow) },
                    onHeartRateChanged = { low, high -> onStepHeartRateChanged(step.id, low, high) },
                    onTargetKindChanged = { kind -> onStepTargetKindChanged(step.id, kind) },
                    onDescriptionChanged = { onStepDescriptionChanged(step.id, it) },
                    onMoveUp = { onMoveStep(stepIndex, stepIndex - 1) },
                    onMoveDown = { onMoveStep(stepIndex, stepIndex + 1) },
                    onRemove = { onRemoveStep(step.id) },
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OpenVitalsOutlinedButton(
                    onClick = onAddExercise,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                    Text(
                        text = stringResource(R.string.workout_plan_add_exercise),
                        modifier = Modifier.padding(start = Spacing.sm),
                    )
                }
                OpenVitalsOutlinedButton(
                    onClick = onAddRest,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(imageVector = Icons.Outlined.Hotel, contentDescription = null)
                    Text(
                        text = stringResource(R.string.workout_plan_add_rest),
                        modifier = Modifier.padding(start = Spacing.sm),
                    )
                }
            }
        }
    }
}

/** What the goal control offers: reps, a duration typed in seconds or minutes, or a distance in kilometres. */
private enum class GoalChoice(val labelRes: Int) {
    REPS(R.string.workout_plan_goal_reps),
    SECONDS(R.string.workout_plan_goal_seconds_short),
    MINUTES(R.string.workout_plan_goal_minutes_short),
    KM(R.string.workout_plan_goal_km_short),
}

private fun WorkoutPlanStepInput.goalChoice(): GoalChoice = when {
    goalType == WorkoutPlanGoalType.REPETITIONS -> GoalChoice.REPS
    goalType == WorkoutPlanGoalType.DISTANCE -> GoalChoice.KM
    durationUnit == WorkoutPlanDurationUnit.MINUTES -> GoalChoice.MINUTES
    else -> GoalChoice.SECONDS
}

@Composable
private fun WorkoutPlanStepRow(
    step: WorkoutPlanStepInput,
    errors: List<WorkoutPlanValidationError>,
    enabled: Boolean,
    unitFormatter: UnitFormatter,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onGoalTypeChanged: (WorkoutPlanGoalType) -> Unit,
    onGoalValueChanged: (String) -> Unit,
    onDurationUnitChanged: (WorkoutPlanDurationUnit) -> Unit,
    onSetsChanged: (String) -> Unit,
    onSetRestChanged: (String) -> Unit,
    onSetRestUnitChanged: (WorkoutPlanDurationUnit) -> Unit,
    onWeightChanged: (String) -> Unit,
    onPaceChanged: (fast: String, slow: String) -> Unit,
    onHeartRateChanged: (low: String, high: String) -> Unit,
    onTargetKindChanged: (WorkoutPlanTargetKind) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    fun error(kind: WorkoutPlanValidationErrorKind): WorkoutPlanValidationError? = errors.firstOrNull { it.kind == kind }
    val goalError = error(WorkoutPlanValidationErrorKind.STEP_GOAL_INVALID)
    val setsError = error(WorkoutPlanValidationErrorKind.STEP_SETS_INVALID)
    val setRestError = error(WorkoutPlanValidationErrorKind.STEP_SET_REST_INVALID)
    val weightError = error(WorkoutPlanValidationErrorKind.STEP_WEIGHT_INVALID)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (step.kind) {
                        WorkoutPlanStepKind.REST -> stringResource(R.string.workout_plan_step_rest)
                        WorkoutPlanStepKind.ACTIVE,
                        WorkoutPlanStepKind.UNSUPPORTED,
                        -> stepLabel(step)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (step.kind == WorkoutPlanStepKind.UNSUPPORTED) {
                    val summary = step.raw?.let { completionText(it.completion) }
                    Text(
                        text = listOfNotNull(summary, stringResource(R.string.workout_plan_step_unsupported)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onMoveUp, enabled = enabled && canMoveUp) {
                Icon(Icons.Outlined.ArrowUpward, contentDescription = stringResource(R.string.workout_plan_move_up))
            }
            IconButton(onClick = onMoveDown, enabled = enabled && canMoveDown) {
                Icon(Icons.Outlined.ArrowDownward, contentDescription = stringResource(R.string.workout_plan_move_down))
            }
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.workout_plan_remove))
            }
        }

        val targets = step.performanceTargets.mapNotNull { performanceTargetText(it, unitFormatter) }
        if (targets.isNotEmpty()) {
            Text(
                text = stringResource(R.string.workout_plan_targets_kept, targets.joinToString(" · ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (step.kind == WorkoutPlanStepKind.UNSUPPORTED) return@Column

        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step.kind == WorkoutPlanStepKind.ACTIVE) {
                val selected = step.goalChoice()
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    GoalChoice.entries.forEachIndexed { index, choice ->
                        SegmentedButton(
                            selected = selected == choice,
                            onClick = {
                                when (choice) {
                                    GoalChoice.REPS -> onGoalTypeChanged(WorkoutPlanGoalType.REPETITIONS)
                                    GoalChoice.SECONDS -> {
                                        onGoalTypeChanged(WorkoutPlanGoalType.DURATION)
                                        onDurationUnitChanged(WorkoutPlanDurationUnit.SECONDS)
                                    }
                                    GoalChoice.MINUTES -> {
                                        onGoalTypeChanged(WorkoutPlanGoalType.DURATION)
                                        onDurationUnitChanged(WorkoutPlanDurationUnit.MINUTES)
                                    }
                                    GoalChoice.KM -> onGoalTypeChanged(WorkoutPlanGoalType.DISTANCE)
                                }
                            },
                            enabled = enabled,
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = GoalChoice.entries.size),
                        ) {
                            Text(stringResource(choice.labelRes))
                        }
                    }
                }
            } else {
                DurationUnitButtons(
                    unit = step.durationUnit,
                    enabled = enabled,
                    onUnitChanged = onDurationUnitChanged,
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = step.goalValueText,
                onValueChange = onGoalValueChanged,
                enabled = enabled,
                singleLine = true,
                isError = goalError != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (step.goalType == WorkoutPlanGoalType.DISTANCE) KeyboardType.Decimal else KeyboardType.Number,
                ),
                modifier = Modifier.width(GoalFieldWidth),
            )
        }
        FieldErrorText(goalError?.message())

        if (step.kind == WorkoutPlanStepKind.ACTIVE && step.goalType != WorkoutPlanGoalType.REPETITIONS) {
            StepTargetSection(
                step = step,
                enabled = enabled,
                paceError = error(WorkoutPlanValidationErrorKind.STEP_PACE_INVALID),
                heartRateError = error(WorkoutPlanValidationErrorKind.STEP_HEART_RATE_INVALID),
                onKindChanged = onTargetKindChanged,
                onPaceChanged = onPaceChanged,
                onHeartRateChanged = onHeartRateChanged,
            )
        }

        if (step.kind == WorkoutPlanStepKind.ACTIVE) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = step.setsText,
                    onValueChange = onSetsChanged,
                    enabled = enabled,
                    singleLine = true,
                    isError = setsError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(R.string.workout_plan_step_sets_label)) },
                    modifier = Modifier.weight(1f),
                )
                val weightInput = rememberLoadInput(
                    kgText = step.weightKgText,
                    unitSystem = unitFormatter.unitSystem(UnitQuantity.WEIGHT),
                    onKgTextChanged = onWeightChanged,
                )
                OutlinedTextField(
                    value = weightInput.text,
                    onValueChange = weightInput.onTextChanged,
                    enabled = enabled,
                    singleLine = true,
                    isError = weightError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text(stringResource(R.string.workout_plan_step_weight_label, unitFormatter.loadUnit())) },
                    modifier = Modifier.weight(1f),
                )
            }
            FieldErrorText(setsError?.message())
            FieldErrorText(weightError?.message(unitFormatter))
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = step.setRestText,
                    onValueChange = onSetRestChanged,
                    enabled = enabled,
                    singleLine = true,
                    isError = setRestError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(R.string.workout_plan_step_set_rest_label)) },
                    modifier = Modifier.weight(1f),
                )
                DurationUnitButtons(
                    unit = step.setRestUnit,
                    enabled = enabled,
                    onUnitChanged = onSetRestUnitChanged,
                )
            }
            FieldErrorText(setRestError?.message())
            OutlinedTextField(
                value = step.descriptionText,
                onValueChange = onDescriptionChanged,
                enabled = enabled,
                singleLine = true,
                label = { Text(stringResource(R.string.workout_plan_step_description_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** "sec | min" for a duration field. */
@Composable
private fun DurationUnitButtons(
    unit: WorkoutPlanDurationUnit,
    enabled: Boolean,
    onUnitChanged: (WorkoutPlanDurationUnit) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        WorkoutPlanDurationUnit.entries.forEachIndexed { index, choice ->
            SegmentedButton(
                selected = unit == choice,
                onClick = { onUnitChanged(choice) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index = index, count = WorkoutPlanDurationUnit.entries.size),
            ) {
                Text(
                    stringResource(
                        when (choice) {
                            WorkoutPlanDurationUnit.SECONDS -> R.string.workout_plan_goal_seconds_short
                            WorkoutPlanDurationUnit.MINUTES -> R.string.workout_plan_goal_minutes_short
                        },
                    ),
                )
            }
        }
    }
}

/**
 * What a timed or distance step asks the wearer to hold: no target, a pace or a heart rate. Only the range of the
 * chosen kind shows, with its unit, and a pace says what it means for the step's own length.
 */
@Composable
private fun StepTargetSection(
    step: WorkoutPlanStepInput,
    enabled: Boolean,
    paceError: WorkoutPlanValidationError?,
    heartRateError: WorkoutPlanValidationError?,
    onKindChanged: (WorkoutPlanTargetKind) -> Unit,
    onPaceChanged: (fast: String, slow: String) -> Unit,
    onHeartRateChanged: (low: String, high: String) -> Unit,
) {
    Text(text = stringResource(R.string.workout_plan_step_target_title), style = MaterialTheme.typography.labelLarge)
    val kinds = WorkoutPlanTargetKind.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        kinds.forEachIndexed { index, kind ->
            SegmentedButton(
                selected = step.targetKind == kind,
                onClick = { onKindChanged(kind) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index = index, count = kinds.size),
            ) {
                Text(
                    stringResource(
                        when (kind) {
                            WorkoutPlanTargetKind.NONE -> R.string.workout_plan_step_target_none
                            WorkoutPlanTargetKind.PACE -> R.string.workout_plan_step_target_pace
                            WorkoutPlanTargetKind.HEART_RATE -> R.string.workout_plan_step_target_heart_rate
                        },
                    ),
                )
            }
        }
    }
    when (step.targetKind) {
        WorkoutPlanTargetKind.NONE -> Unit
        WorkoutPlanTargetKind.PACE -> {
            RangeFields(
                from = step.paceFastText,
                to = step.paceSlowText,
                onChanged = onPaceChanged,
                fromLabel = R.string.workout_plan_step_pace_fast_label,
                toLabel = R.string.workout_plan_step_pace_slow_label,
                placeholder = stringResource(R.string.workout_plan_step_pace_placeholder),
                suffix = stringResource(R.string.workout_plan_step_pace_suffix),
                keyboardType = KeyboardType.Text,
                enabled = enabled,
                isError = paceError != null,
            )
            FieldErrorText(paceError?.message())
            if (paceError == null) {
                Text(
                    text = paceMeaning(step) ?: stringResource(R.string.workout_plan_step_pace_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        WorkoutPlanTargetKind.HEART_RATE -> {
            RangeFields(
                from = step.heartLowText,
                to = step.heartHighText,
                onChanged = onHeartRateChanged,
                fromLabel = R.string.workout_plan_step_heart_low_label,
                toLabel = R.string.workout_plan_step_heart_high_label,
                placeholder = stringResource(R.string.workout_plan_step_heart_placeholder),
                suffix = stringResource(R.string.workout_plan_step_heart_suffix),
                keyboardType = KeyboardType.Number,
                enabled = enabled,
                isError = heartRateError != null,
            )
            FieldErrorText(heartRateError?.message())
            if (heartRateError == null) {
                Text(
                    text = stringResource(R.string.workout_plan_step_heart_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** One range as two fields with a dash between: the same shape for a pace and a heart rate. */
@Composable
private fun RangeFields(
    from: String,
    to: String,
    onChanged: (from: String, to: String) -> Unit,
    @androidx.annotation.StringRes fromLabel: Int,
    @androidx.annotation.StringRes toLabel: Int,
    placeholder: String,
    suffix: String,
    keyboardType: KeyboardType,
    enabled: Boolean,
    isError: Boolean,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = from,
            onValueChange = { onChanged(it, to) },
            enabled = enabled,
            singleLine = true,
            isError = isError,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            placeholder = { Text(placeholder) },
            label = { Text(stringResource(fromLabel)) },
            suffix = { Text(suffix) },
            modifier = Modifier.weight(1f),
        )
        Text(text = "\u2013", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = to,
            onValueChange = { onChanged(from, it) },
            enabled = enabled,
            singleLine = true,
            isError = isError,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            placeholder = { Text(placeholder) },
            label = { Text(stringResource(toLabel)) },
            suffix = { Text(suffix) },
            modifier = Modifier.weight(1f),
        )
    }
}

/** What a valid pace range means for the step's own goal, "about 14:00 to 15:00 for this distance"; null where it has no such length. */
@Composable
private fun paceMeaning(step: WorkoutPlanStepInput): String? {
    val (fast, slow) = WorkoutPlanRunSteps.paceRange(step.paceFastText, step.paceSlowText) ?: return null
    return when (step.goalType) {
        WorkoutPlanGoalType.DISTANCE -> {
            val metres = WorkoutPlanRunSteps.metresOf(step.goalValueText) ?: return null
            val (min, max) = WorkoutPlanRunSteps.secondsFor(metres, fast, slow)
            stringResource(R.string.workout_plan_step_pace_takes, clockText(min), clockText(max))
        }
        WorkoutPlanGoalType.DURATION -> {
            val seconds = step.goalValueOrNull() ?: return null
            val (min, max) = WorkoutPlanRunSteps.metresFor(seconds, fast, slow)
            stringResource(R.string.workout_plan_step_pace_covers, "%.2f".format(min / 1000.0), "%.2f".format(max / 1000.0))
        }
        WorkoutPlanGoalType.REPETITIONS -> null
    }
}

private fun clockText(seconds: Long): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds % 3600 / 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)
