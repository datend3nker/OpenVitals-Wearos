package tech.mmarca.openvitals.features.planner

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.delay
import tech.mmarca.healthcalculations.insights.FastingPhase
import tech.mmarca.healthcalculations.insights.stateAt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.data.repository.contract.PlannerPreferences
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.PlannerSettings
import tech.mmarca.openvitals.ui.components.OpenVitalsListRow

private const val SummaryTickMillis = 30_000L

/** Only the stored plan: the dashboard reads nothing from Health Connect for this row. */
@HiltViewModel
class DashboardPlannerViewModel @Inject constructor(planner: PlannerPreferences) : ViewModel() {
    val settings = planner.settings
}

/** The dashboard's way into the planner: one row that says where the plan stands. */
@Composable
internal fun DashboardPlannerEntry(
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DashboardPlannerViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // The row's text changes with the clock, not only with the settings.
    val now by produceState(Instant.now(), settings) {
        while (true) {
            value = Instant.now()
            delay(SummaryTickMillis)
        }
    }
    OpenVitalsListRow(
        title = stringResource(R.string.screen_planner),
        icon = Icons.Outlined.Restaurant,
        supporting = plannerSummary(settings, now, dateTimeFormatterProvider),
        onClick = onOpen,
        modifier = modifier,
    )
}

@Composable
private fun plannerSummary(
    settings: PlannerSettings,
    now: Instant,
    formatter: DateTimeFormatterProvider,
): String {
    val zone = ZoneId.systemDefault()
    val goal = settings.goal
    val active = settings.activeFast
    val window = settings.fasting.plan()?.takeIf {
        settings.fastingAllowed && settings.fasting.kind == FastingKind.WINDOW
    }
    return when {
        // A running fast is shown even while a value screening needs is unknown.
        active != null && now >= active.goalAt ->
            stringResource(R.string.fasting_notification_goal_title)
        active != null -> stringResource(
            R.string.planner_summary_fasting,
            formatter.shortTime().format(active.goalAt.atZone(zone)),
        )
        window != null -> {
            val state = window.stateAt(now, zone)
            stringResource(
                if (state.phase == FastingPhase.FASTING) {
                    R.string.planner_eating_opens_at
                } else {
                    R.string.planner_eating_closes_at
                },
                formatter.shortTime().format(state.until.atZone(zone)),
            )
        }
        goal != null -> stringResource(goal.titleRes())
        else -> stringResource(R.string.planner_summary_none)
    }
}
