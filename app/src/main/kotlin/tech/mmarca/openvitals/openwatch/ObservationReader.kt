package tech.mmarca.openvitals.openwatch

import tech.mmarca.openlink.OpenLinkObservation
import tech.mmarca.openvitals.data.repository.contract.ObservationRepository

/**
 * Reads OpenWatch's observations with a cursor per key: only the keys this app knows and the host
 * offers, each from the newest time already kept (less a millisecond, since the host answers the
 * last time again and another observation may share it; the store keeps one row per key, time and
 * device). A host without the capability offers no key, so nothing is read.
 */
internal class ObservationReader(private val repository: ObservationRepository) {

    /** Returns how many observations were read. */
    suspend fun read(
        offered: List<String>,
        fetch: suspend (key: String, sinceMillis: Long) -> List<OpenLinkObservation>,
    ): Int {
        var read = 0
        for (key in offered.filter { it in ObservationRepository.KNOWN_KEYS }.distinct()) {
            val since = repository.cursor(key)?.minus(1)?.coerceAtLeast(0L) ?: 0L
            val observations = fetch(key, since)
            repository.store(observations)
            read += observations.size
        }
        return read
    }
}
