package tech.mmarca.openvitals.features.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import java.time.LocalTime
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import kotlinx.coroutines.delay
import tech.mmarca.healthcalculations.insights.FastingPhase
import tech.mmarca.healthcalculations.insights.FastingPlan
import tech.mmarca.healthcalculations.insights.FastingPreset
import tech.mmarca.healthcalculations.insights.stateAt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.domain.model.FastRecord
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.FastingSettings
import tech.mmarca.openvitals.ui.components.SwitchRow
import tech.mmarca.openvitals.ui.components.OpenVitalsFilledButton
import tech.mmarca.openvitals.ui.components.OpenVitalsIconButton
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.components.rememberNotificationPermissionRequest
import tech.mmarca.openvitals.ui.theme.Spacing

private const val HistoryShown = 7
private const val TickMillis = 10_000L

@Composable
internal fun FastingTab(
    ui: PlannerUi,
    viewModel: PlannerViewModel,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    onOpenScreening: () -> Unit,
    onOpenBodyProfile: () -> Unit,
    onOpenTrends: () -> Unit,
) {
    val verdict = ui.eligibility?.fasting ?: return
    val now by produceState(Instant.now(), ui.settings.activeFast, ui.settings.fasting) {
        while (true) {
            value = Instant.now()
            delay(TickMillis)
        }
    }
    PlannerList {
        if (verdict.reasons.isNotEmpty()) {
            item {
                ScreeningCard(
                    reasons = verdict.reasons,
                    blocked = ui.fastingBlocked,
                    title = stringResource(
                        if (ui.fastingBlocked) {
                            R.string.planner_fasting_blocked_title
                        } else {
                            R.string.planner_take_care_title
                        },
                    ),
                    onOpenScreening = onOpenScreening,
                    onOpenBodyProfile = onOpenBodyProfile,
                )
            }
        }
        // A fast that is already running can always be ended, whatever screening says now.
        val running = ui.settings.fasting.plan() as? FastingPlan.DailyWindow
        if (ui.fastingBlocked && ui.settings.activeFast != null && running != null) {
            item { TimerCard(ui, running, now, viewModel, dateTimeFormatterProvider) }
        }
        if (!ui.fastingBlocked) {
            when (val plan = ui.settings.fasting.plan()) {
                is FastingPlan.DailyWindow -> item {
                    TimerCard(ui, plan, now, viewModel, dateTimeFormatterProvider)
                }
                is FastingPlan.WeeklyLowDays -> item { LowDaysCard(plan, now) }
                null -> Unit
            }
            item { PlanCard(ui, viewModel, dateTimeFormatterProvider) }
        }
        if (ui.settings.history.isNotEmpty()) {
            item { HistoryCard(ui.settings.history, viewModel::deleteRecord, dateTimeFormatterProvider) }
        }
        if (ui.settings.hasPlan) item { TrendsRow(onOpenTrends) }
        item { SourcesCard(FastingSources) }
    }
}

/** A clock time, with the weekday in front when it is not today. */
@Composable
internal fun clockText(at: Instant, now: Instant, formatter: DateTimeFormatterProvider): String {
    val zone = ZoneId.systemDefault()
    val locale = LocalLocale.current.platformLocale
    val local = at.atZone(zone)
    val time = formatter.shortTime().format(local)
    return if (local.toLocalDate() == now.atZone(zone).toLocalDate()) {
        time
    } else {
        stringResource(
            R.string.planner_day_and_time,
            local.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
            time,
        )
    }
}

