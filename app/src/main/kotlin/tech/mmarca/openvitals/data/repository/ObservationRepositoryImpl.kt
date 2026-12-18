package tech.mmarca.openvitals.data.repository

import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.openlink.OpenLinkObservation
import tech.mmarca.openvitals.data.local.observations.ObservationDao
import tech.mmarca.openvitals.data.local.observations.ObservationEntity
import tech.mmarca.openvitals.data.repository.contract.ObservationRepository
import tech.mmarca.openvitals.data.repository.contract.ObservationRepository.Observed

@Singleton
class ObservationRepositoryImpl @Inject constructor(
    private val dao: ObservationDao,
) : ObservationRepository {

    override suspend fun store(observations: List<OpenLinkObservation>) {
        val rows = observations
            .filter { it.key in ObservationRepository.KNOWN_KEYS && !it.value.isNaN() }
            .map {
                ObservationEntity(
                    key = it.key,
                    atMillis = it.atMillis,
                    deviceId = it.deviceId.orEmpty(),
                    value = it.value,
                    durationMillis = it.durationMillis,
                )
            }
        if (rows.isNotEmpty()) dao.upsert(rows)
    }

    override suspend fun cursor(key: String): Long? = dao.newestAt(key)

    override suspend fun between(key: String, from: Instant, until: Instant): List<Observed> =
        dao.between(key, from.toEpochMilli(), until.toEpochMilli()).map {
            Observed(Instant.ofEpochMilli(it.atMillis), it.value, it.deviceId.ifEmpty { null })
        }
}
