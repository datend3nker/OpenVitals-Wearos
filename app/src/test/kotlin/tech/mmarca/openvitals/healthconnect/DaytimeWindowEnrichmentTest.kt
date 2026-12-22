package tech.mmarca.openvitals.healthconnect

import java.time.Instant
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.HrvSample

class DaytimeWindowEnrichmentTest {
    private val t0 = Instant.parse("2026-06-10T10:00:00Z")
    private val window = HrvSample(t0, 30.0, "watch")

    private fun hr(offsetSeconds: Long, bpm: Long) = HeartRateSample(t0.plusSeconds(offsetSeconds), bpm, "watch")

    @Test fun `mean NN is 60000 over the mean heart rate inside the window`() {
        val out = enrichDaytimeWindows(listOf(window), listOf(hr(5, 40), hr(30, 60), hr(50, 80), hr(120, 100)), emptyList())
        // mean rate 60, not the mean of 1500/1000/750 ms intervals (1083)
        assertEquals(1000.0, out.single().meanNnMs ?: 0.0, 0.001)
        assertFalse(out.single().moving)
    }

    @Test fun `a window without a heart rate sample gets no mean NN`() {
        val out = enrichDaytimeWindows(listOf(window), listOf(hr(-10, 60), hr(90, 60)), emptyList())
        assertNull(out.single().meanNnMs)
    }

    @Test fun `a steps record overlapping the window marks it moving`() {
        val moving = StepSpan(t0.minusSeconds(30), t0.plusSeconds(20), 12)
        assertTrue(enrichDaytimeWindows(listOf(window), listOf(hr(5, 60)), listOf(moving)).single().moving)
    }

    @Test fun `steps outside the window or a zero count leave it at rest`() {
        val before = StepSpan(t0.minusSeconds(120), t0.minusSeconds(1), 30)
        val zero = StepSpan(t0, t0.plusSeconds(60), 0)
        assertFalse(enrichDaytimeWindows(listOf(window), listOf(hr(5, 60)), listOf(before, zero)).single().moving)
    }
}
