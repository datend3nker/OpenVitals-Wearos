package tech.mmarca.openvitals.features.planner

import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.AdaptiveExpenditure
import tech.mmarca.healthcalculations.insights.DietPlan
import tech.mmarca.healthcalculations.insights.DietRequest
import tech.mmarca.healthcalculations.insights.DietTargetCalculator
import tech.mmarca.healthcalculations.insights.ExpenditureEstimate
import tech.mmarca.healthcalculations.insights.FastingPlan
import tech.mmarca.healthcalculations.insights.PlannerEligibility
import tech.mmarca.healthcalculations.insights.PlannerScreening
import tech.mmarca.healthcalculations.insights.ScreeningLevel
import tech.mmarca.healthcalculations.insights.ScreeningReason
import tech.mmarca.healthcalculations.insights.WeighIn
import tech.mmarca.healthcalculations.insights.basalMetabolicRateKcal
import tech.mmarca.openvitals.domain.model.PlannerSettings

/** Everything the planner screens show, worked out from the settings and the health data. */
data class PlannerUi(
    val settings: PlannerSettings,
    /** Null while Health Connect is being read. */
    val data: PlannerHealthData? = null,
    /** Null before the health questions are answered, or while [data] is null. */
    val eligibility: PlannerEligibility? = null,
    val dietPlan: DietPlan? = null,
    val expenditure: ExpenditureEstimate? = null,
    val todayIntake: TodayIntake? = null,
    val weights: List<WeighIn> = emptyList(),
    /** The energy a day needs to count as fully logged. */
    val completeDayKcal: Double = PartialDayUnknownBmrKcal,
    /** Set when today is a 5:2 low-energy day: what such a day holds, if maintenance is known. */
    val lowDayToday: Boolean = false,
    val lowDayKcal: Double? = null,
) {
    val fastingBlocked: Boolean get() = eligibility?.fasting?.level == ScreeningLevel.BLOCK
}

fun buildPlannerUi(
    settings: PlannerSettings,
    data: PlannerHealthData?,
    today: LocalDate,
    zone: ZoneId,
): PlannerUi {
    if (data == null) return PlannerUi(settings)
    val bmr = data.profile.basalMetabolicRateKcal(today)
    val threshold = completeDayThresholdKcal(bmr)
    val weighIns = weighIns(data.weights, zone)
    val expenditure = AdaptiveExpenditure.estimate(
        intakeDays(data.macros, threshold, settings.fasting),
        weighIns,
        today,
    )
    val eligibility = settings.answers?.let { PlannerScreening.screen(it, data.profile, today) }
    val dietPlan = settings.goal?.let { goal ->
        settings.answers?.let { answers ->
            DietTargetCalculator.plan(
                DietRequest(
                    goal = goal,
                    activity = settings.activity,
                    answers = answers,
                    measuredExpenditureKcal = (expenditure as? ExpenditureEstimate.Measured)?.expenditureKcal,
                    fatFreeMassKg = data.fatFreeMassKg,
                    exerciseKcalPerDay = data.workouts?.let { exerciseKcalPerDay(it, bmr, IntakeHistoryDays) },
                    overrides = settings.overridesFor(goal),
                ),
                data.profile,
                today,
            )
        }
    }
    val lowDay = (settings.fasting.plan() as? FastingPlan.WeeklyLowDays)
        ?.let { today.dayOfWeek in it.lowDays && eligibility?.fasting?.level != ScreeningLevel.BLOCK }
        ?: false
    val maintenance = (dietPlan as? DietPlan.Targets)?.maintenanceKcal
        ?: bmr?.let { it * settings.activity.factor }
    return PlannerUi(
        settings = settings,
        data = data,
        eligibility = eligibility,
        dietPlan = dietPlan,
        expenditure = expenditure,
        todayIntake = intakeOn(data.macros, today),
        weights = dailyWeights(weighIns),
        completeDayKcal = threshold,
        lowDayToday = lowDay,
        lowDayKcal = if (lowDay) maintenance?.let(FastingPlan.WeeklyLowDays::lowDayEnergyKcal) else null,
    )
}

/** Block reasons that only mean a value could not be read. */
private val UnreadableReasons = setOf(ScreeningReason.BODY_SIZE_UNKNOWN, ScreeningReason.ABOVE_STUDIED_AGE)

/**
 * Keeps what screening just said where the reminders can ask it, and drops a running fast once
 * fasting is no longer offered. When the profile could not be read and only a missing value
 * blocks, nothing is taken away.
 */
fun PlannerSettings.withScreening(ui: PlannerUi): PlannerSettings {
    // Worked out from older answers: the next result is on its way.
    if (ui.settings.answers != answers) return this
    val verdict = ui.eligibility?.fasting ?: return this
    return when {
        verdict.level != ScreeningLevel.BLOCK -> copy(fastingAllowed = true)
        ui.data?.profileReadFailed == true && UnreadableReasons.containsAll(verdict.reasons) -> this
        else -> copy(fastingAllowed = false, activeFast = null)
    }
}
