package tech.mmarca.openvitals.features.recovery

import tech.mmarca.openvitals.core.performance.runCatchingCancellable
import kotlinx.coroutines.launch
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import tech.mmarca.healthcalculations.insights.SleepNeedRange
import tech.mmarca.healthcalculations.insights.SleepScoreEstimate
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.core.performance.DefaultDispatcherProvider
import tech.mmarca.openvitals.core.performance.DispatcherProvider
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.healthcalculations.model.HrvSample
import tech.mmarca.healthcalculations.model.DailyHrv
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.insights.SleepScoreLookbackDays
import tech.mmarca.openvitals.features.sleep.sleepScoreForDay
import tech.mmarca.healthcalculations.model.SleepStage
import tech.mmarca.healthcalculations.model.sleepDurationMsFromStages
import tech.mmarca.healthcalculations.preferences.SleepWindow
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.SleepNeedPreferences
import tech.mmarca.openvitals.data.repository.contract.SleepWindowPreferences
import tech.mmarca.openvitals.data.repository.contract.SleepRepository
import tech.mmarca.openvitals.navigation.selectedDayOrNull

private const val RecoveryLookbackDays = 7L

@Immutable
data class RecoveryDay(
    val date: LocalDate,
    val sessions: List<SleepData> = emptyList(),
    val sleepScore: SleepScoreEstimate = SleepScoreEstimate.NoData,
    /** The morning rating (1 to 5) OpenWatch's user gave; shown beside the score, never part of it. */
    val morningRating: Int? = null,
) {
    val mainSleepSession: SleepData?
        get() = sessions.maxByOrNull { sleepDurationMsFromStages(it.stages, it.durationMs) }

    val sleepDurationMs: Long
        get() = sessions.sumOf { sleepDurationMsFromStages(it.stages, it.durationMs) }

    val remDurationMs: Long
        get() = sessions.stageDurationMs(SleepStage.STAGE_REM)

    val deepDurationMs: Long
        get() = sessions.stageDurationMs(SleepStage.STAGE_DEEP)
}

@Immutable
data class RecoveryUiState(
    val isLoading: Boolean = true,
    val selectedDate: LocalDate = LocalDate.now(),
    val days: List<RecoveryDay> = emptyList(),
    val insights: SleepInsights = SleepInsights(),
    val error: ScreenError? = null,
    /** The last rating entered here could not be kept. */
    val ratingFailed: Boolean = false,
) {
    /** The average rating over the shown days, or null when none was given. */
    val averageRating: Double?
        get() = metricDays.mapNotNull { it.morningRating }.takeIf { it.isNotEmpty() }?.average()

    val today: RecoveryDay
        get() = days.firstOrNull { it.date == selectedDate } ?: RecoveryDay(selectedDate)

    val metricDays: List<RecoveryDay>
        get() = days.takeLast(RecoveryLookbackDays.toInt())
}

