package tech.mmarca.openvitals.openwatch

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import tech.mmarca.openlink.OpenLinkDay
import tech.mmarca.openlink.OpenLinkDayFigures
import tech.mmarca.openvitals.features.planner.HealthConnectPlannerTrendsSource
import tech.mmarca.openvitals.healthconnect.HealthConnectManager
import tech.mmarca.openvitals.healthconnect.withStrictHealthConnectReads
import tech.mmarca.openvitals.domain.model.HealthConnectAvailability

/**
 * The cardio load of the last four weeks as OpenVitals shows it, for OpenWatch's watch (OpenLink
 * `day-figures`), so both say the same. Whole each time: the host replaces its list.
 */
@Singleton
class OpenWatchSharedDayFigures internal constructor(
    private val read: suspend (from: LocalDate, to: LocalDate) -> Map<LocalDate, Double>?,
    private val clock: Clock,
) {
    @Inject
    constructor(hc: HealthConnectManager, loads: HealthConnectPlannerTrendsSource) : this(
        read = { from, to ->
            // As for the sleep nights: a read that cannot be complete keeps OpenWatch's list as it is.
            if (hc.availability() == HealthConnectAvailability.AVAILABLE &&
                READ_HEART_RATE in hc.grantedPermissions() &&
                hc.readsOtherAppsDataNow()
            ) {
                withStrictHealthConnectReads { loads.dailyLoads(from, to, Clock.systemDefaultZone().zone) }
            } else {
                null
            }
        },
        clock = Clock.systemDefaultZone(),
    )

    /** The days of the last [OpenLinkDayFigures.MAX_DAYS] with a load; null if Health Connect cannot be read. */
    suspend fun offer(): OpenLinkDayFigures? {
        val today = LocalDate.now(clock)
        val loads = try {
            read(today.minusDays(OpenLinkDayFigures.MAX_DAYS - 1L), today)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        } ?: return null
        return OpenLinkDayFigures(loads.map { (date, load) -> OpenLinkDay(date.toEpochDay(), cardioLoad = load.roundToInt()) }).valid()
    }

    private companion object {
        val READ_HEART_RATE = HealthPermission.getReadPermission(HeartRateRecord::class)
    }
}