@Composable
private fun TimerCard(
    ui: PlannerUi,
    plan: FastingPlan.DailyWindow,
    now: Instant,
    viewModel: PlannerViewModel,
    formatter: DateTimeFormatterProvider,
) {
    PlannerCard {
        val active = ui.settings.activeFast
        if (active == null) {
            val state = plan.stateAt(now, ZoneId.systemDefault())
            val fasting = state.phase == FastingPhase.FASTING
            SecondaryText(
                stringResource(if (fasting) R.string.planner_phase_fasting else R.string.planner_phase_eating),
            )
            Text(durationText(state.timeLeft), style = MaterialTheme.typography.displaySmall)
            SecondaryText(
                stringResource(
                    if (fasting) R.string.planner_eating_opens_at else R.string.planner_eating_closes_at,
                    clockText(state.until, now, formatter),
                ),
            )
            OpenVitalsFilledButton(
                onClick = { viewModel.startFast() },
                enabled = ui.settings.fastingAllowed,
            ) {
                Text(stringResource(R.string.planner_start_fast))
            }
            if (fasting) {
                OpenVitalsTextButton(
                    onClick = { viewModel.startFast(state.since) },
                    enabled = ui.settings.fastingAllowed,
                ) {
                    Text(stringResource(R.string.planner_started_at, clockText(state.since, now, formatter)))
                }
            }
        } else {
            val elapsed = Duration.between(active.start, now).coerceAtLeast(Duration.ZERO)
            val reached = elapsed >= active.target
            SecondaryText(
                stringResource(if (reached) R.string.planner_goal_reached else R.string.planner_fasting_now),
            )
            Text(durationText(elapsed), style = MaterialTheme.typography.displaySmall)
            LinearProgressIndicator(
                progress = { (elapsed.toMillis().toFloat() / active.target.toMillis()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                drawStopIndicator = {},
            )
            SecondaryText(
                if (reached) {
                    stringResource(R.string.planner_goal_was, durationText(active.target))
                } else {
                    stringResource(
                        R.string.planner_time_left,
                        durationText(active.target - elapsed),
                        clockText(active.goalAt, now, formatter),
                    )
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OpenVitalsFilledButton(onClick = viewModel::endFast) {
                    Text(stringResource(if (reached) R.string.planner_finish_fast else R.string.planner_break_fast))
                }
                OpenVitalsTextButton(onClick = viewModel::discardFast) {
                    Text(stringResource(R.string.planner_discard_fast))
                }
            }
        }
    }
}

@Composable
private fun LowDaysCard(plan: FastingPlan.WeeklyLowDays, now: Instant) {
    val zone = ZoneId.systemDefault()
    val locale = LocalLocale.current.platformLocale
    val state = plan.stateAt(now, zone)
    val low = state.phase == FastingPhase.LOW_ENERGY_DAY
    val next = state.until.atZone(zone).dayOfWeek.getDisplayName(TextStyle.FULL, locale)
    PlannerCard {
        SecondaryText(stringResource(R.string.planner_today))
        Text(
            stringResource(if (low) R.string.planner_phase_low_day else R.string.planner_phase_normal_day),
            style = MaterialTheme.typography.headlineMedium,
        )
        SecondaryText(
            stringResource(if (low) R.string.planner_normal_again else R.string.planner_next_low_day, next),
        )
        NoteRow(stringResource(R.string.planner_low_day_explained))
    }
}

@Composable
private fun PlanCard(ui: PlannerUi, viewModel: PlannerViewModel, formatter: DateTimeFormatterProvider) {
    val fasting = ui.settings.fasting
    PlannerCard(title = stringResource(R.string.planner_plan_title)) {
        if (fasting.kind == FastingKind.NONE) SecondaryText(stringResource(R.string.planner_pick_plan))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            val selected = fasting.preset()
            FastingPreset.entries.forEach { preset ->
                FilterChip(
                    selected = preset == selected,
                    onClick = { viewModel.selectPreset(preset) },
                    label = { Text(preset.label()) },
                )
            }
        }
        when (val plan = fasting.plan()) {
            is FastingPlan.DailyWindow -> WindowEditor(plan, viewModel, formatter)
            is FastingPlan.WeeklyLowDays -> LowDayEditor(plan.lowDays, viewModel::toggleLowDay)
            null -> Unit
        }
        if (fasting.kind != FastingKind.NONE) {
            ReminderSwitch(fasting, viewModel::setRemindersEnabled)
            if (ui.settings.watchStopped && fasting.kind == FastingKind.WINDOW) {
                NoteRow(stringResource(R.string.planner_watch_stopped))
                OpenVitalsOutlinedButton(onClick = viewModel::sendToWatchAgain) {
                    Text(stringResource(R.string.planner_watch_resume))
                }
            }
            OpenVitalsTextButton(onClick = viewModel::clearFastingPlan) {
                Text(stringResource(R.string.planner_turn_off))
            }
        }
    }
}

@Composable
private fun WindowEditor(
    plan: FastingPlan.DailyWindow,
    viewModel: PlannerViewModel,
    formatter: DateTimeFormatterProvider,
) {
    var rejected by remember { mutableStateOf(false) }
    val locale = LocalLocale.current.platformLocale
    Text(stringResource(R.string.planner_eating_window), style = MaterialTheme.typography.bodyLarge)
    TimesRow(
        times = FastingPlan.EatingTimes(plan.eatingStart, plan.eatingEnd),
        formatter = formatter,
        onStart = { rejected = !viewModel.setEatingStart(it) },
        onEnd = { rejected = !viewModel.setEatingEnd(it) },
    )
    SecondaryText(stringResource(R.string.planner_own_days))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        DayOfWeek.entries.forEach { day ->
            FilterChip(
                selected = day in plan.days,
                onClick = { rejected = !viewModel.toggleDayTimes(day) },
                label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
            )
        }
    }
    DayOfWeek.entries.filter { it in plan.days }.forEach { day ->
        Text(day.getDisplayName(TextStyle.FULL, locale))
        TimesRow(
            times = plan.timesOn(day),
            formatter = formatter,
            onStart = { rejected = !viewModel.setEatingStart(it, day) },
            onEnd = { rejected = !viewModel.setEatingEnd(it, day) },
        )
    }
    if (rejected) {
        NoteRow(
            stringResource(R.string.planner_window_rejected),
            icon = Icons.Outlined.WarningAmber,
            tint = MaterialTheme.colorScheme.error,
        )
    }
    if (plan.shortEatingWindow) {
        NoteRow(stringResource(R.string.planner_short_window_note), icon = Icons.Outlined.WarningAmber)
    }
}

/** The two times of one window, each picked in the time dialog. */
@Composable
private fun TimesRow(
    times: FastingPlan.EatingTimes,
    formatter: DateTimeFormatterProvider,
    onStart: (LocalTime) -> Unit,
    onEnd: (LocalTime) -> Unit,
) {
    // True edits the start, false the end; null shows no dialog.
    var editingStart by rememberSaveable { mutableStateOf<Boolean?>(null) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        OpenVitalsOutlinedButton(onClick = { editingStart = true }) {
            Text(formatter.shortTime().format(times.start))
        }
        Text("–")
        OpenVitalsOutlinedButton(onClick = { editingStart = false }) {
            Text(formatter.shortTime().format(times.end))
        }
    }
    editingStart?.let { start ->
        PlannerTimeDialog(
            title = stringResource(if (start) R.string.planner_eating_from else R.string.planner_eating_until),
            selected = if (start) times.start else times.end,
            onDismiss = { editingStart = null },
            onConfirm = { time ->
                editingStart = null
                if (start) onStart(time) else onEnd(time)
            },
        )
    }
}

@Composable
private fun LowDayEditor(lowDays: Set<DayOfWeek>, toggle: (DayOfWeek) -> Boolean) {
    var rejected by remember { mutableStateOf(false) }
    val locale = LocalLocale.current.platformLocale
    Text(stringResource(R.string.planner_low_days), style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        DayOfWeek.entries.forEach { day ->
            FilterChip(
                selected = day in lowDays,
                onClick = { rejected = !toggle(day) },
                label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
            )
        }
    }
    if (rejected) NoteRow(stringResource(R.string.planner_low_days_rejected))
}

@Composable
private fun ReminderSwitch(fasting: FastingSettings, onChange: (Boolean) -> Unit) {
    val permission = rememberNotificationPermissionRequest()
    SwitchRow(
        title = stringResource(R.string.planner_reminders),
        checked = fasting.remindersEnabled,
        onCheckedChange = { enabled ->
            if (enabled) permission.request { onChange(true) } else onChange(false)
        },
        body = stringResource(
            if (fasting.kind == FastingKind.LOW_DAYS) {
                R.string.planner_reminders_low_days
            } else {
                R.string.planner_reminders_window
            },
        ),
        titleStyle = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun HistoryCard(
    history: List<FastRecord>,
    onDelete: (FastRecord) -> Unit,
    formatter: DateTimeFormatterProvider,
) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    PlannerCard(title = stringResource(R.string.planner_history)) {
        history.take(if (showAll) history.size else HistoryShown).forEach { record ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(durationText(record.length), style = MaterialTheme.typography.bodyLarge)
                    SecondaryText(
                        stringResource(
                            if (record.completed) R.string.planner_history_done else R.string.planner_history_broken,
                            formatter.mediumDate().format(record.start.atZone(ZoneId.systemDefault())),
                            durationText(record.target),
                        ),
                    )
                }
                OpenVitalsIconButton(onClick = { onDelete(record) }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.action_delete))
                }
            }
        }
        if (history.size > HistoryShown) {
            OpenVitalsTextButton(onClick = { showAll = !showAll }) {
                Text(stringResource(if (showAll) R.string.planner_show_less else R.string.planner_show_all))
            }
        }
    }
}
