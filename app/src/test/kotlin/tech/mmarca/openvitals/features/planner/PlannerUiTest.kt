package tech.mmarca.openvitals.features.planner

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.insights.DietGoal
import tech.mmarca.healthcalculations.insights.DietPlan
import tech.mmarca.healthcalculations.insights.ExpenditureEstimate
import tech.mmarca.healthcalculations.insights.PlannerHealthAnswers
import tech.mmarca.healthcalculations.insights.ScreeningLevel
import tech.mmarca.healthcalculations.preferences.BiologicalSex
import tech.mmarca.healthcalculations.preferences.BodyProfile
import tech.mmarca.openvitals.domain.model.ActiveFast
import tech.mmarca.openvitals.domain.model.DailyMacros
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.FastingSettings
import tech.mmarca.openvitals.domain.model.NutritionNutrient
import tech.mmarca.openvitals.domain.model.PlannerSettings

class PlannerUiTest {

    // A Monday.
    private val today = LocalDate.of(2026, 3, 2)
    private val zone = ZoneOffset.UTC
    private val healthy = PlannerHealthAnswers(
        pregnant = false,
        breastfeeding = false,
        eatingDisorderHistory = false,
        type1Diabetes = false,
        insulinOrSulfonylurea = false,
    )
    private val profile =
        BodyProfile(birthYear = 1990, weightKg = 80.0, heightCm = 180.0, sex = BiologicalSex.MALE)

    private fun macros(date: LocalDate, kcal: Double, protein: Double = 0.0, fibre: Double? = null) = DailyMacros(
        date = date,
        energyKcal = kcal,
        proteinGrams = protein,
        carbsGrams = 0.0,
        fatGrams = 0.0,
        nutrientValues = fibre?.let { mapOf(NutritionNutrient.DIETARY_FIBER to it) }.orEmpty(),
    )

    private fun build(settings: PlannerSettings, data: PlannerHealthData?) =
        buildPlannerUi(settings, data, today, zone)

    @Test
    fun `nothing is planned before the questions are answered`() {
        val ui = build(PlannerSettings(goal = DietGoal.WEIGHT_LOSS), PlannerHealthData(profile))

        assertThat(ui.eligibility).isNull()
        assertThat(ui.dietPlan).isNull()
    }

    @Test
    fun `targets and today's intake come together`() {
        val data = PlannerHealthData(profile, listOf(macros(today, 900.0, protein = 60.0, fibre = 12.0)))

        val ui = build(PlannerSettings(answers = healthy, goal = DietGoal.WEIGHT_LOSS), data)

        assertThat(ui.dietPlan).isInstanceOf(DietPlan.Targets::class.java)
        assertThat(ui.todayIntake).isEqualTo(TodayIntake(900.0, 60.0, 12.0))
        assertThat(ui.expenditure).isInstanceOf(ExpenditureEstimate.NotEnoughData::class.java)
    }

    @Test
    fun `a missing birth year blocks fasting and targets`() {
        val ui = build(
            PlannerSettings(answers = healthy, goal = DietGoal.GENERAL_HEALTH),
            PlannerHealthData(profile.copy(birthYear = null)),
        )

        assertThat(ui.fastingBlocked).isTrue()
        assertThat(ui.dietPlan).isInstanceOf(DietPlan.Blocked::class.java)
    }

    @Test
    fun `a block ends a running fast and silences reminders`() {
        val settings = PlannerSettings(
            answers = healthy.copy(pregnant = true),
            activeFast = ActiveFast(java.time.Instant.EPOCH, java.time.Duration.ofHours(16)),
            fastingAllowed = true,
        )

        val after = settings.withScreening(build(settings, PlannerHealthData(profile)))

        assertThat(after.fastingAllowed).isFalse()
        assertThat(after.activeFast).isNull()
    }

    @Test
    fun `a failed read takes nothing away`() {
        val settings = PlannerSettings(answers = healthy, fastingAllowed = true)
        val ui = build(settings, PlannerHealthData(profile.copy(weightKg = null), profileReadFailed = true))

        assertThat(ui.eligibility?.fasting?.level).isEqualTo(ScreeningLevel.BLOCK)
        assertThat(settings.withScreening(ui)).isEqualTo(settings)
    }

    @Test
    fun `a failed read does not soften a block the answers give`() {
        val settings = PlannerSettings(answers = healthy.copy(pregnant = true), fastingAllowed = true)
        val ui = build(settings, PlannerHealthData(profile.copy(weightKg = null), profileReadFailed = true))

        assertThat(settings.withScreening(ui).fastingAllowed).isFalse()
    }

    @Test
    fun `a 5 to 2 low day is flagged instead of one daily target`() {
        val settings = PlannerSettings(
            answers = healthy,
            goal = DietGoal.WEIGHT_LOSS,
            fasting = FastingSettings(kind = FastingKind.LOW_DAYS),
        )

        val ui = build(settings, PlannerHealthData(profile))

        assertThat(ui.lowDayToday).isTrue()
        val maintenance = (ui.dietPlan as DietPlan.Targets).maintenanceKcal
        assertThat(ui.lowDayKcal).isWithin(0.5).of(maintenance * 0.25)
    }

    @Test
    fun `partly logged days are not complete`() {
        val days = intakeDays(
            listOf(macros(today, 400.0), macros(today.minusDays(1), 2000.0), macros(today.minusDays(3), 0.0)),
            thresholdKcal = completeDayThresholdKcal(1800.0),
            settings = FastingSettings(),
        )

        assertThat(days.map { it.complete }).containsExactly(false, true, false).inOrder()
        assertThat(days.last().energyKcal).isNull()
    }

    @Test
    fun `a low day needs less to count as complete`() {
        val days = intakeDays(
            listOf(macros(today, 450.0)),
            thresholdKcal = 1000.0,
            settings = FastingSettings(kind = FastingKind.LOW_DAYS),
        )

        assertThat(days.single().complete).isTrue()
    }

    @Test
    fun `the weight trend needs a week`() {
        val weights = (0..2).map { tech.mmarca.healthcalculations.insights.WeighIn(today.minusDays(14L - it * 7), 80.0 - it) }

        assertThat(weeklyWeightChangeKg(weights, today)).isWithin(1e-9).of(-1.0)
        assertThat(weeklyWeightChangeKg(weights.takeLast(1), today)).isNull()
    }

    @Test
    fun `own numbers are kept within what can be typed`() {
        assertThat(parseOwnValue("", EnergyRange).getOrNull()).isNull()
        assertThat(parseOwnValue("2000", EnergyRange).getOrNull()).isEqualTo(2000.0)
        assertThat(parseOwnValue("0,5", RateRange).getOrNull()).isEqualTo(0.5)
        assertThat(parseOwnValue("20", EnergyRange).isFailure).isTrue()
        assertThat(parseOwnValue("abc", EnergyRange).isFailure).isTrue()
    }
}
