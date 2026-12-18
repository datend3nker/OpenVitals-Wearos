package tech.mmarca.openvitals.data.repository.contract

import kotlinx.coroutines.flow.StateFlow

/**
 * The sleep need the user states themselves, in minutes. Null while they never did: the sleep
 * score and the sleep debt then use the estimate from their own free nights, or the age band
 * until there are enough of them. The value is clamped on write; read it back for what is stored.
 */
interface SleepNeedPreferences {

    var sleepNeedMinutes: Int?

    val sleepNeedMinutesFlow: StateFlow<Int?>

    companion object {
        const val MIN_MINUTES = 5 * 60
        const val MAX_MINUTES = 12 * 60
        const val STEP_MINUTES = 15

        /** Where the stepper starts when no need is set: the 8 h an adult's band is centred on. */
        const val STEPPER_START_MINUTES = 8 * 60
    }
}
