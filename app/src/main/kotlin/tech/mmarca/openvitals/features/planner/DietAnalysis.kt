package tech.mmarca.openvitals.features.planner

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import tech.mmarca.healthcalculations.insights.IntakeDay
import tech.mmarca.healthcalculations.insights.WeighIn
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.openvitals.domain.model.DailyMacros
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.FastingSettings
import tech.mmarca.openvitals.domain.model.NutritionNutrient
import tech.mmarca.openvitals.domain.model.WeightEntry

/*
 * The app's side of the planner's inputs. The thresholds here are app heuristics: Health Connect
 * cannot say whether a day's food log is complete.
 */

/** Below this share of the basal rate a day counts as partly logged. */
const val PartialDayBmrShare = 0.6
const val PartialDayFloorKcal = 800.0
const val PartialDayUnknownBmrKcal = 1000.0

/** A 5:2 low-energy day is small on purpose, so it needs less to count. */
const val PartialLowDayKcal = 300.0

/** The energy a day needs to count as fully logged. */
fun completeDayThresholdKcal(bmrKcal: Double?): Double =
    bmrKcal?.let { max(PartialDayFloorKcal, it * PartialDayBmrShare) } ?: PartialDayUnknownBmrKcal

fun intakeDays(
    macros: List<DailyMacros>,
    thresholdKcal: Double,
    settings: FastingSettings,
): List<IntakeDay> = macros.map { day ->
    val energy = day.energyKcal.takeIf { it > 0.0 }
    val lowDay = settings.kind == FastingKind.LOW_DAYS && day.date.dayOfWeek in settings.lowDays
    val minimum = if (lowDay) PartialLowDayKcal else thresholdKcal
    IntakeDay(day.date, energy, complete = energy != null && energy >= minimum)
}

fun weighIns(entries: List<WeightEntry>, zone: ZoneId): List<WeighIn> =
    entries.map { WeighIn(it.time.atZone(zone).toLocalDate(), it.weightKg) }

/** One weight per day, oldest first. */
fun dailyWeights(weighIns: List<WeighIn>): List<WeighIn> =
    weighIns.groupBy { it.date }
        .map { (date, day) -> WeighIn(date, day.sumOf { it.weightKg } / day.size) }
        .sortedBy { it.date }

/** Today's intake; null when nothing with a value was logged. */
fun intakeOn(macros: List<DailyMacros>, date: LocalDate): TodayIntake? {
    val day = macros.firstOrNull { it.date == date } ?: return null
    val intake = TodayIntake(
        energyKcal = day.energyKcal.takeIf { it > 0.0 },
        proteinGrams = day.proteinGrams.takeIf { it > 0.0 },
        fibreGrams = day.nutrientValues[NutritionNutrient.DIETARY_FIBER]?.takeIf { it > 0.0 },
    )
    return intake.takeIf { it != TodayIntake() }
}

data class TodayIntake(
    val energyKcal: Double? = null,
    val proteinGrams: Double? = null,
    val fibreGrams: Double? = null,
)

/**
 * Mean daily energy spent in training above rest over [days] days. A workout without active
 * energy counts its total less the basal rate over its length. Null when there were workouts
 * and none says what it burned; with only some silent the result is a lower bound.
 */
fun exerciseKcalPerDay(workouts: List<ExerciseData>, bmrKcal: Double?, days: Long): Double? {
    val energies = workouts.mapNotNull { workout ->
        workout.activeCaloriesKcal
            ?: workout.totalCaloriesKcal?.let { total ->
                val resting = (bmrKcal ?: 0.0) * Duration.ofMillis(workout.durationMs).toMinutes() / MinutesPerDay
                max(0.0, total - resting)
            }
    }
    if (workouts.isNotEmpty() && energies.isEmpty()) return null
    return energies.sum() / days
}

private const val MinutesPerDay = 1440.0
