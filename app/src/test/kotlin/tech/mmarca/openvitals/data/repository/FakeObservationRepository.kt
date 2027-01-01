package tech.mmarca.openvitals.data.repository

import java.time.Instant
import tech.mmarca.openlink.OpenLinkObservation
import tech.mmarca.openvitals.data.repository.contract.ObservationRepository

/** In memory, with the same contract as the Room one: one row per key, time and device. */
class FakeObservationRepository(initial: List<OpenLinkObservation> = emptyList()) : ObservationRepository {
    private val rows = linkedMapOf<Triple<String, Long, String>, OpenLinkObservation>()

    init {
        initial.forEach { rows[Triple(it.key, it.atMillis, it.deviceId.orEmpty())] = it }
    }

    val size: Int get() = rows.size

    override suspend fun store(observations: List<OpenLinkObservation>) {
        observations.filter { it.key in ObservationRepository.KNOWN_KEYS }
            .forEach { rows[Triple(it.key, it.atMillis, it.deviceId.orEmpty())] = it }
    }

    override suspend fun cursor(key: String): Long? = rows.values.filter { it.key == key && it.deviceId != ObservationRepository.ENTERED_HERE }.maxOfOrNull { it.atMillis }

    override suspend fun between(key: String, from: Instant, until: Instant) =
        rows.values.filter { it.key == key && it.atMillis >= from.toEpochMilli() && it.atMillis < until.toEpochMilli() }
            .sortedBy { it.atMillis }
            .map { ObservationRepository.Observed(Instant.ofEpochMilli(it.atMillis), it.value, it.deviceId) }
}
