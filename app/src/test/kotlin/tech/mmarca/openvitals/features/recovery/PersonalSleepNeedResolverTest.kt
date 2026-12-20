package tech.mmarca.openvitals.features.recovery

import io.mockk.coEvery
import io.mockk.mockk
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import tech.mmarca.openvitals.data.repository.FakeObservationRepository
import tech.mmarca.openvitals.data.repository.contract.FakePreferences
import tech.mmarca.openvitals.healthconnect.HealthConnectManager
import tech.mmarca.openvitals.util.MainDispatcherRule

class PersonalSleepNeedResolverTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test fun `a refused history read leaves the age band instead of failing the caller`() = runTest {
        val hc = mockk<HealthConnectManager>()
        coEvery { hc.readSleepData(any(), any(), any()) } throws IllegalStateException("refused")
        val resolver = PersonalSleepNeedResolver(
            hc,
            FakePreferences(),
            SleepObservations(FakeObservationRepository()),
            mainDispatcherRule.dispatcherProvider,
        )

        assertNull(resolver.resolve(LocalDate.of(2026, 6, 10), 30, tech.mmarca.healthcalculations.preferences.SleepWindow.Default))
    }

    @Test fun `the failure that left the age band is handed on`() = runTest {
        val hc = mockk<HealthConnectManager>()
        val refused = IllegalStateException("refused")
        coEvery { hc.readSleepData(any(), any(), any()) } throws refused
        val resolver = PersonalSleepNeedResolver(
            hc,
            FakePreferences(),
            SleepObservations(FakeObservationRepository()),
            mainDispatcherRule.dispatcherProvider,
        )

        val resolution = resolver.resolveWithFailure(LocalDate.of(2026, 6, 10), 30, tech.mmarca.healthcalculations.preferences.SleepWindow.Default)

        assertNull(resolution.need)
        org.junit.Assert.assertSame(refused, resolution.failure)
    }
}
