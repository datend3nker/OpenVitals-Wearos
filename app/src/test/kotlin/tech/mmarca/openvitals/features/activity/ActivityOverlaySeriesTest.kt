package tech.mmarca.openvitals.features.activity

import androidx.health.connect.client.records.ExerciseSessionRecord
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SpeedSample
import tech.mmarca.openvitals.ui.components.SessionPause

class ActivityOverlaySeriesTest {

    private val t0 = Instant.parse("2026-01-01T10:00:00Z")
    private fun at(s: Long) = t0.plusSeconds(s)

    private fun data(id: OverlaySeriesId, vararg values: Pair<Long, Double>) =
        OverlayData(id, values.map { OverlayPoint(at(it.first), it.second) })

    @Test
    fun runDefaultsToHeartRateSpeedAndElevationWhereTheyExist() {
        val all = setOf(OverlaySeriesId.HEART_RATE, OverlaySeriesId.SPEED, OverlaySeriesId.ELEVATION, OverlaySeriesId.POWER)
        assertEquals(
            setOf(OverlaySeriesId.HEART_RATE, OverlaySeriesId.SPEED, OverlaySeriesId.ELEVATION),
            defaultOverlaySelection(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, all),
        )
        assertEquals(
            setOf(OverlaySeriesId.HEART_RATE),
            defaultOverlaySelection(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, setOf(OverlaySeriesId.HEART_RATE, OverlaySeriesId.POWER)),
        )
    }

    @Test
    fun trainerRideDefaultsToPowerAndCadence() {
        val all = setOf(OverlaySeriesId.HEART_RATE, OverlaySeriesId.POWER, OverlaySeriesId.CADENCE_CYCLING, OverlaySeriesId.SPEED)
        assertEquals(
            setOf(OverlaySeriesId.HEART_RATE, OverlaySeriesId.POWER, OverlaySeriesId.CADENCE_CYCLING),
            defaultOverlaySelection(ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY, all),
        )
    }

    @Test
    fun anythingElseFallsBackToTheFirstTwoSeries() {
        assertEquals(
            setOf(OverlaySeriesId.CADENCE_STEPS, OverlaySeriesId.POWER),
            defaultOverlaySelection(ExerciseSessionRecord.EXERCISE_TYPE_YOGA, setOf(OverlaySeriesId.POWER, OverlaySeriesId.CADENCE_STEPS)),
        )
        assertEquals(emptySet<OverlaySeriesId>(), defaultOverlaySelection(ExerciseSessionRecord.EXERCISE_TYPE_YOGA, emptySet()))
    }

    @Test
    fun savedSelectionIsKeptWhereAvailableAndEmptyStaysEmpty() {
        val available = setOf(OverlaySeriesId.HEART_RATE, OverlaySeriesId.POWER)
        assertEquals(setOf(OverlaySeriesId.POWER), resolveOverlaySelection(setOf("power", "speed"), 1, available))
        assertEquals(emptySet<OverlaySeriesId>(), resolveOverlaySelection(emptySet(), 1, available))
        assertEquals(
            setOf(OverlaySeriesId.HEART_RATE),
            resolveOverlaySelection(setOf("speed"), ExerciseSessionRecord.EXERCISE_TYPE_YOGA, available),
        )
        assertEquals(setOf(OverlaySeriesId.HEART_RATE), resolveOverlaySelection(null, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, available))
    }

    @Test
    fun normalisationSpansTheSeriesRange() {
        assertEquals(0f, normalizeOverlayValue(50.0, 50.0, 150.0), 0f)
        assertEquals(1f, normalizeOverlayValue(150.0, 50.0, 150.0), 0f)
        assertEquals(0.25f, normalizeOverlayValue(75.0, 50.0, 150.0), 0f)
        assertEquals(0.5f, normalizeOverlayValue(10.0, 10.0, 10.0), 0f)
    }

    @Test
    fun pausesAndLongMissesBreakTheLine() {
        val d = OverlayData(
            OverlaySeriesId.HEART_RATE,
            listOf(OverlayPoint(at(0), 100.0), OverlayPoint(at(10), 110.0), OverlayPoint(at(100), 120.0), OverlayPoint(at(110), 130.0)),
        )
        val plotted = overlayPlotPoints(d, listOf(SessionPause(at(40), at(60))), { it.epochSecond.toFloat() })
        assertEquals(listOf(false, false, true, false), plotted.map { it.gapBefore })
    }

