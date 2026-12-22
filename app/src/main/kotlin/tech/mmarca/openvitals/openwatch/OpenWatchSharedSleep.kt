package tech.mmarca.openvitals.openwatch

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.healthcalculations.model.AwakeStageTypes
import tech.mmarca.healthcalculations.model.CoreStageTypes
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.SleepStage
import tech.mmarca.healthcalculations.model.asleepDurationMs
import tech.mmarca.healthcalculations.model.dailySleepSummary
import tech.mmarca.healthcalculations.model.durationMsForTypes
import tech.mmarca.healthcalculations.preferences.SleepWindow
import tech.mmarca.openlink.OpenLinkSleepNight
import tech.mmarca.openlink.OpenLinkSleepNights
import tech.mmarca.openvitals.data.repository.contract.SleepWindowPreferences
import tech.mmarca.openvitals.domain.model.HealthConnectAvailability
import tech.mmarca.openvitals.healthconnect.HealthConnectManager
import tech.mmarca.openvitals.healthconnect.withHealthConnectReadOutcome

/**
 * The last nights as OpenVitals shows them, for OpenWatch's watch (OpenLink `sleep`): each night after
 * the sleep source choice, the merging and the sleep window ([HealthConnectManager.readSleepData], then
 * [dailySleepSummary], what the sleep screen shows). Whole each time: the host replaces its list.
 */
@Singleton
class OpenWatchSharedSleep internal constructor(
    private val read: suspend (from: LocalDate, to: LocalDate, window: SleepWindow) -> List<SleepData>?,
    private val window: () -> SleepWindow,
    private val clock: Clock,
) {
    @Inject
    constructor(hc: HealthConnectManager, window: SleepWindowPreferences) : this(
        read = { from, to, sleepWindow ->
            // Off-screen the data of other apps is read only with the background grant (readsOtherAppsDataNow), and
            // a read Health Connect refused or limited is not "no nights": either keeps OpenWatch's list as it is.
            if (hc.availability() == HealthConnectAvailability.AVAILABLE &&
                READ_SLEEP in hc.grantedPermissions() &&
                hc.readsOtherAppsDataNow()
            ) {
                withHealthConnectReadOutcome { hc.readSleepData(from, to, sleepWindow).sessions }
                    .takeUnless { it.degraded }?.value
            } else {
                null
            }
        },
        window = { window.sleepWindow },
        clock = Clock.systemDefaultZone(),
    )

    /** The nights of the last [OpenLinkSleepNights.MAX_NIGHTS] days; null if Health Connect cannot be read, so the host keeps its list. */
    suspend fun offer(): OpenLinkSleepNights? {
        val today = LocalDate.now(clock)
        val from = today.minusDays(OpenLinkSleepNights.MAX_NIGHTS - 1L)
        val sleepWindow = window()
        val sessions = runCatching { read(from, today, sleepWindow) }.getOrNull() ?: return null
        return nights(sessions, from, today, sleepWindow, clock.zone)
    }

    companion object {
        private val READ_SLEEP = HealthPermission.getReadPermission(SleepSessionRecord::class)

        /** One entry per date with a night in [sessions]; a date without one is left out, so the host falls back for it. */
        fun nights(
            sessions: List<SleepData>,
            from: LocalDate,
            to: LocalDate,
            sleepWindow: SleepWindow,
            zone: ZoneId,
        ): OpenLinkSleepNights = OpenLinkSleepNights(
            generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.mapNotNull { date ->
                dailySleepSummary(sessions, date, sleepWindow, zone)?.let { night(date, it, zone) }
            }.toList(),
        ).valid()

        internal fun night(date: LocalDate, night: SleepData, zone: ZoneId): OpenLinkSleepNight {
            val staged = night.stages.isNotEmpty()
            fun stage(types: Set<Int>) = if (staged) minutes(night.stages.durationMsForTypes(types)) else null
            return OpenLinkSleepNight(
                epochDay = date.toEpochDay(),
                asleepMinutes = minutes(night.asleepDurationMs()),
                awakeMinutes = stage(AwakeStageTypes),
                remMinutes = stage(setOf(SleepStage.STAGE_REM)),
                lightMinutes = stage(CoreStageTypes),
                deepMinutes = stage(setOf(SleepStage.STAGE_DEEP)),
                inBedMinutes = minutes(Duration.between(night.startTime, night.endTime).toMillis()),
                bedStartMinute = night.startTime.atZone(zone).toLocalTime().toSecondOfDay() / 60,
                bedEndMinute = night.endTime.atZone(zone).toLocalTime().toSecondOfDay() / 60,
            )
        }

        private fun minutes(ms: Long): Int = (ms / 60_000L).toInt().coerceIn(0, OpenLinkSleepNight.MAX_MINUTES)
    }
}
