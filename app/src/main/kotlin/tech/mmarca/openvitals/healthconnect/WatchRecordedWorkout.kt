package tech.mmarca.openvitals.healthconnect

import tech.mmarca.healthcalculations.model.ExerciseSegmentData
import tech.mmarca.openvitals.domain.model.isRestOrPause
import tech.mmarca.healthcalculations.insights.HeartRateRecoveryWindow
import tech.mmarca.healthcalculations.insights.HeartRateRecoveryReading
import tech.mmarca.healthcalculations.insights.HeartRateRecoveryUnavailable
import tech.mmarca.healthcalculations.insights.heartRateRecoveryUnavailableFor
import tech.mmarca.healthcalculations.insights.heartRateRecoveryWindowFor
import tech.mmarca.healthcalculations.model.ExerciseData

/** The `clientRecordId` prefix of the sessions OpenWatch writes for a workout its watch recorded. */
private const val WatchWorkoutClientIdPrefix = "wearos_workout_"

/** Whether the watch recorded [this] with its own stop: OpenWatch's session, which ends when the wearer stopped. */
internal fun ExerciseData.isWatchRecorded(): Boolean = clientRecordId?.startsWith(WatchWorkoutClientIdPrefix) == true

/**
 * The recovery window of [workout]: its trailing rest segment, or for a watch's recording (which writes no rest
 * segment, the heart rate after its end being the recovery) its end.
 */
internal fun recoveryWindowOf(workout: ExerciseData): HeartRateRecoveryWindow? =
    heartRateRecoveryWindowFor(workout, endsAtStop = workout.isWatchRecorded())
        // A workout with working segments is no recovery test.
        ?.takeIf { workout.segments.all(ExerciseSegmentData::isRestOrPause) }

/** Why [workout] has no comparable recovery, by the same stop [recoveryWindowOf] takes. */
internal fun recoveryUnavailableOf(workout: ExerciseData, reading: HeartRateRecoveryReading?): HeartRateRecoveryUnavailable? =
    heartRateRecoveryUnavailableFor(workout, reading, endsAtStop = workout.isWatchRecorded())
