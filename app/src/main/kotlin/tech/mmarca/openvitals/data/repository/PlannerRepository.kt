package tech.mmarca.openvitals.data.repository

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tech.mmarca.openvitals.data.repository.contract.PlannerPreferences
import tech.mmarca.openvitals.domain.model.PlannerSettings

/**
 * The planner's settings in a private file of its own: they hold health answers, and the app
 * allows no backup.
 */
@Singleton
class PlannerRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PlannerPreferences {

    private val prefs by lazy { context.getSharedPreferences(PrefsFile, Context.MODE_PRIVATE) }

    private val state by lazy {
        MutableStateFlow(decodePlannerSettings(prefs.getString(KeySettings, null)))
    }

    override val settings: StateFlow<PlannerSettings> get() = state.asStateFlow()

    override fun update(transform: (PlannerSettings) -> PlannerSettings) {
        synchronized(this) {
            val next = transform(state.value)
            if (next == state.value) return
            prefs.edit { putString(KeySettings, encodePlannerSettings(next)) }
            state.value = next
        }
    }

    override fun updateDurably(transform: (PlannerSettings) -> PlannerSettings): Boolean =
        synchronized(this) {
            val next = transform(state.value)
            // Written even when unchanged: an earlier write may still be on its way to disk.
            val written = prefs.edit().putString(KeySettings, encodePlannerSettings(next)).commit()
            if (written) state.value = next
            written
        }

    private companion object {
        const val PrefsFile = "planner"
        const val KeySettings = "settings"
    }
}
