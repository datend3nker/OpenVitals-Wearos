package tech.mmarca.openvitals.features.recovery

import tech.mmarca.openvitals.data.repository.contract.ObservationRepository
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import tech.mmarca.openlink.OpenLinkObservation
import tech.mmarca.openvitals.data.repository.FakeObservationRepository

class SleepObservationsTest {
    private val day = LocalDate.of(2026, 12, 1)
    private val noon = day.atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds(12 * 3600).toEpochMilli()

    private fun rating(at: Long, value: Double, device: String) =
        OpenLinkObservation("sleep.rating", at, value, deviceId = device)

    private suspend fun ratings(vararg rows: OpenLinkObservation) =
        SleepObservations(FakeObservationRepository(rows.toList())).ratingsByDate(day, day, ZoneOffset.UTC)

    @Test
    fun `two ratings at the same instant from two devices give the same result in either order`() = runTest {
        val a = rating(noon, 2.0, "w1")
        val b = rating(noon, 5.0, "w2")

        assertEquals(mapOf(day to 5), ratings(a, b))
        assertEquals(mapOf(day to 5), ratings(b, a))
    }

    @Test
    fun `a later rating beats an earlier one whatever its device`() = runTest {
        val result = ratings(rating(noon + 1_000, 3.0, "w1"), rating(noon, 4.0, "w2"))

        assertEquals(mapOf(day to 3), result)
    }

    @Test
    fun `answers are read beside the alarm samples as confirmed ones, 0 meaning an alarm woke them`() = runTest {
        val repo = FakeObservationRepository(
            listOf(
                OpenLinkObservation("sleep.alarm_set", noon, 1.0),
                OpenLinkObservation("sleep.woke_naturally", noon + 1_000, 1.0),
                OpenLinkObservation("sleep.woke_naturally", noon + 2_000, 0.0),
            ),
        )

        val samples = SleepObservations(repo).alarmSamples(day, day, ZoneOffset.UTC)

        assertEquals(
            listOf(
                AlarmSample(Instant.ofEpochMilli(noon), alarmSet = true),
                AlarmSample(Instant.ofEpochMilli(noon + 1_000), alarmSet = false, confirmed = true),
                AlarmSample(Instant.ofEpochMilli(noon + 2_000), alarmSet = true, confirmed = true),
            ),
            samples,
        )
    }

    @Test
    fun `a rating entered here beats the watch's of that day and leaves the read cursor`() = runTest {
        val zone = ZoneOffset.UTC
        val date = LocalDate.of(2026, 3, 5)
        val fromWatch = OpenLinkObservation(
            ObservationRepository.SLEEP_RATING,
            date.atTime(7, 0).toInstant(zone).toEpochMilli(),
            2.0,
            deviceId = "watch",
        )
        val repository = FakeObservationRepository()
        repository.store(listOf(fromWatch))
        val observations = SleepObservations(repository)

        observations.rate(date, 4)
        observations.rate(date, 5)

        assertThat(observations.ratingsByDate(date, date, zone)).containsExactly(date, 5)
        // Read after travelling: still the night it was entered for.
        assertThat(observations.ratingsByDate(date, date, ZoneId.of("Pacific/Auckland"))[date]).isEqualTo(5)
        assertThat(repository.cursor(ObservationRepository.SLEEP_RATING)).isEqualTo(fromWatch.atMillis)
        assertThat(repository.size).isEqualTo(2)
    }
}
