package tech.mmarca.openvitals.features.recovery

import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.healthcalculations.insights.SleepNeedRange
import tech.mmarca.healthcalculations.preferences.SleepWindow
import tech.mmarca.openvitals.core.performance.DefaultDispatcherProvider
import tech.mmarca.openvitals.core.performance.DispatcherProvider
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
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider,
) {
    /** The need the score takes for the nights up to [end], or null for the age band. */
    suspend fun resolve(end: LocalDate, ageYears: Int?, sleepWindow: SleepWindow): SleepNeedRange? {
        val stated = sleepNeedPreferences.sleepNeedMinutes
        // A stated need is a point: no history is read for it.
        // The estimate is an extra: a refused history read leaves the age band, it never takes the
        // score's own rows with it.
        val history = if (stated != null) {
            null
        } else {
            try {
                val from = end.minusDays(SleepNeedHistoryDays - 1)
                hc.readSleepData(from, end, sleepWindow).sessions to sleepObservations.alarmSamples(from, end)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                return null
            }
        }
        val sessions = history?.first.orEmpty()
        val alarmSamples = history?.second.orEmpty()
        // The callers run on the main dispatcher; the figures over weeks of nights are CPU work.
        return withContext(dispatchers.default) {
            sleepInsightsFor(
                sessions = sessions,
                alarmSamples = alarmSamples,
                end = end,
                ageYears = ageYears,
                statedNeedMinutes = stated,
                sleepWindow = sleepWindow,
            ).personalNeed
        }
    }
}