    @Test
    fun readingsInsideAPauseAreDropped() {
        val hr = listOf(0L, 10L, 50L, 100L, 110L).map { HeartRateSample(at(it), 100 + it, "t") }
        val series = overlaySeriesOf(hr, emptyList(), emptyList(), emptyList(), emptyList(), emptyMap(), emptyList(), listOf(SessionPause(at(40), at(60))))
        assertEquals(4, series.single().points.size)
    }

    @Test
    fun seriesWithOneReadingIsNotOffered() {
        val series = overlaySeriesOf(
            listOf(HeartRateSample(at(0), 100, "t")), listOf(SpeedSample(at(0), 3.0, "t")), emptyList(), emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(),
        )
        assertTrue(series.isEmpty())
    }

    @Test
    fun decimationKeepsPeaksEndsAndOrderAndTheBudget() {
        val points = (0 until 50_000).map { OverlayPlotPoint(it / 50_000f, if (it == 12_345) 999.0 else if (it == 40_000) -5.0 else (it % 7).toDouble()) }
        val out = decimateOverlayPoints(points, 800)
        assertTrue("size ${out.size}", out.size <= 900)
        assertEquals(points.first(), out.first())
        assertEquals(points.last(), out.last())
        assertTrue(out.any { it.value == 999.0 })
        assertTrue(out.any { it.value == -5.0 })
        assertEquals(out.sortedBy { it.x }, out)
    }

    @Test
    fun decimationKeepsGapsApart() {
        val points = (0 until 5_000).map { OverlayPlotPoint(it / 5_000f, it.toDouble(), gapBefore = it == 2_500) }
        val out = decimateOverlayPoints(points, 200)
        assertEquals(1, out.count { it.gapBefore })
    }

    @Test
    fun shortSeriesAreLeftAlone() {
        val points = (0 until 10).map { OverlayPlotPoint(it / 10f, it.toDouble()) }
        assertEquals(points, decimateOverlayPoints(points, 800))
    }

    @Test
    fun nearestPointFindsTheCloserReadingAndNothingInAGap() {
        val points = listOf(
            OverlayPlotPoint(0.1f, 1.0), OverlayPlotPoint(0.2f, 2.0),
            OverlayPlotPoint(0.8f, 3.0, gapBefore = true), OverlayPlotPoint(0.9f, 4.0),
        )
        assertEquals(1.0, nearestOverlayPoint(points, 0.12f)!!.value, 0.0)
        assertEquals(2.0, nearestOverlayPoint(points, 0.19f)!!.value, 0.0)
        assertEquals(2.0, nearestOverlayPoint(points, 0.205f)!!.value, 0.0)
        assertNull(nearestOverlayPoint(points, 0.5f))
        assertEquals(4.0, nearestOverlayPoint(points, 0.9f)!!.value, 0.0)
        assertNull(nearestOverlayPoint(emptyList(), 0.5f))
    }

    @Test
    fun distanceTrackIntegratesSpeed() {
        val track = OverlayDistanceTrack.of((0..10).map { SpeedSample(at(it * 10L), 5.0, "t") })!!
        assertEquals(500.0, track.totalMeters, 0.5)
        assertEquals(250.0, track.metersAt(at(50)), 0.5)
        assertEquals(0.5f, track.fractionAt(at(50)), 0.01f)
    }

    @Test
    fun aSpotIsNoDistanceAxis() {
        assertNull(OverlayDistanceTrack.of(listOf(SpeedSample(at(0), 1.0, "t"), SpeedSample(at(10), 1.0, "t"))))
    }

    @Test
    fun pausedTimeAddsNoDistance() {
        val speed = (0..20).map { SpeedSample(at(it * 10L), 5.0, "t") }
        val track = OverlayDistanceTrack.of(speed, listOf(SessionPause(at(50), at(80))))!!
        assertEquals(850.0, track.totalMeters, 1.0)
    }
}
