package tech.mmarca.openvitals.data.repository.contract

import kotlinx.coroutines.flow.StateFlow
import tech.mmarca.openvitals.domain.model.PlannerSettings

/** The one store of the diet and fasting planner. */
interface PlannerPreferences {

    val settings: StateFlow<PlannerSettings>

    /** Stores what [transform] makes of the current settings, one caller at a time. */
    fun update(transform: (PlannerSettings) -> PlannerSettings)

    /** [update], written to disk before it returns. False when the write failed. */
    fun updateDurably(transform: (PlannerSettings) -> PlannerSettings): Boolean
}
