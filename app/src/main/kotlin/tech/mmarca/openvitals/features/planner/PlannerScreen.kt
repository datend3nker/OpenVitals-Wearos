package tech.mmarca.openvitals.features.planner

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.AppBarAction
import tech.mmarca.openvitals.ui.components.DeclareAppBar
import tech.mmarca.openvitals.ui.components.OpenVitalsFilledButton
import tech.mmarca.openvitals.ui.components.ScreenAppBar
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen

private const val DietTabIndex = 0
private const val FastingTabIndex = 1

@Composable
fun PlannerScreen(
    viewModel: PlannerViewModel,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    onOpenScreening: () -> Unit,
    onOpenPlan: () -> Unit,
    onOpenBodyProfile: () -> Unit,
    onOpenTrends: () -> Unit,
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    val answered = ui.settings.answers != null
    DeclareAppBar(
        remember(answered, onOpenScreening) {
            ScreenAppBar(
                actions = if (answered) {
                    listOf(
                        AppBarAction(
                            icon = Icons.Outlined.HealthAndSafety,
                            contentDescription = R.string.planner_edit_answers,
                            onClick = onOpenScreening,
                        ),
                    )
                } else {
                    emptyList()
                },
            )
        },
    )

    if (!answered) {
        PlannerIntro(onOpenScreening)
        return
    }

    // Someone who only set up fasting lands on it.
    var tab by rememberSaveable {
        mutableIntStateOf(
            if (ui.settings.goal == null && ui.settings.fasting.kind != FastingKind.NONE) FastingTabIndex else DietTabIndex,
        )
    }
    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(selected = tab == DietTabIndex, onClick = { tab = DietTabIndex }, text = {
                Text(stringResource(R.string.planner_tab_diet))
            })
            Tab(selected = tab == FastingTabIndex, onClick = { tab = FastingTabIndex }, text = {
                Text(stringResource(R.string.planner_tab_fasting))
            })
        }
        if (tab == DietTabIndex) {
            // Only the diet side reads Health Connect for what it shows.
            WithHealthConnectFeatureScreen(
                feature = HealthConnectFeature.PLANNER,
                isLoading = ui.data == null,
                showInlineSyncBanner = false,
            ) {
                DietTab(
                    ui = ui,
                    unitFormatter = unitFormatter,
                    dateTimeFormatterProvider = dateTimeFormatterProvider,
                    onSetGoal = viewModel::setGoal,
                    onOpenPlan = onOpenPlan,
                    onOpenScreening = onOpenScreening,
                    onOpenBodyProfile = onOpenBodyProfile,
                    onOpenTrends = onOpenTrends,
                )
            }
        } else {
            FastingTab(
                ui = ui,
                viewModel = viewModel,
                dateTimeFormatterProvider = dateTimeFormatterProvider,
                onOpenScreening = onOpenScreening,
                onOpenBodyProfile = onOpenBodyProfile,
                onOpenTrends = onOpenTrends,
            )
        }
    }
}

@Composable
private fun PlannerIntro(onOpenScreening: () -> Unit) {
    PlannerList {
        item {
            PlannerCard(title = stringResource(R.string.planner_intro_title)) {
                SecondaryText(stringResource(R.string.planner_intro_body))
                SecondaryText(stringResource(R.string.planner_intro_questions))
                OpenVitalsFilledButton(onClick = onOpenScreening) {
                    Text(stringResource(R.string.planner_intro_action), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
