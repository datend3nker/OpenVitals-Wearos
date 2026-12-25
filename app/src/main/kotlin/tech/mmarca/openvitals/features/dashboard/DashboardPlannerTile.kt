package tech.mmarca.openvitals.features.dashboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import tech.mmarca.healthcalculations.insights.FastingPhase
import tech.mmarca.healthcalculations.insights.stateAt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.DisplayValue
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.PlannerSettings
import tech.mmarca.openvitals.domain.preferences.DashboardWidgetSize
import tech.mmarca.openvitals.features.planner.titleRes

private const val TickMillis = 30_000L

/**
 * The diet and fasting planner's tile, about now whichever day the dashboard shows. Small, it is
 * the next time that matters; given more room it also lists the goal, the window and the fast.
 * Only the stored plan: nothing is read from Health Connect for it.
 */
internal fun MutableList<DashboardWidgetSpec>.addPlannerTile(
    model: DashboardWidgetDisplayModel,
    title: String,
    meta: DashboardWidgetMeta,
    onClick: (() -> Unit)?,
) {
    add(
        DashboardWidgetSpec(model.id, title) { modifier, size ->
            val settings = model.planner ?: PlannerSettings()
            val formatters = remember { DateTimeFormatterProvider() }
            // The text changes with the clock, not only with the settings.
            val now by produceState(Instant.now(), settings) {
                while (true) {
                    value = Instant.now()
                    delay(TickMillis)
                }
            }
            val (value, subtitle) = plannerHeadline(settings, now, formatters)
            val lines = plannerLines(settings, now, formatters)
            if (size == DashboardWidgetSize.SMALL || lines.isEmpty()) {
                DashboardPillWidget(
                    title = title,
                    value = DisplayValue(value, ""),
                    icon = meta.icon,
                    accentColor = meta.accentColor,
                    message = subtitle.takeIf { value.isEmpty() },
                    subtitle = subtitle.takeIf { value.isNotEmpty() },
                    modifier = modifier,
                    onClick = onClick,
                )
            } else {
                DashboardLinesTile(
                    title = title,
                    value = value,
                    subtitle = subtitle,
                    subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    icon = meta.icon,
                    accentColor = meta.accentColor,
                    lines = lines,
                    modifier = modifier,
                    onClick = onClick,
                )
            }
        },
    )
}

/** The figure and what it is; an empty figure where the plan has no time to show. */
@Composable
private fun plannerHeadline(
    settings: PlannerSettings,
    now: Instant,
    formatters: DateTimeFormatterProvider,
): Pair<String, String> {
    val zone = ZoneId.systemDefault()
    val active = settings.activeFast
    val goal = settings.goal
    val window = settings.shownWindow()
    return when {
        // A running fast is shown even while a value screening needs is unknown.
        active != null && now >= active.goalAt ->
            "" to stringResource(R.string.fasting_notification_goal_title)
        active != null -> formatters.shortTime().format(active.goalAt.atZone(zone)).let {
            it to stringResource(R.string.planner_fast_until)
        }
        window != null -> {
            val state = window.stateAt(now, zone)
            formatters.shortTime().format(state.until.atZone(zone)) to stringResource(
                if (state.phase == FastingPhase.FASTING) R.string.planner_eating_from else R.string.planner_eating_until,
            )
        }
        goal != null -> "" to stringResource(goal.titleRes())
        else -> "" to stringResource(R.string.planner_summary_none)
    }
}

@Composable
private fun plannerLines(
    settings: PlannerSettings,
    now: Instant,
    formatters: DateTimeFormatterProvider,
): List<DashboardTileLine> {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val time = formatters.shortTime()
    val zone = ZoneId.systemDefault()
    return listOfNotNull(
        settings.goal?.let { DashboardTileLine(Icons.Outlined.Flag, tint, null, stringResource(it.titleRes())) },
        settings.shownWindow()?.let {
            val times = time.format(settings.fasting.eatingStart) + "–" + time.format(settings.fasting.eatingEnd)
            DashboardTileLine(Icons.Outlined.Schedule, tint, null, stringResource(R.string.planner_eating_window) + " " + times)
        },
        settings.activeFast?.takeIf { now < it.goalAt }?.let {
            val since = time.format(it.start.atZone(zone))
            DashboardTileLine(Icons.Outlined.Timer, tint, null, stringResource(R.string.planner_fast_since, since))
        },
    )
}

private fun PlannerSettings.shownWindow() =
    fasting.plan()?.takeIf { fastingAllowed && fasting.kind == FastingKind.WINDOW }
