package tech.mmarca.openvitals.data.repository

import java.time.LocalDate
import com.google.common.truth.Truth.assertThat
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import org.junit.Test
import tech.mmarca.healthcalculations.insights.FastingPlan
import tech.mmarca.healthcalculations.insights.ActivityLevel
import tech.mmarca.healthcalculations.insights.DietGoal
import tech.mmarca.healthcalculations.insights.DietOverrides
import tech.mmarca.healthcalculations.insights.PlannerHealthAnswers
import tech.mmarca.openvitals.domain.model.ActiveFast
import tech.mmarca.openvitals.domain.model.FastRecord
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.FastingSettings
import tech.mmarca.openvitals.domain.model.PlannerSettings

class PlannerCodecTest {

    @Test
    fun `everything survives a round trip`() {
        val settings = PlannerSettings(
            answers = PlannerHealthAnswers(false, false, false, false, true),
            goal = DietGoal.MUSCLE_GAIN,
            activity = ActivityLevel.VIGOROUS,
            overrides = mapOf(DietGoal.MUSCLE_GAIN to DietOverrides(energyKcal = 2800.0, weeklyRatePercent = 0.3)),
            fasting = FastingSettings(
                kind = FastingKind.LOW_DAYS,
                eatingStart = LocalTime.of(12, 30),
                eatingEnd = LocalTime.of(20, 30),
                lowDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY),
                remindersEnabled = true,
                dayTimes = mapOf(DayOfWeek.SUNDAY to FastingPlan.EatingTimes(LocalTime.of(14, 0), LocalTime.of(21, 0))),
            ),
            activeFast = ActiveFast(Instant.ofEpochMilli(1_000), Duration.ofHours(16)),
            history = listOf(FastRecord(Instant.ofEpochMilli(0), Instant.ofEpochMilli(500), Duration.ofHours(14))),
            fastingAllowed = true,
        )

        assertThat(decodePlannerSettings(encodePlannerSettings(settings))).isEqualTo(settings)
    }

    @Test
    fun `nothing and rubbish are an unused planner`() {
        assertThat(decodePlannerSettings(null)).isEqualTo(PlannerSettings())
        assertThat(decodePlannerSettings("not json")).isEqualTo(PlannerSettings())
        assertThat(decodePlannerSettings("""{"answers":{"pregnant":false}}""")).isEqualTo(PlannerSettings())
    }

    @Test
    fun `the plan start day survives a round trip`() {
        val settings = PlannerSettings(goal = DietGoal.MUSCLE_GAIN, planStartedOn = LocalDate.of(2026, 3, 4))
        assertThat(decodePlannerSettings(encodePlannerSettings(settings))).isEqualTo(settings)
    }
}
