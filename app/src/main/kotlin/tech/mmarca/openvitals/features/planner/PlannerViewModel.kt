package tech.mmarca.openvitals.features.planner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tech.mmarca.healthcalculations.insights.ActivityLevel
import tech.mmarca.healthcalculations.insights.DietGoal
import tech.mmarca.healthcalculations.insights.DietOverrides
import tech.mmarca.healthcalculations.insights.FastingPlan
import tech.mmarca.healthcalculations.insights.FastingPreset
import tech.mmarca.healthcalculations.insights.PlannerHealthAnswers
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.PlannerPreferences
import tech.mmarca.openvitals.domain.model.FastRecord
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.FastingSettings
import tech.mmarca.openvitals.domain.model.PlannerSettings
import tech.mmarca.openvitals.features.planner.reminders.FastingReminderSettings

@HiltViewModel
class PlannerViewModel @Inject constructor(
    private val planner: PlannerPreferences,
    private val dataSource: PlannerDataSource,
    private val bodyProfile: BodyProfilePreferences,
    private val reminders: FastingReminderSettings,
    private val screening: FastingScreening,
) : ViewModel() {

    private val data = MutableStateFlow<PlannerHealthData?>(null)
    private var loading: Job? = null

    val uiState: StateFlow<PlannerUi> =
        combine(planner.settings, data) { settings, data -> build(settings, data) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, PlannerUi(planner.settings.value))

    init {
        viewModelScope.launch {
            planner.settings
                .map { Triple(it.fasting, it.activeFast, it.fastingAllowed) }
                .distinctUntilChanged()
                .collect { reminders.applyStoredConfig() }
        }
    }

    private fun build(settings: PlannerSettings, data: PlannerHealthData?): PlannerUi =
        buildPlannerUi(settings, data, LocalDate.now(), ZoneId.systemDefault())

    /** Reads Health Connect and the body profile again; the last figures stay up meanwhile. */
    fun refresh() {
        screening.rescreenInBackground()
        loading?.cancel()
        loading = viewModelScope.launch {
            data.value = dataSource.load(bodyProfile.bodyProfile(), LocalDate.now())
        }
    }

    fun saveAnswers(answers: PlannerHealthAnswers) {
        // Not allowed until the new answers were screened.
        planner.update { it.copy(answers = answers, fastingAllowed = false) }
        screening.rescreenInBackground()
    }

    fun setGoal(goal: DietGoal) = changePlan { it.copy(goal = goal) }

    fun savePlan(goal: DietGoal, activity: ActivityLevel, overrides: DietOverrides) = changePlan {
        it.copy(goal = goal, activity = activity, overrides = it.overrides + (goal to overrides))
    }

    fun selectPreset(preset: FastingPreset) = updateFasting { it.withPreset(preset) }

    /** Moves the window, keeping its length. */
    fun setEatingStart(start: LocalTime) = updateFasting { fasting ->
        val plan = fasting.plan() as? FastingPlan.DailyWindow ?: return@updateFasting fasting
        fasting.copy(eatingStart = start, eatingEnd = start.plus(plan.eatingLength))
    }

    /** False when the window would be outside what is offered; nothing changes then. */
    fun setEatingEnd(end: LocalTime): Boolean {
        val start = planner.settings.value.fasting.eatingStart
        if (!FastingPlan.DailyWindow.isValid(start, end)) return false
        updateFasting { it.copy(eatingEnd = end) }
        return true
    }

    /** False when the days would be none, more than two, or in a row. */
    fun toggleLowDay(day: DayOfWeek): Boolean {
        val days = planner.settings.value.fasting.lowDays
        val next = if (day in days) days - day else days + day
        if (!FastingPlan.WeeklyLowDays.isValid(next)) return false
        updateFasting { it.copy(lowDays = next) }
        return true
    }

    fun clearFastingPlan() = changePlan {
        it.copy(
            fasting = it.fasting.copy(kind = FastingKind.NONE),
            activeFast = null,
            watchStopped = false,
            skipWindowsBefore = null,
        )
    }

    fun setRemindersEnabled(enabled: Boolean) = updateFasting { it.copy(remindersEnabled = enabled) }

    fun sendToWatchAgain() = planner.update { it.copy(watchStopped = false) }

    fun startFast(start: Instant = Instant.now()) {
        if (uiState.value.eligibility == null || uiState.value.fastingBlocked) return
        planner.update { if (!it.fastingAllowed) it else it.startFast(start) }
    }

    fun endFast() = planner.update { it.endFast(Instant.now()) }

    fun discardFast() = planner.update { it.discardFast() }

    fun deleteRecord(record: FastRecord) = planner.update { it.deleteRecord(record) }

    /** A change that may start or remove the plan, so its start day follows. */
    private fun changePlan(change: (PlannerSettings) -> PlannerSettings) =
        planner.update { change(it).datingPlanFrom(it, LocalDate.now()) }

    private fun updateFasting(change: (FastingSettings) -> FastingSettings) = changePlan {
        val fasting = change(it.fasting)
        // A plan without a daily window has nothing to time.
        val active = it.activeFast.takeIf { fasting.kind == FastingKind.WINDOW }
        // Other times are a new plan, also for a watch that stopped the old one.
        val newTimes = fasting.copy(remindersEnabled = it.fasting.remindersEnabled) != it.fasting
        it.copy(
            fasting = fasting,
            activeFast = active,
            watchStopped = it.watchStopped && !newTimes,
            skipWindowsBefore = it.skipWindowsBefore.takeUnless { newTimes },
            planChangedAt = if (newTimes) Instant.now() else it.planChangedAt,
        )
    }
}
