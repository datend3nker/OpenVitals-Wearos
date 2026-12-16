package tech.mmarca.openvitals.features.medical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EcgDrawPointsTest {
    @Test
    fun `a peak inside a stretch of samples is drawn`() {
        val samples = ShortArray(64) { if (it == 4) 1_200 else 0 }

        val points = ecgDrawPoints(samples, bucket = 8)

        assertTrue("the peak's sample is a point", 4 in points)
    }

    @Test
    fun `the lowest and the highest come in the order they happened`() {
        val samples = shortArrayOf(0, 500, -300, 0)

        assertEquals(listOf(1, 2), ecgDrawPoints(samples, bucket = 4))
    }

    @Test
    fun `a constant trace stays constant and a missing stretch is a gap`() {
        val flat = ShortArray(16) { 7 }
        assertTrue(ecgDrawPoints(flat, bucket = 4).all { flat[it] == 7.toShort() })

        val gap = ShortArray(12) { if (it in 4..7) Short.MIN_VALUE else 5 }
        assertEquals(listOf(0, ECG_GAP, 8), ecgDrawPoints(gap, bucket = 4))
    }
}
