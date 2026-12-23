package tech.mmarca.openvitals.features.activity

import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.CardioLoadEstimate
import tech.mmarca.healthcalculations.insights.CardioLoadTimeWindow
import tech.mmarca.healthcalculations.insights.calculateCardioLoad
import tech.mmarca.healthcalculations.model.DailySteps
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.preferences.BodyProfile

/** The workouts that touch [date], newest first. */
internal fun List<ExerciseData>.overlapping(date: LocalDate, zone: ZoneId): List<ExerciseData> {
    val dayStart = date.atStartOfDay(zone).toInstant()
    val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
    return filter { workout ->
        workout.endTime.isAfter(dayStart) && workout.startTime.isBefore(dayEnd)
    }.sortedByDescending { it.startTime }
}

private fun List<ExerciseData>.toCardioLoadTimeWindows(date: LocalDate, zone: ZoneId): List<CardioLoadTimeWindow> {
    val dayStart = date.atStartOfDay(zone).toInstant()
    val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
    return mapNotNull { workout ->
        CardioLoadTimeWindow(
            start = maxOf(workout.startTime, dayStart),
            end = minOf(workout.endTime, dayEnd),
        ).takeIf { it.durationMinutes > 0.0 }
    }
}

/** One day's cardio load, from that day's [samples] and [dayWorkouts]; every screen scores a day with this. */
internal fun dailyCardioLoad(
    date: LocalDate,
    zone: ZoneId,
    steps: DailySteps?,
    samples: List<HeartRateSample>,
    dayWorkouts: List<ExerciseData>,
    restingHeartRate: Long?,
    baselineRestingHeartRate: Long?,
    observedMaxHeartRate: Long?,
    profile: BodyProfile,
): CardioLoadEstimate = calculateCardioLoad(
    steps = steps,
    samples = samples,
    restingHeartRate = restingHeartRate,
    baselineRestingHeartRate = baselineRestingHeartRate,
    observedMaxHeartRate = observedMaxHeartRate,
    activityWindows = dayWorkouts.toCardioLoadTimeWindows(date, zone),
    ageYears = profile.ageYears(date),
    explicitMaxHeartRate = profile.maxHeartRateBpm?.toLong(),
    sex = profile.sex,
)
