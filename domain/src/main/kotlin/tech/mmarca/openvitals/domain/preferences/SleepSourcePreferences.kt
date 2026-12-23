package tech.mmarca.openvitals.domain.preferences

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

/**
 * Which app's sleep is used when several write the same night to Health Connect. Health Connect's
 * own priority list cannot be read, so the user picks: [OPENWATCH] (the default), [AUTOMATIC]
 * (the richest session wins) or the package name of one of the apps that wrote sleep lately.
 */
interface SleepSourcePreferences {

    var preferredSleepSource: String

    val preferredSleepSourceFlow: StateFlow<String>

    /** The source chosen for one night alone, by the date of waking up; null: the night follows [preferredSleepSource]. */
    fun nightSource(date: LocalDate): String?

    /** Chooses [key] for the night, or with null goes back to the default. Choices older than a year are dropped. */
    fun setNightSource(date: LocalDate, key: String?)

    /** Emits when the default or a night's own choice changes, starting with the current one. */
    val choiceChanges: Flow<Unit> get() = preferredSleepSourceFlow.map { }

    /** The default and every night's own choice, as the sleep merge reads them. */
    fun choice(): SleepSourceChoice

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

/** What the sleep merge needs of the user's choices: the default, and the nights that follow another source. */
class SleepSourceChoice(
    val default: String,
    val nights: Map<LocalDate, String> = emptyMap(),
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    /** The preferred sources of the night that ends at [nightEnd], among the [seen] ones. */
    fun sourcesAt(nightEnd: Instant, seen: Collection<String>): Set<String> =
        preferredSleepSources(nights[nightEnd.atZone(zone).toLocalDate()] ?: default, seen)
}
