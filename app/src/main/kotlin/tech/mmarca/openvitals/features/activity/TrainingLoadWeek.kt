package tech.mmarca.openvitals.features.activity

import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.AcuteChronicLoad
import tech.mmarca.healthcalculations.insights.CardioLoadConfidence
import tech.mmarca.healthcalculations.insights.CardioLoadTimeWindow
import tech.mmarca.healthcalculations.insights.ChronicLoadDays
import tech.mmarca.healthcalculations.insights.HeartRateRecoveryReading
import tech.mmarca.healthcalculations.insights.TrainingLoadVerdict
import tech.mmarca.healthcalculations.insights.acuteChronicLoad
import tech.mmarca.healthcalculations.insights.recoveryTimeHours
import tech.mmarca.healthcalculations.insights.workoutTrimp
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.preferences.BiologicalSex
import tech.mmarca.healthcalculations.stats.medianOrNull
import kotlin.math.roundToInt

/** Earlier sessions needed before the usual session, and so a recovery time, is known. */
internal const val MIN_EARLIER_SESSIONS = 3

/**
 * The week's load against the usual week, from the days' cardio load (the same score the detail screen
 * shows). A day without a reading is no entry, so a thin history gives null.
 */
internal fun ActivityOverviewUiState.trainingLoadWeek(): AcuteChronicLoad? =
    acuteChronicLoad(
        dailyLoad = days
            .filter { it.cardioLoadConfidence != CardioLoadConfidence.NO_DATA }
            .associate { it.date to it.cardioLoad.toDouble() },
        endDate = selectedDate,
    )

/** A rough recovery time after one session, an app heuristic and not medical advice. */
internal data class RecoveryTimeEstimate(
    val hours: Int,
    /** How this week compares with the last four, when the sessions say; it lengthened the time on a spike. */
    val verdict: TrainingLoadVerdict?,
    /** The earlier sessions the session was measured against. */
    val earlierSessions: Int,
)

/** What a recovery time reads besides the sessions: the heart rates that give a session its load. */
internal data class RecoveryInputs(
    val restingBpm: Long,
    val maxBpm: Long,
    val sex: BiologicalSex?,
    /** How far today's resting rate is above its baseline, in percent. Negative below. */
    val restingDeltaPercent: Double? = null,
)

/**
 * The recovery time after [workout], from its Banister load against the usual one of [earlier] (the
 * sessions of the 28 days before it, [heartRateSamples] covering them all). Null without a load for
 * the session or [MIN_EARLIER_SESSIONS] earlier ones with a load.
 */
internal fun estimateRecoveryTime(
    workout: ExerciseData,
    earlier: List<ExerciseData>,
    heartRateSamples: List<HeartRateSample>,
    inputs: RecoveryInputs,
    heartRateRecovery: HeartRateRecoveryReading?,
    zone: ZoneId = ZoneId.systemDefault(),
): RecoveryTimeEstimate? {
    val sessionLoad = sessionLoad(workout, heartRateSamples, inputs) ?: return null
    val earlierLoads = earlier
        .filter { it.id != workout.id && it.endTime <= workout.startTime }
        .mapNotNull { session -> sessionLoad(session, heartRateSamples, inputs)?.let { session to it } }
    if (earlierLoads.size < MIN_EARLIER_SESSIONS) return null
    val usual = earlierLoads.map { it.second }.medianOrNull() ?: return null

    val day = workout.startTime.atZone(zone).toLocalDate()
    val dailyLoad = (0 until ChronicLoadDays).associate { day.minusDays(it.toLong()) to 0.0 }.toMutableMap()
    (earlierLoads + (workout to sessionLoad)).forEach { (session, load) ->
        val date = session.startTime.atZone(zone).toLocalDate()
        if (date in dailyLoad) dailyLoad[date] = dailyLoad.getValue(date) + load
    }
    val verdict = acuteChronicLoad(dailyLoad, day)?.verdict
    val hours = recoveryTimeHours(
        sessionLoad = sessionLoad,
        usualSessionLoad = usual,
        heartRateRecoveryDropBpm = heartRateRecovery?.headlineDropBpm?.toInt(),
        restingHeartRateDeltaPercent = inputs.restingDeltaPercent,
        verdict = verdict,
    ) ?: return null
    return RecoveryTimeEstimate(hours.roundToInt(), verdict, earlierLoads.size)
}

private fun sessionLoad(
    session: ExerciseData,
    heartRateSamples: List<HeartRateSample>,
    inputs: RecoveryInputs,
): Double? = workoutTrimp(
    samples = heartRateSamples.filter { it.time >= session.startTime && it.time <= session.endTime },
    restingHeartRateBpm = inputs.restingBpm,
    maxHeartRateBpm = inputs.maxBpm,
    activeWindows = listOf(CardioLoadTimeWindow(start = session.startTime, end = session.endTime)),
    sex = inputs.sex,
)?.takeIf { it > 0.0 }

internal fun LocalDate.recoveryLookbackStart(): LocalDate = minusDays(ChronicLoadDays - 1L)