@HiltViewModel
class RecoveryViewModel @Inject constructor(
    private val sleepRepository: SleepRepository,
    private val heartRepository: HeartRepository,
    private val bodyProfilePreferences: BodyProfilePreferences,
    private val sleepNeedPreferences: SleepNeedPreferences,
    private val sleepWindowPreferences: SleepWindowPreferences,
    private val sleepObservations: SleepObservations,
    savedStateHandle: SavedStateHandle,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) : ViewModel() {

    /** The day the sleep screen was on when the detail opened; absent means today. */
    private val pinnedDay: LocalDate? = savedStateHandle.selectedDayOrNull()

    private val _uiState = MutableStateFlow(RecoveryUiState(selectedDate = pinnedDay ?: LocalDate.now()))
    val uiState: StateFlow<RecoveryUiState> = _uiState.asStateFlow()
    private val loadCoordinator = LoadCoordinator()

    init {
        load()
    }

    /** Rates the shown night, from 1 to 5. */
    fun rate(rating: Int) {
        val date = _uiState.value.selectedDate
        _uiState.value = _uiState.value.copy(ratingFailed = false)
        viewModelScope.launch {
            runCatchingCancellable { sleepObservations.rate(date, rating) }
                .onSuccess { load(date) }
                .onFailure { _uiState.value = _uiState.value.copy(ratingFailed = true) }
        }
    }

    fun load(today: LocalDate = pinnedDay ?: LocalDate.now()) {
        loadCoordinator.launch(viewModelScope) load@{
            val start = today.minusDays(RecoveryLookbackDays - 1)
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                selectedDate = today,
                error = null,
            )
            runCatching {
                coroutineScope {
                    val sessionsDeferred = async {
                        sleepRepository.loadSleepSessions(today.minusDays(SleepNeedHistoryDays - 1), today)
                    }
                    val hrvDeferred = async {
                        val zone = ZoneId.systemDefault()
                        val windowStart = start.atStartOfDay(zone).toInstant()
                        val windowEnd = today.plusDays(1).atStartOfDay(zone).toInstant()
                        runCatching {
                            heartRepository.loadHrvSamples(windowStart, windowEnd)
                        }.getOrDefault(emptyList())
                    }
                    val dailyHrvDeferred = async {
                        runCatching {
                            heartRepository.loadDailyHRV(start.minusDays(SleepScoreLookbackDays - 1), today)
                        }.getOrDefault(emptyList())
                    }
                    val observationsDeferred = async {
                        runCatching {
                            sleepObservations.alarmSamples(today.minusDays(SleepNeedHistoryDays - 1), today) to
                                sleepObservations.ratingsByDate(start, today)
                        }.getOrDefault(emptyList<AlarmSample>() to emptyMap())
                    }
                    val (alarmSamples, ratings) = observationsDeferred.await()
                    LoadedRecoveryInputs(
                        alarmSamples = alarmSamples,
                        ratings = ratings,
                        sessions = sessionsDeferred.await(),
                        hrvSamples = hrvDeferred.await(),
                        dailyHrv = dailyHrvDeferred.await(),
                        ageYears = bodyProfilePreferences.bodyProfile().ageYears(today),
                        statedNeedMinutes = sleepNeedPreferences.sleepNeedMinutes,
                        sleepWindow = sleepWindowPreferences.sleepWindow,
                    )
                }
            }.onSuccess { inputs ->
                if (!isCurrent) return@load
                val (days, insights) = withContext(dispatchers.default) {
                    val insights = sleepInsightsFor(
                        sessions = inputs.sessions,
                        end = today,
                        ageYears = inputs.ageYears,
                        statedNeedMinutes = inputs.statedNeedMinutes,
                        sleepWindow = inputs.sleepWindow,
                        alarmSamples = inputs.alarmSamples,
                    )
                    inputs.sessions.toRecoveryDays(
                        start = start,
                        end = today,
                        ageYears = inputs.ageYears,
                        dailyHrv = inputs.dailyHrv,
                        sleepWindow = inputs.sleepWindow,
                        personalNeed = insights.personalNeed,
                        ratings = inputs.ratings,
                    ) to insights
                }
                if (!isCurrent) return@load
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    selectedDate = today,
                    days = days,
                    insights = insights,
                )
            }.onFailure { error ->
                if (!isCurrent) return@load
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    selectedDate = today,
                    error = error.toScreenError(),
                )
            }
        }
    }
}

private data class LoadedRecoveryInputs(
    val alarmSamples: List<AlarmSample>,
    val ratings: Map<LocalDate, Int>,
    val sessions: List<SleepData>,
    val hrvSamples: List<HrvSample>,
    val dailyHrv: List<DailyHrv>,
    val ageYears: Int?,
    val statedNeedMinutes: Int?,
    val sleepWindow: SleepWindow,
)

private fun List<SleepData>.toRecoveryDays(
    start: LocalDate,
    end: LocalDate,
    ageYears: Int?,
    dailyHrv: List<DailyHrv>,
    sleepWindow: SleepWindow,
    personalNeed: SleepNeedRange?,
    ratings: Map<LocalDate, Int> = emptyMap(),
): List<RecoveryDay> {
    val zone = ZoneId.systemDefault()
    val sessionsByDate = groupBy { it.endTime.atZone(zone).toLocalDate() }
    return generateSequence(start) { date ->
        date.plusDays(1).takeUnless { it.isAfter(end) }
    }.map { date ->
        RecoveryDay(
            date = date,
            sessions = sessionsByDate[date].orEmpty(),
            sleepScore = sleepScoreForDay(
                date = date,
                sessions = this,
                sleepWindow = sleepWindow,
                ageYears = ageYears,
                dailyHrv = dailyHrv,
                personalNeed = personalNeed,
                zone = zone,
            ),
            morningRating = ratings[date],
        )
    }.toList()
}

private fun List<SleepData>.stageDurationMs(stageType: Int): Long =
    sumOf { session ->
        session.stages
            .filter { it.stageType == stageType }
            .sumOf { it.durationMs.coerceAtLeast(0L) }
    }
