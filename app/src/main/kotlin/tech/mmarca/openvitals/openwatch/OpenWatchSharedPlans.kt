package tech.mmarca.openvitals.openwatch

import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import tech.mmarca.openlink.OpenLinkPlans
import tech.mmarca.openvitals.data.repository.PlannedWorkoutChanges
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository

/**
 * The workout plans OpenVitals shares with OpenWatch (OpenLink `plans`, [WatchPlans]): the run plans among
 * the ones in Health Connect, as they stand when collected and after each plan written or deleted here. A
 * read that fails shares nothing new, so a plan already on the watch stays until a read works.
 */
@Singleton
class OpenWatchSharedPlans internal constructor(
    private val repository: ActivityRepository,
    changes: Flow<Unit>,
    private val clock: Clock,
) {
    @Inject
    constructor(repository: ActivityRepository, changes: PlannedWorkoutChanges) :
        this(repository, changes.changes, Clock.systemDefaultZone())

    val offers: Flow<OpenLinkPlans> = changes
        .onStart { emit(Unit) }
        .mapNotNull { read() }
        .distinctUntilChanged()

    private suspend fun read(): OpenLinkPlans? {
        if (repository.plannedWorkoutWritePermissions().isEmpty()) return null
        val today = java.time.LocalDate.now(clock)
        return runCatching { repository.loadPlannedWorkouts(today.minusYears(1), today.plusYears(1)) }
            .getOrNull()
            ?.let { WatchPlans.offers(it, clock) }
    }
}
