package tech.mmarca.openvitals.domain.preferences

import kotlinx.coroutines.flow.StateFlow

/**
 * Which app's sleep is used when several write the same night to Health Connect. Health Connect's
 * own priority list cannot be read, so the user picks: [OPENWATCH] (the default), [AUTOMATIC]
 * (the richest session wins) or the package name of one of the apps that wrote sleep lately.
 */
interface SleepSourcePreferences {

    var preferredSleepSource: String

    val preferredSleepSourceFlow: StateFlow<String>

    companion object {
        /** Every build of OpenWatch (`tech.mmarca.openwatch`, its `.ci` and debug ids). */
        const val OPENWATCH = "openwatch"

        /** No preferred source: the longest, richest session of the night wins. */
        const val AUTOMATIC = "automatic"

        const val DEFAULT = OPENWATCH
    }
}

/** The sources among [sources] the [choice] names: what the sleep merge treats as preferred. */
fun preferredSleepSources(choice: String, sources: Collection<String>): Set<String> = when (choice) {
    SleepSourcePreferences.AUTOMATIC -> emptySet()
    SleepSourcePreferences.OPENWATCH -> sources.filterTo(mutableSetOf()) { it.contains("openwatch", ignoreCase = true) }
    else -> setOf(choice)
}
