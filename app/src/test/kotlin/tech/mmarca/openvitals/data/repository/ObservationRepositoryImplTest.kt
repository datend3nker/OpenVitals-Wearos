package tech.mmarca.openvitals.data.repository

import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tech.mmarca.openlink.OpenLinkObservation
import tech.mmarca.openvitals.data.local.openOpenVitalsTestDatabase
import tech.mmarca.openvitals.data.repository.contract.ObservationRepository

class ObservationRepositoryImplTest {
    private val db = openOpenVitalsTestDatabase()
    private val repository = ObservationRepositoryImpl(db.observationDao())

    @After
    fun close() = db.close()

    private fun rating(at: Long, value: Double, device: String? = "w1") =
        OpenLinkObservation("sleep.rating", at, value, deviceId = device)

    @Test
    fun `reading the same observation twice keeps it once`() = runTest {
        repository.store(listOf(rating(1_000, 4.0)))
        repository.store(listOf(rating(1_000, 4.0), rating(2_000, 3.0)))

        val kept = repository.between("sleep.rating", Instant.ofEpochMilli(0), Instant.ofEpochMilli(10_000))
        assertEquals(listOf(1_000L, 2_000L), kept.map { it.at.toEpochMilli() })
    }

    @Test
    fun `the same time from another device is another row`() = runTest {
        repository.store(listOf(rating(1_000, 4.0, "w1"), rating(1_000, 2.0, "w2")))

        val kept = repository.between("sleep.rating", Instant.ofEpochMilli(0), Instant.ofEpochMilli(10_000))
        assertEquals(2, kept.size)
    }

    @Test
    fun `a key this app does not know is not kept`() = runTest {
        repository.store(listOf(OpenLinkObservation("stress.window", 1_000, 50.0)))

        assertNull(repository.cursor("stress.window"))
    }

    @Test
    fun `the cursor is the newest time of the key`() = runTest {
        assertNull(repository.cursor("sleep.rating"))
        repository.store(listOf(rating(1_000, 4.0), rating(5_000, 5.0), OpenLinkObservation("sleep.alarm_set", 9_000, 1.0)))

        assertEquals(5_000L, repository.cursor("sleep.rating"))
        assertEquals(9_000L, repository.cursor("sleep.alarm_set"))
    }

    @Test
    fun `between is half open and oldest first`() = runTest {
        repository.store(listOf(rating(3_000, 3.0), rating(1_000, 1.0), rating(2_000, 2.0)))

        val kept = repository.between("sleep.rating", Instant.ofEpochMilli(1_000), Instant.ofEpochMilli(3_000))
        assertEquals(listOf(1.0, 2.0), kept.map { it.value })
    }

    @Test
    fun `rows of the same time come back ordered by device id`() = runTest {
        repository.store(listOf(rating(1_000, 2.0, "w2"), rating(1_000, 4.0, "w1")))

        val kept = repository.between("sleep.rating", Instant.ofEpochMilli(0), Instant.ofEpochMilli(10_000))
        assertEquals(listOf("w1", "w2"), kept.map { it.deviceId })
    }
}
