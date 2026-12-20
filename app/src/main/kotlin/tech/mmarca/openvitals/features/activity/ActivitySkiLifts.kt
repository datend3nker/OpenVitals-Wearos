package tech.mmarca.openvitals.features.activity

import androidx.health.connect.client.records.ExerciseSessionRecord
import java.time.Instant
import kotlin.math.roundToInt
import tech.mmarca.healthcalculations.insights.SkiRunRecovery
import tech.mmarca.healthcalculations.insights.SkiSegments
import tech.mmarca.openvitals.data.repository.contract.ObservationRepository

/**
 * A ski workout's lifts and runs, from the climb and the steps per minute OpenWatch hands over.
 * [summary] is null when the minutes are not here: a workout from before OpenWatch kept them, or
 * the observations not allowed.
 */
internal data class ActivitySkiLifts(
    val summary: SkiSegments.Summary?,
    /** The fall of the heart rate after each run, on the lift that follows; empty without heart rate. */
    val recoveries: List<SkiRunRecovery.RunRecovery> = emptyList(),
)

/** Whether the exercise type is skiing or snowboarding, the workouts OpenWatch keeps minutes for. */
internal fun isSkiExercise(exerciseType: Int): Boolean =
    exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_SKIING ||
        exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_SNOWBOARDING

/** Whether the workout was recorded by OpenWatch; its source is the app's name or package. */
internal fun isFromOpenWatch(source: String): Boolean = source.contains("openwatch", ignoreCase = true)

/**
 * The lifts of the downhill ski or snowboard workout from [sessionStart] to [sessionEnd]. Null when the workout is no
 * ski workout's to show: it has no minutes and was not recorded by OpenWatch, so its absence says nothing.
 */
internal suspend fun loadActivitySkiLifts(
    repository: ObservationRepository,
    exerciseType: Int,
    source: String,
    sessionStart: Instant,
    sessionEnd: Instant,
    notes: String? = null,
): ActivitySkiLifts? {
    if (!isSkiExercise(exerciseType)) return null
    // Cross-country has no lifts or runs: its kilometre laps are the splits.
    if (CrossCountrySki.of(exerciseType, notes) != null) return null
    // A minute is kept under its start: the one the session begins in starts before it.
    val from = Instant.ofEpochMilli(sessionStart.toEpochMilli().floorDiv(MINUTE_MILLIS) * MINUTE_MILLIS)
    val until = sessionEnd.plusMillis(MINUTE_MILLIS)
    val ascent = repository.between(ObservationRepository.ASCENT_MINUTE, from, until)
    if (ascent.isEmpty()) return if (isFromOpenWatch(source)) ActivitySkiLifts(null) else null
    val steps = repository.between(ObservationRepository.STEPS_MINUTE, from, until)
        .associate { it.at.toEpochMilli().floorDiv(MINUTE_MILLIS) to it.value }
    val minutes = ascent.map {
        SkiSegments.Minute(
            startMillis = it.at.toEpochMilli(),
            climbMetres = it.value.coerceAtLeast(0.0),
            steps = steps[it.at.toEpochMilli().floorDiv(MINUTE_MILLIS)]?.roundToInt(),
        )
    }
    return ActivitySkiLifts(SkiSegments.fromMinutes(minutes, sessionStart.toEpochMilli(), sessionEnd.toEpochMilli()))
}

private const val MINUTE_MILLIS = 60_000L
