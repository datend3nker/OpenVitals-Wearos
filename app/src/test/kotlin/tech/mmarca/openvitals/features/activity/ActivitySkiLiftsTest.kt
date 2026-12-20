package tech.mmarca.openvitals.features.activity

import androidx.health.connect.client.records.ExerciseSessionRecord
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.openlink.OpenLinkObservation
import tech.mmarca.openvitals.data.repository.FakeObservationRepository
import tech.mmarca.openvitals.data.repository.contract.ObservationRepository

class ActivitySkiLiftsTest {
    private val start = Instant.ofEpochMilli(1_700_000_040_000L) // on a minute boundary
    private val end = start.plusSeconds(60L * 40)
    private val ski = ExerciseSessionRecord.EXERCISE_TYPE_SKIING

    private fun minute(i: Int) = start.toEpochMilli() + i * 60_000L

    private fun ascent(i: Int, metres: Double) =
        OpenLinkObservation(ObservationRepository.ASCENT_MINUTE, minute(i), metres, 60_000L, "w1")

    private fun steps(i: Int, count: Double) =
        OpenLinkObservation(ObservationRepository.STEPS_MINUTE, minute(i), count, 60_000L, "w1")

    @Test
    fun `a workout other than skiing has no card`() = runTest {
        val repo = FakeObservationRepository()
        val result = loadActivitySkiLifts(repo, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, "tech.mmarca.openwatch", start, end)
        assertNull(result)
    }

    @Test
    fun `a cross-country workout has no lifts card`() = runTest {
        val result = loadActivitySkiLifts(FakeObservationRepository(), ski, "tech.mmarca.openwatch", start, end, "Cross-country skiing, classic")
        assertNull(result)
    }

    @Test
    fun `a ski workout of OpenWatch without minutes shows the empty state`() = runTest {
        val result = loadActivitySkiLifts(FakeObservationRepository(), ski, "tech.mmarca.openwatch", start, end)
        assertNotNull(result)
        assertNull(result!!.summary)
    }

    @Test
    fun `a ski workout of another app without minutes has no card`() = runTest {
        assertNull(loadActivitySkiLifts(FakeObservationRepository(), ski, "com.example.other", start, end))
    }

    @Test
    fun `climbing minutes without steps read as one lift`() = runTest {
        val repo = FakeObservationRepository()
        repo.store((5..12).map { ascent(it, 25.0) } + (5..12).map { steps(it, 0.0) })

        val summary = loadActivitySkiLifts(repo, ski, "tech.mmarca.openwatch", start, end)!!.summary!!

        assertEquals(1, summary.liftCount)
        assertTrue(summary.liftClimbMetres > 150.0)
        assertNull(summary.runDropMetres)
    }

    @Test
    fun `minutes outside the workout are not read`() = runTest {
        val repo = FakeObservationRepository()
        repo.store((100..110).map { ascent(it, 25.0) })

        val result = loadActivitySkiLifts(repo, ski, "tech.mmarca.openwatch", start, end)

        assertNull(result!!.summary)
    }
}
