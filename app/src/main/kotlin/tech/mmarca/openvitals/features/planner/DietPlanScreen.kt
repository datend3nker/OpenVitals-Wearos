package tech.mmarca.openvitals.features.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import tech.mmarca.healthcalculations.insights.ActivityLevel
import tech.mmarca.healthcalculations.insights.DietGoal
import tech.mmarca.healthcalculations.insights.DietOverrides
import tech.mmarca.healthcalculations.insights.DietPlan
import tech.mmarca.healthcalculations.insights.ScreeningLevel
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.OpenVitalsFilledButton
import tech.mmarca.openvitals.ui.theme.Spacing

/** The range each own number must be in: typing mistakes are kept out, advice is the warnings' job. */
internal val EnergyRange = 500.0..8000.0
internal val ProteinRange = 10.0..500.0
internal val FibreRange = 5.0..100.0
internal val RateRange = 0.0..3.0

/** Blank keeps the suggestion (null); anything outside [range] is not accepted. */
internal fun parseOwnValue(text: String, range: ClosedFloatingPointRange<Double>): Result<Double?> {
    if (text.isBlank()) return Result.success(null)
    val value = text.trim().replace(',', '.').toDoubleOrNull()
    return if (value != null && value in range) Result.success(value) else Result.failure(NumberFormatException())
}

private fun Double?.asInput(): String = when {
    this == null -> ""
    this == roundToInt().toDouble() -> roundToInt().toString()
    else -> String.format(Locale.getDefault(), "%.2f", this).trimEnd('0')
}

@Composable
fun DietPlanScreen(viewModel: PlannerViewModel, onDone: () -> Unit) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val eligibility = ui.eligibility ?: return
    val lossBlocked = eligibility.weightLoss.level == ScreeningLevel.BLOCK

    var goal by rememberSaveable { mutableStateOf(ui.settings.goal ?: DietGoal.GENERAL_HEALTH) }
    var activity by rememberSaveable { mutableStateOf(ui.settings.activity) }
    var energy by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var fibre by rememberSaveable { mutableStateOf("") }
    var rate by rememberSaveable { mutableStateOf("") }
    var loadedFor by rememberSaveable { mutableStateOf<DietGoal?>(null) }
    // Each goal keeps its own numbers; switching shows that goal's.
    LaunchedEffect(goal) {
        if (loadedFor == goal) return@LaunchedEffect
        val own = ui.settings.overridesFor(goal)
        energy = own.energyKcal.asInput()
        protein = own.proteinGrams.asInput()
        fibre = own.fibreGrams.asInput()
        rate = own.weeklyRatePercent.asInput()
        loadedFor = goal
    }

    val parsedEnergy = parseOwnValue(energy, EnergyRange)
    val parsedProtein = parseOwnValue(protein, ProteinRange)
    val parsedFibre = parseOwnValue(fibre, FibreRange)
    val parsedRate = parseOwnValue(rate, RateRange)
    val valid = listOf(parsedEnergy, parsedProtein, parsedFibre, parsedRate).all { it.isSuccess }
    val suggested = (ui.dietPlan as? DietPlan.Targets)?.takeIf { goal == ui.settings.goal }

    PlannerList {
        item {
            PlannerCard(title = stringResource(R.string.planner_goal)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    DietGoal.entries.forEach { option ->
                        FilterChip(
                            selected = option == goal,
                            enabled = !(lossBlocked && option == DietGoal.WEIGHT_LOSS),
                            onClick = { goal = option },
                            label = { Text(stringResource(option.titleRes())) },
                        )
                    }
                }
                SecondaryText(stringResource(goal.bodyRes()))
            }
        }
        item {
            PlannerCard(title = stringResource(R.string.planner_activity)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    ActivityLevel.entries.forEach { option ->
                        FilterChip(
                            selected = option == activity,
                            onClick = { activity = option },
                            label = { Text(stringResource(option.titleRes())) },
                        )
                    }
                }
                SecondaryText(stringResource(R.string.planner_activity_note))
            }
        }
        item {
            PlannerCard(title = stringResource(R.string.planner_own_numbers)) {
                SecondaryText(stringResource(R.string.planner_own_numbers_note))
                NumberField(
                    R.string.planner_own_energy,
                    energy,
                    { energy = it },
                    parsedEnergy.isFailure,
                    placeholder = suggested?.energyKcal?.takeIf { energy.isBlank() }?.roundToInt()?.toString(),
                )
                NumberField(
                    R.string.planner_own_protein,
                    protein,
                    { protein = it },
                    parsedProtein.isFailure,
                    placeholder = suggested?.proteinGrams?.roundToInt()?.toString(),
                )
                NumberField(
                    R.string.planner_own_fibre,
                    fibre,
                    { fibre = it },
                    parsedFibre.isFailure,
                    placeholder = suggested?.fibreGrams?.roundToInt()?.toString(),
                )
                if (goal != DietGoal.GENERAL_HEALTH) {
                    NumberField(
                        R.string.planner_own_rate,
                        rate,
                        { rate = it },
                        parsedRate.isFailure,
                        placeholder = suggested?.weeklyRatePercent?.let { abs(it).asInput() },
                    )
                }
            }
        }
        item {
            OpenVitalsFilledButton(
                enabled = valid && !(lossBlocked && goal == DietGoal.WEIGHT_LOSS),
                onClick = {
                    viewModel.savePlan(
                        goal,
                        activity,
                        DietOverrides(
                            energyKcal = parsedEnergy.getOrNull(),
                            proteinGrams = parsedProtein.getOrNull(),
                            fibreGrams = parsedFibre.getOrNull(),
                            weeklyRatePercent = parsedRate.getOrNull().takeIf { goal != DietGoal.GENERAL_HEALTH },
                        ),
                    )
                    onDone()
                },
            ) {
                Text(stringResource(R.string.planner_save))
            }
        }
    }
}

@Composable
private fun NumberField(
    label: Int,
    value: String,
    onChange: (String) -> Unit,
    isError: Boolean,
    placeholder: String?,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        placeholder = placeholder?.let { { Text(it) } },
        isError = isError,
        supportingText = if (isError) ({ Text(stringResource(R.string.planner_out_of_range)) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
