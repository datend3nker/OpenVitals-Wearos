package tech.mmarca.openvitals.data.repository.contract

import java.time.Instant
import tech.mmarca.openlink.OpenLinkObservation

/**
 * What OpenWatch observed and handed over OpenLink (capability `observations`), kept here since
 * Health Connect has no record type for it. Only the keys in [KNOWN_KEYS] are kept.
 */
interface ObservationRepository {
    /** Keeps the observations of the known keys; one kept before (same key, time and device) is replaced. */
    suspend fun store(observations: List<OpenLinkObservation>)

    /** The newest time kept for [key], the cursor of the next read; null when none. */
    suspend fun cursor(key: String): Long?

    /** The values of [key] from [from] up to, not including, [until], oldest first. */
    suspend fun between(key: String, from: Instant, until: Instant): List<Observed>

    /** One kept value. */
    data class Observed(val at: Instant, val value: Double, val deviceId: String?)

    companion object {
        /** The morning rating, 1 to 5; its time is when it was entered. */
        const val SLEEP_RATING = "sleep.rating"

        /** 1.0 when an alarm was set at its time, 0.0 when none; sampled after each device sync. */
        const val SLEEP_ALARM_SET = "sleep.alarm_set"

        /** 1.0 when the wearer woke by themselves, 0.0 when something woke them; its time is when they answered, after the wake-up. */
        const val SLEEP_WOKE_NATURALLY = "sleep.woke_naturally"

        /** Metres climbed in the minute that starts at its time (0.1 m resolution); ski workouts only. */
        const val ASCENT_MINUTE = "ascent.minute"

        /** Steps taken in the minute that starts at its time; ski workouts only. */
        const val STEPS_MINUTE = "steps.minute"

        /** The device id of what the user entered in OpenVitals itself. */
        const val ENTERED_HERE = "openvitals"
        val KNOWN_KEYS: Set<String> = setOf(SLEEP_RATING, SLEEP_ALARM_SET, SLEEP_WOKE_NATURALLY, ASCENT_MINUTE, STEPS_MINUTE)
    }
}
