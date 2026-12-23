package tech.mmarca.openvitals.features.planner

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.WeightRecord
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tech.mmarca.healthcalculations.insights.DietGoal
import tech.mmarca.healthcalculations.model.DailyRestingHR
import tech.mmarca.healthcalculations.model.DatePeriod
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.preferences.SleepWindow
import tech.mmarca.healthcalculations.preferences.BodyProfile
import tech.mmarca.openvitals.core.performance.DefaultDispatcherProvider
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.BodyRepository
import tech.mmarca.openvitals.data.repository.contract.HealthRepository
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.SleepRepository
import tech.mmarca.openvitals.data.repository.contract.SleepWindowPreferences
import tech.mmarca.openvitals.domain.model.PlannerSettings
import tech.mmarca.openvitals.domain.model.WeightEntry
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class PlannerTrendsTest {

    private val today = LocalDate.of(2026, 6, 30)

    @Test
    fun thePeriodFollowsThePlanStartWithinItsBounds() {
        fun start(planStartedOn: LocalDate?) = trendPeriod(planStartedOn, today).start
        assertEquals(today.minusDays(89), start(null))
        assertEquals(today.minusDays(40), start(today.minusDays(40)))
        assertEquals(today.minusDays(27), start(today.minusDays(3)))
        assertEquals(today.minusDays(89), start(today.minusDays(400)))
    }

    @Test
    fun aPlanIsDatedWhenItBeginsAndForgottenWhenItEnds() {
        val none = PlannerSettings()
        val started = none.copy(goal = DietGoal.MUSCLE_GAIN).datingPlanFrom(none, today)
        assertEquals(today, started.planStartedOn)
        val changed = started.copy(goal = DietGoal.GENERAL_HEALTH).datingPlanFrom(started, today.plusDays(5))
        assertEquals(today, changed.planStartedOn)
        assertNull(changed.copy(goal = null).datingPlanFrom(changed, today.plusDays(9)).planStartedOn)
        // A plan from before the start day was kept has none, and gets none from a later change.
        val old = PlannerSettings(goal = DietGoal.MUSCLE_GAIN)
        assertNull(old.copy(goal = DietGoal.GENERAL_HEALTH).datingPlanFrom(old, today).planStartedOn)
    }

    @Test
    fun aRefusedReadAFailedReadAndAnEmptyOneStayApart() = runTest {
        val period = DatePeriod(today.minusDays(27), today)
        val health = mockk<HealthRepository>()
        coEvery { health.grantedPermissions() } returns setOf(
            HealthPermission.getReadPermission(WeightRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        )
        val body = mockk<BodyRepository>()
        coEvery { body.loadWeightEntries(any(), any()) } throws IllegalStateException("rate limited")
        val sleep = mockk<SleepRepository>()
        coEvery { sleep.loadSleepSessions(any(), any()) } returns listOf(night(today, hours = 7))
        val heart = mockk<HeartRepository>()
        coEvery { heart.loadDailyRestingHR(any(), any()) } returns emptyList<DailyRestingHR>()
        val activity = mockk<ActivityRepository>()
        val bodyProfile = mockk<BodyProfilePreferences>()
        every { bodyProfile.bodyProfile() } returns BodyProfile()
        val window = mockk<SleepWindowPreferences>()
        every { window.sleepWindow } returns SleepWindow.Default

        val trends = HealthConnectPlannerTrendsSource(
            health, body, sleep, heart, activity, bodyProfile, window, DefaultDispatcherProvider,
        ).load(period)

        assertEquals(TrendReading.Unreadable, trends.weight)
        assertEquals(TrendReading.NotAllowed, trends.leanMass)
        assertEquals(TrendReading.NotAllowed, trends.trainingLoad)
        // A day without a night has no value, not zero hours of sleep.
        assertEquals(TrendReading.Days(listOf(TrendPoint(today, 7 * 3_600_000.0))), trends.sleepMillis)
        assertEquals(TrendReading.Days(emptyList()), trends.restingHeartRate)
        coVerify(exactly = 0) { heart.loadHeartRateSamples(any<LocalDate>(), any()) }
    }

    @Test
    fun daysWithoutHeartRateOrActivityHaveNoTrainingLoad() = runTest {
        val period = DatePeriod(today.minusDays(27), today)
        val health = mockk<HealthRepository>()
        coEvery { health.grantedPermissions() } returns setOf(HealthPermission.getReadPermission(HeartRateRecord::class))
        val heart = mockk<HeartRepository>(relaxed = true)
        coEvery { heart.loadDailyRestingHR(any(), any()) } returns emptyList()
        coEvery { heart.loadHeartRateSamples(any<LocalDate>(), any()) } returns emptyList()
        val activity = mockk<ActivityRepository>()
        coEvery { activity.loadDailySteps(any(), any()) } returns emptyList()
        coEvery { activity.loadWorkouts(any(), any()) } returns emptyList()
        val bodyProfile = mockk<BodyProfilePreferences>()
        every { bodyProfile.bodyProfile() } returns BodyProfile()

        val source = HealthConnectPlannerTrendsSource(
            health, mockk(), mockk(), heart, activity, bodyProfile, mockk(), DefaultDispatcherProvider,
        )

        assertEquals(TrendReading.Days(emptyList()), source.loadTrainingLoad(period))
    }

    @Test
    fun theWeightTrendReachesBackBeforeAShortPeriod() = runTest {
        val period = DatePeriod(today.minusDays(27), today)
        val health = mockk<HealthRepository>()
        coEvery { health.grantedPermissions() } returns setOf(HealthPermission.getReadPermission(WeightRecord::class))
        val body = mockk<BodyRepository>()
        coEvery { body.loadWeightEntries(period.start.minusDays(28), period.end) } returns listOf(
            weighIn(today.minusDays(28), 82.0),
            weighIn(today.minusDays(14), 81.0),
            weighIn(today, 80.0),
        )

        val trends = HealthConnectPlannerTrendsSource(
            health, body, mockk(), mockk(), mockk(), mockk(), mockk(), DefaultDispatcherProvider,
        ).load(period)

        assertEquals(
            listOf(today.minusDays(14), today),
            (trends.weight as TrendReading.Days).points.map { it.date },
        )
        assertEquals(-0.5, trends.weightChangeKgPerWeek!!, 0.001)
    }

    private fun weighIn(date: LocalDate, kg: Double) =
        WeightEntry(time = date.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant(), weightKg = kg, source = "test")

    private fun night(wakeDay: LocalDate, hours: Long): SleepData {
        val end = wakeDay.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant()
        val length = Duration.ofHours(hours)
        return SleepData(
            id = "night",
            startTime = end.minus(length),
            endTime = end,
            durationMs = length.toMillis(),
            source = "test",
        )
    }
}

