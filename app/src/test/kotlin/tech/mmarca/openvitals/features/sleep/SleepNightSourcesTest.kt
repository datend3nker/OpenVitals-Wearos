package tech.mmarca.openvitals.features.sleep

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import org.junit.Test
import tech.mmarca.healthcalculations.model.SleepData

/** The badge of a merged night names every source of the night's sessions (synthetic sessions). */
class SleepNightSourcesTest {
    private fun session(id: String, source: String, start: String, end: String) = SleepData(
        id = id,
        startTime = Instant.parse(start),
        endTime = Instant.parse(end),
        durationMs = Instant.parse(end).toEpochMilli() - Instant.parse(start).toEpochMilli(),
        source = source,
    )

    @Test
    fun `a night of one source gives that source`() {
        val a = session("a", "app.one", "2026-10-01T22:00:00Z", "2026-10-02T02:00:00Z")
        val b = session("b", "app.one", "2026-10-02T02:10:00Z", "2026-10-02T06:00:00Z")
        assertThat(sleepNightSources(listOf(a, b))).containsExactly("app.one")
    }

    @Test
    fun `a night of two sources gives both, earliest first, each once`() {
        val first = session("a", "app.watch", "2026-10-01T22:00:00Z", "2026-10-02T02:00:00Z")
        val second = session("b", "app.phone", "2026-10-02T02:10:00Z", "2026-10-02T06:00:00Z")
        val third = session("c", "app.watch", "2026-10-02T06:05:00Z", "2026-10-02T06:30:00Z")
        assertThat(sleepNightSources(listOf(third, second, first))).containsExactly("app.watch", "app.phone").inOrder()
    }

    @Test
    fun `a nap of another source is not a source of the night`() {
        val night = session("a", "app.watch", "2026-10-01T22:00:00Z", "2026-10-02T06:00:00Z")
        val nap = session("n", "app.phone", "2026-10-02T13:00:00Z", "2026-10-02T13:30:00Z")
        assertThat(sleepNightSources(listOf(night, nap))).containsExactly("app.watch")
    }

    @Test
    fun `no sessions give no source`() {
        assertThat(sleepNightSources(emptyList())).isEmpty()
    }
}
