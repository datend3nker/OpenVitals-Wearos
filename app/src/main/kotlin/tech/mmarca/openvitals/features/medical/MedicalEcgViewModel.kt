package tech.mmarca.openvitals.features.medical

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.domain.model.ReportEcgRecording
import tech.mmarca.openvitals.features.reports.ReportEcgLoader

data class MedicalEcgUiState(
    val isLoading: Boolean = true,
    val recordings: List<ReportEcgRecording> = emptyList(),
    val error: ScreenError? = null,
)

/** The ECGs OpenWatch holds, newest first. Read over OpenLink when the screen opens and never kept in this app. */
@HiltViewModel
class MedicalEcgViewModel @Inject constructor(
    private val loader: ReportEcgLoader,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MedicalEcgUiState())
    val uiState: StateFlow<MedicalEcgUiState> = _uiState.asStateFlow()
    private val loadCoordinator = LoadCoordinator()

    init {
        load()
    }

    fun load() {
        loadCoordinator.launch(viewModelScope) load@{
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching { loader.all() }
                .onSuccess { recordings -> if (isCurrent) _uiState.update { it.copy(isLoading = false, recordings = recordings) } }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    if (isCurrent) _uiState.update { it.copy(isLoading = false, error = failure.toScreenError(logTag = "MedicalEcg")) }
                }
        }
    }
}
