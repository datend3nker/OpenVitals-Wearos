package tech.mmarca.openvitals.features.planner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import tech.mmarca.openvitals.data.mirror.sync.MirrorSync
import tech.mmarca.openvitals.data.repository.contract.PlannerPreferences

/** [trends] is null while the first load runs. */
data class PlannerTrendsUiState(
    val planStartedOn: LocalDate? = null,
    val trends: PlannerTrends? = null,
)

@HiltViewModel
class PlannerTrendsViewModel @Inject constructor(
    private val planner: PlannerPreferences,
    private val source: PlannerTrendsSource,
    mirrorSync: MirrorSync? = null,
) : ViewModel() {

    private val state = MutableStateFlow(PlannerTrendsUiState(planStartedOn = planner.settings.value.planStartedOn))
    val uiState: StateFlow<PlannerTrendsUiState> = state.asStateFlow()

    private var loading: Job? = null

    init {
        // Records that reached the local copy after the screen read it: read again.
        mirrorSync?.dataChanged?.onEach { refresh() }?.launchIn(viewModelScope)
    }

    /** Called each time the screen comes to the front, so a new grant or a new day shows. */
    fun refresh(today: LocalDate = LocalDate.now()) {
        loading?.cancel()
        loading = viewModelScope.launch {
            val startedOn = planner.settings.value.planStartedOn
            state.value = state.value.copy(planStartedOn = startedOn)
            val trends = source.load(trendPeriod(startedOn, today))
            // A reload keeps the last load on screen until the new one is there.
            val shown = state.value.trends?.takeIf { it.period == trends.period }?.trainingLoad
            val first = if (trends.trainingLoad == TrendReading.Loading && shown != null) {
                trends.copy(trainingLoad = shown)
            } else {
                trends
            }
            state.value = PlannerTrendsUiState(startedOn, first)
            if (trends.trainingLoad == TrendReading.Loading) {
                val load = source.loadTrainingLoad(trends.period)
                state.value = PlannerTrendsUiState(startedOn, trends.copy(trainingLoad = load))
            }
        }
    }
}
