package tech.mmarca.openvitals.features.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.mmarca.healthcalculations.insights.PlannerHealthAnswers
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.OpenVitalsFilledButton
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton
import tech.mmarca.openvitals.ui.theme.Spacing

private val Questions = listOf(
    R.string.planner_question_pregnant,
    R.string.planner_question_breastfeeding,
    R.string.planner_question_eating_disorder,
    R.string.planner_question_type1,
    R.string.planner_question_insulin,
)

/** Every question wants a yes or a no; none is filled in for the user. */
@Composable
fun PlannerScreeningScreen(
    viewModel: PlannerViewModel,
    onOpenBodyProfile: () -> Unit,
    onDone: () -> Unit,
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val stored = ui.settings.answers
    val answers = rememberSaveable(
        saver = listSaver(
            save = { list -> list.map { it?.let { yes -> if (yes) 1 else 0 } ?: -1 } },
            restore = { saved -> saved.map { if (it < 0) null else it == 1 }.toMutableStateList() },
        ),
    ) {
        val initial: List<Boolean?> = stored?.let {
            listOf(it.pregnant, it.breastfeeding, it.eatingDisorderHistory, it.type1Diabetes, it.insulinOrSulfonylurea)
        } ?: List(Questions.size) { null }
        mutableStateListOf<Boolean?>().apply { addAll(initial) }
    }
    val complete = remember(answers.toList()) { answers.all { it != null } }

    PlannerList {
        item { SecondaryText(stringResource(R.string.planner_questions_intro)) }
        item {
            PlannerCard {
                Questions.forEachIndexed { index, question ->
                    if (index > 0) HorizontalDivider()
                    Text(stringResource(question), style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        FilterChip(
                            selected = answers[index] == true,
                            onClick = { answers[index] = true },
                            label = { Text(stringResource(R.string.planner_yes)) },
                        )
                        FilterChip(
                            selected = answers[index] == false,
                            onClick = { answers[index] = false },
                            label = { Text(stringResource(R.string.planner_no)) },
                        )
                    }
                }
            }
        }
        item {
            PlannerCard {
                SecondaryText(stringResource(R.string.planner_questions_profile))
                OpenVitalsOutlinedButton(onClick = onOpenBodyProfile) {
                    Text(stringResource(R.string.planner_open_body_profile))
                }
            }
        }
        item {
            OpenVitalsFilledButton(
                enabled = complete,
                onClick = {
                    viewModel.saveAnswers(
                        PlannerHealthAnswers(
                            pregnant = answers[0] == true,
                            breastfeeding = answers[1] == true,
                            eatingDisorderHistory = answers[2] == true,
                            type1Diabetes = answers[3] == true,
                            insulinOrSulfonylurea = answers[4] == true,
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
