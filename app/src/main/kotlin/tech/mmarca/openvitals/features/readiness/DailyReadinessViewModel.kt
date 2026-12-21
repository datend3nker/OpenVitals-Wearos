package tech.mmarca.openvitals.features.readiness

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tech.mmarca.healthcalculations.insights.BodyEnergyTimeline
import tech.mmarca.healthcalculations.insights.DailyReadinessGoalInputs
import tech.mmarca.healthcalculations.insights.DailyReadinessInsight
import tech.mmarca.healthcalculations.insights.DaytimeStressPoint
import tech.mmarca.healthcalculations.insights.StressTrendMaxDays
import tech.mmarca.healthcalculations.insights.MetricDailyGoalKey
import tech.mmarca.healthcalculations.insights.calculateDailyReadiness
import tech.mmarca.healthcalculations.model.DatePeriod
import tech.mmarca.healthcalculations.preferences.SleepWindow
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.performance.HealthDataWriteEpoch
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.performance.ResumeFreshness
import tech.mmarca.openvitals.core.period.TimeRange
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.data.mirror.sync.MirrorSync
import tech.mmarca.openvitals.data.repository.PreferencesRepository
import tech.mmarca.openvitals.data.repository.contract.BodyEnergyCalibrationPreferences
import tech.mmarca.openvitals.data.repository.contract.BodyEnergyRepository
import tech.mmarca.openvitals.data.repository.contract.BodyEnergyTimelineQuery
import tech.mmarca.openvitals.data.repository.contract.DailyGoalPreferences
import tech.mmarca.openvitals.data.repository.contract.HydrationGoalPreferences
import tech.mmarca.openvitals.data.repository.contract.PeriodPreferences
import tech.mmarca.openvitals.data.repository.contract.SleepWindowPreferences
import tech.mmarca.openvitals.domain.model.DashboardData
import tech.mmarca.openvitals.domain.model.DashboardMetric
import tech.mmarca.openvitals.domain.model.DashboardQuery
import tech.mmarca.openvitals.domain.model.RefreshMode
import tech.mmarca.openvitals.domain.model.toDaySignals
import tech.mmarca.openvitals.domain.preferences.ActivityWeekMode
import tech.mmarca.openvitals.domain.usecase.LoadDashboardDayUseCase
import tech.mmarca.openvitals.healthconnect.HealthConnectManager
import tech.mmarca.openvitals.healthconnect.withHealthConnectReadOutcome

@Immutable
data class DailyReadinessUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val data: DashboardData? = null,
    val insight: DailyReadinessInsight? = null,
    val goals: DailyReadinessGoalInputs = DailyReadinessGoalInputs(),
    /** Off leaves hydration out of the scores: Settings, Recovery, Count hydration. */
    val countHydration: Boolean = true,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
    val sleepWindow: SleepWindow = SleepWindow.Default,
    val activityWeekMode: ActivityWeekMode = ActivityWeekMode.MONDAY_TO_SUNDAY,
    val stressPatterns: StressPatternsState = StressPatternsState.Loading,
    /** The day [stressPatterns] was read for; the card shows it only while this is the selected day. */
    val stressPatternsDate: LocalDate? = null,
    val stressDayGraph: StressDayGraphState = StressDayGraphState.Loading,
    /** The day [stressDayGraph] was read for; the card shows it only while this is the selected day. */
    val stressDayGraphDate: LocalDate? = null,
    val stressTrend: StressTrendState = StressTrendState.Loading,
    val stressTrendDays: Int = StressTrendDefaultDays,
    /** The last day of the trend read in [stressTrend]. */
    val stressTrendEnd: LocalDate? = null,
) {
    /**
     * The selected day's still daytime windows as percent from the daytime baseline; empty without any,
     * and while the data on hand belongs to another day (a switch in flight, or its load failed).
     */
    val daytimeStressCurve: List<DaytimeStressPoint>
        get() = data?.takeIf { it.date == selectedDate }?.daytimeStressCurve.orEmpty()
}

