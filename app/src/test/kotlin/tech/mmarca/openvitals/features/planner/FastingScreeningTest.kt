package tech.mmarca.openvitals.features.planner

import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test
import tech.mmarca.healthcalculations.insights.PlannerHealthAnswers
import tech.mmarca.healthcalculations.preferences.BodyProfile
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.BodyRepository
import tech.mmarca.openvitals.data.repository.contract.PlannerPreferences
import tech.mmarca.openvitals.domain.model.ActiveFast
import tech.mmarca.openvitals.domain.model.PlannerSettings
import tech.mmarca.openvitals.features.planner.reminders.FastingReminderSettings

class FastingScreeningTest {

    private val today = LocalDate.of(2026, 3, 2)
    private val fast = ActiveFast(Instant.EPOCH, Duration.ofHours(16))
    private val stored = MutableStateFlow(PlannerSettings())
    private val preferences = object : PlannerPreferences {
        override val settings = stored
        override fun update(transform: (PlannerSettings) -> PlannerSettings) {
            stored.value = transform(stored.value)
        }
        override fun updateDurably(transform: (PlannerSettings) -> PlannerSettings): Boolean {
            update(transform)
            return true
        }
    }
    private val profiles = mockk<BodyProfilePreferences>()
    private val body = mockk<BodyRepository>()
    private val reminders = mockk<FastingReminderSettings>(relaxed = true)
    private val keeper = FastingScreeningKeeper(preferences, profiles, body, reminders)

    private fun answers(pregnant: Boolean) = PlannerHealthAnswers(
        pregnant = pregnant,
        breastfeeding = false,
        eatingDisorderHistory = false,
        type1Diabetes = false,
        insulinOrSulfonylurea = false,
    )

    private fun profile(birthYear: Int? = 1990, weightKg: Double? = 80.0) =
        BodyProfile(birthYear = birthYear, weightKg = weightKg, heightCm = 180.0)

    private fun declared(profile: BodyProfile) {
        every { profiles.bodyProfile() } returns profile
    }

    private fun measured(profile: BodyProfile) {
        coEvery { body.resolveBodyProfile(any()) } returns profile
    }

    private fun readFails() {
        coEvery { body.resolveBodyProfile(any()) } throws IllegalStateException("refused")
    }

    @Test
    fun `a healthy profile allows fasting and re-plans the reminder`() = runTest {
        stored.value = PlannerSettings(answers = answers(pregnant = false))
        declared(profile())
        measured(profile())

        keeper.rescreen(today)

        assertThat(stored.value.fastingAllowed).isTrue()
        verify { reminders.applyStoredConfig() }
    }

    @Test
    fun `an age block ends a running fast`() = runTest {
        stored.value = PlannerSettings(answers = answers(pregnant = false), activeFast = fast, fastingAllowed = true)
        declared(profile(birthYear = 2010))
        measured(profile(birthYear = 2010))

        keeper.rescreen(today)

        assertThat(stored.value.fastingAllowed).isFalse()
        assertThat(stored.value.activeFast).isNull()
    }

    @Test
    fun `a failed read does not lift a block`() = runTest {
        stored.value = PlannerSettings(answers = answers(pregnant = false), fastingAllowed = false)
        declared(profile(weightKg = 80.0))
        readFails()

        keeper.rescreen(today)

        assertThat(stored.value.fastingAllowed).isFalse()
    }

    @Test
    fun `a failed read does not soften a block the answers give`() = runTest {
        stored.value = PlannerSettings(answers = answers(pregnant = true), fastingAllowed = true)
        declared(profile(weightKg = null))
        readFails()

        keeper.rescreen(today)

        assertThat(stored.value.fastingAllowed).isFalse()
    }

    @Test
    fun `an unknown weight silences reminders but keeps the running fast`() = runTest {
        stored.value = PlannerSettings(answers = answers(pregnant = false), activeFast = fast, fastingAllowed = true)
        declared(profile(weightKg = null))
        measured(profile(weightKg = null))

        keeper.rescreen(today)

        assertThat(stored.value.fastingAllowed).isFalse()
        assertThat(stored.value.activeFast).isEqualTo(fast)
    }
}
