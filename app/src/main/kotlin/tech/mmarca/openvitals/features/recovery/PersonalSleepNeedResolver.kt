package tech.mmarca.openvitals.features.recovery

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.healthcalculations.insights.SleepNeedRange
import tech.mmarca.healthcalculations.preferences.SleepWindow
import tech.mmarca.openvitals.data.repository.contract.SleepNeedPreferences
import tech.mmarca.openvitals.healthconnect.HealthConnectManager

/**
 * The one place the sleep need the score is measured against is resolved, so the sleep screen, the
 * dashboard, the recovery screen and the shared rows give the same number: the need the user
 * states, else the estimate from their own free nights ([SleepNeedHistoryDays] back from `end`),
 * and null while only the age band applies, so the score keeps it. The recovery screen reaches the
 * same rule through [sleepInsightsFor], which it also needs the debt from.
 */
@Singleton
class PersonalSleepNeedResolver @Inject constructor(
    private val hc: HealthConnectManager,
    private val sleepNeedPreferences: SleepNeedPreferences,
    private val sleepObservations: SleepObservations,
) {
    /** The need the score takes for the nights up to [end], or null for the age band. */
    suspend fun resolve(end: LocalDate, ageYears: Int?, sleepWindow: SleepWindow): SleepNeedRange? {
        val stated = sleepNeedPreferences.sleepNeedMinutes
        // A stated need is a point: no history is read for it.
        val sessions = if (stated != null) {
            emptyList()
        } else {
            hc.readSleepData(end.minusDays(SleepNeedHistoryDays - 1), end, sleepWindow).sessions
        }
        val alarmSamples = if (stated != null) {
            emptyList()
        } else {
            sleepObservations.alarmSamples(end.minusDays(SleepNeedHistoryDays - 1), end)
        }
        return sleepInsightsFor(
            sessions = sessions,
            alarmSamples = alarmSamples,
            end = end,
            ageYears = ageYears,
            statedNeedMinutes = stated,
            sleepWindow = sleepWindow,
        ).personalNeed
    }
}