@HiltViewModel
class DailyReadinessViewModel @Inject constructor(
    private val loadDashboardDayUseCase: LoadDashboardDayUseCase,
    private val periodPreferences: PeriodPreferences,
    private val sleepWindowPreferences: SleepWindowPreferences,
    private val dailyGoalPreferences: DailyGoalPreferences,
    private val hydrationGoalPreferences: HydrationGoalPreferences,
    private val calibrationPreferences: BodyEnergyCalibrationPreferences,
    // Loaded beside the dashboard day: readiness needs the measured battery.
    private val bodyEnergyRepository: BodyEnergyRepository,
    private val mirrorSync: MirrorSync? = null,
    // With both, a resume keeps a recent day; without, every resume reloads.
    private val writeEpoch: HealthDataWriteEpoch? = null,
    private val preferencesRepository: PreferencesRepository? = null,
    // Reads the weeks of daytime HRV windows behind the stress patterns; without it the card has no data.
    private val healthConnectManager: HealthConnectManager? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DailyReadinessUiState(
            goals = dailyReadinessGoals(dailyGoalPreferences, hydrationGoalPreferences),
            countHydration = hydrationGoalPreferences.hydrationCountsInReadiness,
            sleepWindow = sleepWindowPreferences.sleepWindow,
            activityWeekMode = periodPreferences.activityWeekMode,
        )
    )
    val uiState: StateFlow<DailyReadinessUiState> = _uiState.asStateFlow()
    private val loadCoordinator = LoadCoordinator()
    private var userPinnedPastDay = false
    private val resumeFreshness = if (writeEpoch != null && preferencesRepository != null) {
        ResumeFreshness({ writeEpoch.value + preferencesRepository.changeEpoch })
    } else {
        null
    }

    init {
        observeMirror()
        load(_uiState.value.selectedDate)
    }

    /** A pull of the local copy brought something new: the day on screen is read again from it. */
    private fun observeMirror() {
        val sync = mirrorSync ?: return
        viewModelScope.launch {
            sync.dataChanged.collect { load(_uiState.value.selectedDate) }
        }
    }

    fun refresh() {
        load(_uiState.value.selectedDate, RefreshMode.FORCE)
    }

    fun refreshPreferences() {
        val sleepWindow = sleepWindowPreferences.sleepWindow
        val activityWeekMode = periodPreferences.activityWeekMode
        val goals = dailyReadinessGoals(dailyGoalPreferences, hydrationGoalPreferences)
        val countHydration = hydrationGoalPreferences.hydrationCountsInReadiness
        val current = _uiState.value
        if (
            current.sleepWindow != sleepWindow ||
            current.activityWeekMode != activityWeekMode ||
            current.goals != goals ||
            current.countHydration != countHydration
        ) {
            _uiState.value = current.copy(
                sleepWindow = sleepWindow,
                activityWeekMode = activityWeekMode,
                goals = goals,
                countHydration = countHydration,
                insight = current.data?.let { data ->
                    calculateDailyReadiness(data.toDaySignals(countHydration), goals)
                },
            )
            if (
                current.sleepWindow != sleepWindow ||
                current.activityWeekMode != activityWeekMode
            ) {
                load(current.selectedDate)
            }
        }
    }

    fun resumeCurrentDay() {
        refreshPreferences()
        // A return to today reloads unless this app changed nothing since a recent load:
        // see [ResumeFreshness]. Other apps' writes arrive through the copy's pull.
        if (!userPinnedPastDay) {
            val today = LocalDate.now()
            if (_uiState.value.selectedDate == today && resumeFreshness?.isFresh(today) == true) return
            load(today)
        }
    }

    fun previousDay() {
        val date = _uiState.value.selectedDate.minusDays(1)
        userPinnedPastDay = date.isBefore(LocalDate.now())
        load(date)
    }

    fun nextDay() {
        val today = LocalDate.now()
        val next = _uiState.value.selectedDate.plusDays(1)
        if (!next.isAfter(today)) {
            userPinnedPastDay = next.isBefore(today)
            load(next)
        }
    }

    fun selectDate(date: LocalDate) {
        val today = LocalDate.now()
        val clampedDate = date.coerceAtMost(today)
        userPinnedPastDay = clampedDate.isBefore(today)
        load(clampedDate)
    }

    private var patternsJob: Job? = null

    /**
     * Reads the weeks of daytime HRV behind the stress patterns. Only the stress screen asks for it, so
     * the other screens on this view model never scan that history; the previous day's rows go first.
     */
    fun loadStressPatterns(date: LocalDate) {
        val manager = healthConnectManager
        patternsJob?.cancel()
        _uiState.value = _uiState.value.copy(stressPatterns = StressPatternsState.Loading, stressPatternsDate = date)
        patternsJob = viewModelScope.launch {
            val zone = ZoneId.systemDefault()
            val state = if (manager == null) {
                StressPatternsState.NotEnoughData
            } else {
                runCatching {
                    val start = date.minusDays(StressPatternsReadDays.toLong()).atStartOfDay(zone).toInstant()
                    val end = date.plusDays(1).atStartOfDay(zone).toInstant()
                    stressPatternsState(manager.readDaytimeHrvSamples(start, end), date, zone)
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    StressPatternsState.NotEnoughData
                }
            }
            _uiState.value = _uiState.value.copy(stressPatterns = state, stressPatternsDate = date)
        }
    }

    private var dayGraphJob: Job? = null
    private var trendJob: Job? = null

    /**
     * Reads the day's heart rate, sleep and workouts behind the stress day graph, off the main thread.
     * Only the stress screen asks; the previous day's graph goes first.
     */
    fun loadStressDayGraph(date: LocalDate) {
        val manager = healthConnectManager
        dayGraphJob?.cancel()
        _uiState.value = _uiState.value.copy(stressDayGraph = StressDayGraphState.Loading, stressDayGraphDate = date)
        dayGraphJob = viewModelScope.launch {
            val state = if (manager == null) {
                StressDayGraphState.Unavailable
            } else {
                runCatching { StressDayGraphState.Ready(manager.loadStressDayGraph(date, ZoneId.systemDefault())) }
                    .getOrElse { error ->
                        if (error is CancellationException) throw error
                        StressDayGraphState.Unavailable
                    }
            }
            _uiState.value = _uiState.value.copy(stressDayGraph = state, stressDayGraphDate = date)
        }
    }

    /**
     * Reads the range behind the stress trend: one read per kind for the whole span, scored per day by
     * the library, off the main thread. A new span or day cancels the read before.
     */
    fun loadStressTrend(endDate: LocalDate, days: Int = _uiState.value.stressTrendDays) {
        val manager = healthConnectManager
        val span = days.coerceIn(1, StressTrendMaxDays)
        trendJob?.cancel()
        _uiState.value = _uiState.value.copy(
            stressTrend = StressTrendState.Loading,
            stressTrendDays = span,
            stressTrendEnd = endDate,
        )
        trendJob = viewModelScope.launch {
            val state = if (manager == null) {
                StressTrendState.Unavailable
            } else {
                runCatching { StressTrendState.Ready(span, manager.loadStressTrend(endDate, span, ZoneId.systemDefault())) }
                    .getOrElse { error ->
                        if (error is CancellationException) throw error
                        StressTrendState.Unavailable
                    }
            }
            _uiState.value = _uiState.value.copy(stressTrend = state, stressTrendDays = span, stressTrendEnd = endDate)
        }
    }

    fun load(date: LocalDate, refreshMode: RefreshMode = RefreshMode.NORMAL) {
        val clampedDate = date.coerceAtMost(LocalDate.now())
        // Taken before the first read, so a change during the load counts.
        val freshnessStamp = resumeFreshness?.begin(clampedDate)
        loadCoordinator.launch(viewModelScope) load@{
            val sleepWindow = sleepWindowPreferences.sleepWindow
            val activityWeekMode = periodPreferences.activityWeekMode
            val goals = dailyReadinessGoals(dailyGoalPreferences, hydrationGoalPreferences)
            val countHydration = hydrationGoalPreferences.hydrationCountsInReadiness
            _uiState.value = _uiState.value.copy(
                selectedDate = clampedDate,
                goals = goals,
                countHydration = countHydration,
                sleepWindow = sleepWindow,
                activityWeekMode = activityWeekMode,
                isLoading = true,
                error = null,
            )
            runCatching {
                withHealthConnectReadOutcome {
                    loadDashboardDayUseCase(
                        DashboardQuery(
                            date = clampedDate,
                            sleepWindow = sleepWindow,
                            activityWeekMode = activityWeekMode,
                            visibleMetrics = DailyReadinessMetrics,
                        )
                    )
                }
            }
                .onSuccess { read ->
                    if (!isCurrent) return@load
                    val data = read.value.copy(
                        bodyEnergyTimeline = loadBodyEnergyTimeline(clampedDate, refreshMode),
                    )
                    if (!isCurrent) return@load
                    _uiState.value = _uiState.value.copy(
                        data = data,
                        insight = calculateDailyReadiness(data.toDaySignals(countHydration), goals),
                        isLoading = false,
                    )
                    // A read Health Connect skipped or refused is not worth keeping on a resume.
                    if (freshnessStamp != null && !read.degraded) resumeFreshness.settle(freshnessStamp)
                }
                .onFailure { error ->
                    if (!isCurrent) return@load
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = error.toScreenError(R.string.screen_error_generic),
                    )
                }
        }
    }

    /** The measured battery for [date], or null. Best-effort, and skipped before setup completes. */
    private suspend fun loadBodyEnergyTimeline(
        date: LocalDate,
        refreshMode: RefreshMode,
    ): BodyEnergyTimeline? {
        if (!calibrationPreferences.bodyEnergyCalibration().setupCompleted) return null
        return runCatching {
            bodyEnergyRepository.loadTimeline(
                BodyEnergyTimelineQuery(
                    period = DatePeriod(date, date),
                    range = TimeRange.DAY,
                    refreshMode = refreshMode,
                )
            ).latestDay
        }.getOrNull()
    }
}

