package tech.mmarca.openvitals.features.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tech.mmarca.openvitals.core.presentation.HealthConnectSourceResolver
import tech.mmarca.openvitals.data.repository.contract.SleepRepository
import tech.mmarca.openvitals.domain.preferences.SleepSourcePreferences

/** One choice of the preferred sleep source: [key] is what is stored, [label] null where the screen names it. */
data class SleepSourceOption(val key: String, val label: String?)

data class SleepSourceUiState(
    val selected: String = SleepSourcePreferences.DEFAULT,
    val options: List<SleepSourceOption> = sleepSourceOptions(emptyList(), SleepSourcePreferences.DEFAULT) { it },
)

/**
 * The options: automatic, OpenWatch, then each other app that wrote sleep lately, and the chosen
 * app even when it has been quiet for a while, so the choice never vanishes from the list.
 */
internal fun sleepSourceOptions(
    seen: List<String>,
    selected: String,
    labelOf: (String) -> String,
): List<SleepSourceOption> {
    val others = (seen + selected)
        .filter { it != SleepSourcePreferences.AUTOMATIC && !it.contains("openwatch", ignoreCase = true) }
        .distinct()
    return listOf(
        SleepSourceOption(SleepSourcePreferences.AUTOMATIC, null),
        SleepSourceOption(SleepSourcePreferences.OPENWATCH, null),
    ) + others.map { SleepSourceOption(it, labelOf(it)) }
}

@HiltViewModel
class SleepSourceViewModel @Inject constructor(
    private val preferences: SleepSourcePreferences,
    private val sleepRepository: SleepRepository,
    private val resolver: HealthConnectSourceResolver,
) : ViewModel() {

    private val _state = MutableStateFlow(SleepSourceUiState(selected = preferences.preferredSleepSource))
    val state: StateFlow<SleepSourceUiState> = _state.asStateFlow()

    private var seen: List<String> = emptyList()

    /** The sources are Health Connect's, so a return to the screen reads them again. */
    fun refresh() {
        viewModelScope.launch {
            seen = runCatching { sleepRepository.loadSleepSourcePackages() }.getOrDefault(seen)
            publish()
        }
    }

    fun select(key: String) {
        preferences.preferredSleepSource = key
        publish()
    }

    private fun publish() {
        val selected = preferences.preferredSleepSource
        _state.value = SleepSourceUiState(
            selected = selected,
            options = sleepSourceOptions(seen, selected) { resolver.resolve(it).label },
        )
    }
}
