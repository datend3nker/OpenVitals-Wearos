package tech.mmarca.openvitals.openwatch

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import tech.mmarca.openlink.OpenLinkObservation
import tech.mmarca.openvitals.data.repository.FakeObservationRepository

class ObservationReaderTest {
    private fun obs(key: String, at: Long, value: Double = 1.0) = OpenLinkObservation(key, at, value, deviceId = "w1")

    @Test
    fun `without the capability the host offers no key and nothing is read`() = runTest {
        val repo = FakeObservationRepository()
        var calls = 0

        val read = ObservationReader(repo).read(emptyList()) { _, _ -> calls++; emptyList() }

        assertEquals(0, read)
        assertEquals(0, calls)
    }

    @Test
    fun `only keys it knows are asked for`() = runTest {
        val asked = mutableListOf<String>()

        ObservationReader(FakeObservationRepository()).read(listOf("stress.window", "sleep.rating", "sleep.alarm_set")) { key, _ ->
            asked += key
            emptyList()
        }

        assertEquals(listOf("sleep.rating", "sleep.alarm_set"), asked)
    }

    @Test
    fun `a first read starts at zero and the next from the newest time kept`() = runTest {
        val repo = FakeObservationRepository()
        val sinces = mutableListOf<Long>()
        val reader = ObservationReader(repo)

        reader.read(listOf("sleep.rating")) { _, since -> sinces += since; listOf(obs("sleep.rating", 1_000), obs("sleep.rating", 2_000)) }
        // The host answers the last time again; it is kept once.
        reader.read(listOf("sleep.rating")) { _, since -> sinces += since; listOf(obs("sleep.rating", 2_000), obs("sleep.rating", 3_000)) }

        assertEquals(listOf(0L, 1_999L), sinces)
        assertEquals(3, repo.size)
    }

    @Test
    fun `the ski minute series are asked for with their own cursors`() = runTest {
        val repo = FakeObservationRepository()
        repo.store(listOf(obs("ascent.minute", 120_000L)))
        val asked = mutableListOf<Pair<String, Long>>()

        ObservationReader(repo).read(listOf("ascent.minute", "steps.minute")) { key, since ->
            asked += key to since
            emptyList()
        }

        assertEquals(listOf("ascent.minute" to 119_999L, "steps.minute" to 0L), asked)
    }
}
