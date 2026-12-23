package tech.mmarca.openvitals.features.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import tech.mmarca.healthcalculations.insights.AdaptiveExpenditure
import tech.mmarca.healthcalculations.insights.DietGoal
import tech.mmarca.healthcalculations.insights.DietPlan
import tech.mmarca.healthcalculations.insights.ExpenditureEstimate
import tech.mmarca.healthcalculations.insights.MaintenanceSource
import tech.mmarca.healthcalculations.insights.ScreeningLevel
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.ui.components.OpenVitalsListRow
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.Spacing

@Composable
internal fun DietTab(
    ui: PlannerUi,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    onSetGoal: (DietGoal) -> Unit,
    onOpenPlan: () -> Unit,
    onOpenScreening: () -> Unit,
    onOpenBodyProfile: () -> Unit,
) {
    val eligibility = ui.eligibility ?: return
    val goal = ui.settings.goal
    val verdict = if (goal == DietGoal.WEIGHT_LOSS || goal == null) eligibility.weightLoss else eligibility.targets
    val targetsBlocked = eligibility.targets.level == ScreeningLevel.BLOCK
    PlannerList {
        if (verdict.reasons.isNotEmpty()) {
            item {
                ScreeningCard(
                    reasons = verdict.reasons,
                    blocked = verdict.level == ScreeningLevel.BLOCK,
                    title = stringResource(
                        when {
                            targetsBlocked -> R.string.planner_diet_blocked_title
                            verdict.level == ScreeningLevel.BLOCK -> R.string.planner_loss_blocked_title
                            else -> R.string.planner_take_care_title
                        },
                    ),
                    onOpenScreening = onOpenScreening,
                    onOpenBodyProfile = onOpenBodyProfile,
                )
            }
        }
        if (!targetsBlocked) {
            if (goal == null) {
                item {
                    GoalChooser(
                        lossBlocked = eligibility.weightLoss.level == ScreeningLevel.BLOCK,
                        onSetGoal = onSetGoal,
                    )
                }
            } else {
                item { TargetsCard(ui, goal, unitFormatter, onOpenPlan, onOpenBodyProfile) }
            }
        }
        item { WeightCard(ui, unitFormatter, dateTimeFormatterProvider) }
        if (!targetsBlocked) {
            item { ExpenditureCard(ui, unitFormatter) }
        }
        item { SourcesCard(DietSources) }
    }
}

@Composable
private fun GoalChooser(lossBlocked: Boolean, onSetGoal: (DietGoal) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(R.string.planner_choose_goal), style = MaterialTheme.typography.titleMedium)
        DietGoal.entries.forEach { goal ->
            val blocked = lossBlocked && goal == DietGoal.WEIGHT_LOSS
            OpenVitalsListRow(
                title = stringResource(goal.titleRes()),
                icon = when (goal) {
                    DietGoal.WEIGHT_LOSS -> Icons.Outlined.MonitorWeight
                    DietGoal.MUSCLE_GAIN -> Icons.Outlined.FitnessCenter
                    DietGoal.GENERAL_HEALTH -> Icons.Outlined.Favorite
                },
                supporting = stringResource(if (blocked) R.string.planner_goal_not_offered else goal.bodyRes()),
                onClick = if (blocked) null else ({ onSetGoal(goal) }),
            )
        }
    }
}

@Composable
private fun TargetsCard(
    ui: PlannerUi,
    goal: DietGoal,
    unitFormatter: UnitFormatter,
    onOpenPlan: () -> Unit,
    onOpenBodyProfile: () -> Unit,
) {
    PlannerCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.planner_today), style = MaterialTheme.typography.titleMedium)
                SecondaryText(stringResource(goal.titleRes()))
            }
            OpenVitalsTextButton(onClick = onOpenPlan) { Text(stringResource(R.string.planner_edit_plan)) }
        }
        when (val plan = ui.dietPlan) {
            is DietPlan.Targets -> TargetRows(ui, goal, plan, unitFormatter)
            is DietPlan.MissingInputs -> {
                val names = plan.inputs.sorted().map { stringResource(it.titleRes()) }.joinToString()
                SecondaryText(stringResource(R.string.planner_missing_inputs, names))
                OpenVitalsOutlinedButton(onClick = onOpenBodyProfile) {
                    Text(stringResource(R.string.planner_open_body_profile))
                }
            }
            // The screening card above says why.
            is DietPlan.Blocked -> SecondaryText(stringResource(R.string.planner_no_targets_for_goal))
            null -> Unit
        }
    }
}