private val DailyReadinessMetrics = setOf(
    DashboardMetric.SLEEP,
    DashboardMetric.WORKOUT,
    DashboardMetric.AVG_HEART_RATE,
    DashboardMetric.RESTING_HEART_RATE,
    DashboardMetric.HRV,
    DashboardMetric.BODY_TEMPERATURE,
    DashboardMetric.SKIN_TEMPERATURE,
    DashboardMetric.WEEKLY_CARDIO_LOAD,
    DashboardMetric.INTENSITY_MINUTES,
    DashboardMetric.HYDRATION,
    DashboardMetric.CALORIES_IN,
    DashboardMetric.PROTEIN,
    DashboardMetric.CARBS,
    DashboardMetric.FAT,
    DashboardMetric.MINDFULNESS,
)

private fun dailyReadinessGoals(
    goals: DailyGoalPreferences,
    hydration: HydrationGoalPreferences,
): DailyReadinessGoalInputs =
    DailyReadinessGoalInputs(
        stepsGoal = goals.dailyGoalFor(MetricDailyGoalKey.STEPS),
        hydrationLitersGoal = hydration.hydrationDailyGoalLiters,
        activeMinutesGoal = goals.dailyGoalFor(MetricDailyGoalKey.ACTIVE_CALORIES_KCAL) / 10.0,
    )