@Composable
private fun TargetRows(
    ui: PlannerUi,
    goal: DietGoal,
    plan: DietPlan.Targets,
    unitFormatter: UnitFormatter,
) {
    val intake = ui.todayIntake
    val ownEnergy = ui.settings.overridesFor(goal).energyKcal != null
    // General health has no calorie target unless the user set one.
    val showEnergyTarget = !ui.lowDayToday && (goal != DietGoal.GENERAL_HEALTH || ownEnergy)
    NutrientRow(
        label = stringResource(R.string.planner_energy),
        eaten = intake?.energyKcal,
        target = plan.energyKcal.takeIf { showEnergyTarget },
        format = { unitFormatter.energy(it).text },
    )
    if (ui.lowDayToday) {
        NoteRow(
            ui.lowDayKcal
                ?.let { stringResource(R.string.planner_low_day_note, unitFormatter.energy(it).text) }
                ?: stringResource(R.string.planner_low_day_note_unknown),
        )
    }
    val grams: @Composable (Double) -> String =
        { stringResource(R.string.planner_grams, unitFormatter.count(it.roundToInt())) }
    NutrientRow(stringResource(R.string.planner_protein), intake?.proteinGrams, plan.proteinGrams, grams)
    NutrientRow(stringResource(R.string.planner_fibre), intake?.fibreGrams, plan.fibreGrams, grams)
    if (intake == null) {
        SecondaryText(
            stringResource(
                if (ui.data?.intakeReadFailed == true) {
                    R.string.planner_intake_unreadable
                } else {
                    R.string.planner_nothing_logged
                },
            ),
        )
    }

    val maintenance = stringResource(
        if (plan.maintenanceSource == MaintenanceSource.MEASURED) {
            R.string.planner_maintenance_measured
        } else {
            R.string.planner_maintenance_formula
        },
        unitFormatter.energy(plan.maintenanceKcal).text,
    )
    SecondaryText(maintenance)
    if (goal != DietGoal.GENERAL_HEALTH && !ui.lowDayToday) {
        SecondaryText(
            stringResource(
                if (plan.weeklyRatePercent < 0) R.string.planner_rate_loss else R.string.planner_rate_gain,
                unitFormatter.percent(abs(plan.weeklyRatePercent), decimals = 2).text,
            ),
        )
    }
    if (goal == DietGoal.MUSCLE_GAIN) NoteRow(stringResource(R.string.planner_muscle_note))
    plan.warnings.sorted().forEach { warning ->
        NoteRow(
            stringResource(warning.textRes()),
            icon = Icons.Outlined.WarningAmber,
            tint = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun NutrientRow(
    label: String,
    eaten: Double?,
    target: Double?,
    format: @Composable (Double) -> String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            // A value the food app does not give is unknown, not zero.
            val eatenText = eaten?.let { format(it) } ?: "–"
            Text(
                text = if (target == null) {
                    eatenText
                } else {
                    stringResource(R.string.planner_of_target, eatenText, format(target))
                },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (target != null && target > 0.0) {
            LinearProgressIndicator(
                progress = { ((eaten ?: 0.0) / target).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
private fun WeightCard(
    ui: PlannerUi,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
) {
    PlannerCard(title = stringResource(R.string.planner_weight_trend)) {
        val latest = ui.weights.lastOrNull()
        if (latest == null) {
            SecondaryText(
                stringResource(
                    if (ui.data?.weightReadFailed == true) {
                        R.string.planner_weight_unreadable
                    } else {
                        R.string.planner_no_weigh_ins
                    },
                ),
            )
            return@PlannerCard
        }
        Text(unitFormatter.bodyMass(latest.weightKg).text, style = MaterialTheme.typography.headlineMedium)
        SecondaryText(
            stringResource(
                R.string.planner_weight_latest,
                dateTimeFormatterProvider.mediumDate().format(latest.date),
            ),
        )
        val change = remember(ui.weights) { weeklyWeightChangeKg(ui.weights, latest.date) }
        SecondaryText(
            when {
                change == null -> stringResource(R.string.planner_weight_no_trend)
                abs(change) < SteadyKgPerWeek -> stringResource(R.string.planner_weight_steady)
                change < 0 -> stringResource(R.string.planner_weight_falling, unitFormatter.bodyMass(-change, 2).text)
                else -> stringResource(R.string.planner_weight_rising, unitFormatter.bodyMass(change, 2).text)
            },
        )
        if (ui.weights.size >= 2) {
            WeightSparkline(
                weights = ui.weights,
                description = stringResource(
                    R.string.planner_weight_chart_description,
                    unitFormatter.bodyMass(ui.weights.first().weightKg).text,
                    unitFormatter.bodyMass(latest.weightKg).text,
                ),
            )
        }
    }
}

@Composable
private fun ExpenditureCard(ui: PlannerUi, unitFormatter: UnitFormatter) {
    PlannerCard(title = stringResource(R.string.planner_expenditure_title)) {
        when (val estimate = ui.expenditure) {
            is ExpenditureEstimate.Measured -> {
                Text(
                    stringResource(R.string.planner_per_day, unitFormatter.energy(estimate.expenditureKcal).text),
                    style = MaterialTheme.typography.headlineMedium,
                )
                SecondaryText(
                    pluralStringResource(
                        R.plurals.planner_expenditure_basis,
                        estimate.completeIntakeDays,
                        estimate.completeIntakeDays,
                        estimate.weighInSpanDays,
                    ),
                )
                if (estimate.excludedDays > 0) {
                    SecondaryText(
                        pluralStringResource(
                            R.plurals.planner_expenditure_excluded,
                            estimate.excludedDays,
                            estimate.excludedDays,
                        ),
                    )
                }
            }
            is ExpenditureEstimate.NotEnoughData -> {
                SecondaryText(stringResource(R.string.planner_expenditure_not_enough))
                SecondaryText(
                    stringResource(
                        R.string.planner_expenditure_progress_weights,
                        estimate.weighInDays,
                        AdaptiveExpenditure.MinWeighInDays,
                        estimate.weighInSpanDays,
                        AdaptiveExpenditure.MinSpanDays,
                    ),
                )
                SecondaryText(
                    stringResource(
                        R.string.planner_expenditure_progress_food,
                        estimate.completeIntakeDays,
                        AdaptiveExpenditure.MinCompleteDays,
                    ),
                )
            }
            null -> Unit
        }
        SecondaryText(
            stringResource(R.string.planner_partial_day_rule, unitFormatter.energy(ui.completeDayKcal).text),
        )
    }
}
