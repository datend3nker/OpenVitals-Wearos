package tech.mmarca.openvitals.features.activity

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.insights.CardioLoadConfidence
import tech.mmarca.healthcalculations.insights.CardioLoadEstimate
import tech.mmarca.healthcalculations.insights.MaximumRecoveryHours
import tech.mmarca.healthcalculations.insights.MinimumRecoveryHours
import tech.mmarca.healthcalculations.insights.TrainingLoadVerdict
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample

class TrainingLoadWeekTest {
    private val end = LocalDate.of(2026, 12, 18)
    private val zone = ZoneOffset.UTC
    private val inputs = RecoveryInputs(restingBpm = 55, maxBpm = 190, sex = null)

    private fun day(offset: Long, score: Int?) = ActivityOverviewDay(
        date = end.minusDays(offset),
        cardioLoadScore = if (score == null) {
            CardioLoadEstimate.NoData
        } else {
            CardioLoadEstimate(score = score, confidence = CardioLoadConfidence.HIGH)
        },
    )

    @Test
    fun `week mapper gives null on a thin history and a verdict on a full one`() {
        val thin = ActivityOverviewUiState(days = (0L until 10L).map { day(it, 50) }, selectedDate = end)
        assertNull(thin.trainingLoadWeek())

        val steady = ActivityOverviewUiState(days = (0L until 28L).map { day(it, 50) }, selectedDate = end)
        assertEquals(TrainingLoadVerdict.STEADY, steady.trainingLoadWeek()?.verdict)
    }

    @Test
    fun `days without a reading are no entries`() {
        val state = ActivityOverviewUiState(days = (0L until 28L).map { day(it, null) }, selectedDate = end)
        assertNull(state.trainingLoadWeek())
    }

    private fun session(id: String, daysAgo: Long, minutes: Long = 60) = ExerciseData(
        id = id,
        title = id,
        exerciseType = 56,
        startTime = end.minusDays(daysAgo).atTime(8, 0).toInstant(zone),
        endTime = end.minusDays(daysAgo).atTime(8, 0).plusMinutes(minutes).toInstant(zone),
        durationMs = minutes * 60_000,
        source = "test",
    )

    private fun samples(session: ExerciseData, bpm: Long): List<HeartRateSample> =
        generateSequence(session.startTime) { it.plusSeconds(60) }
            .takeWhile { it <= session.endTime }
            .map { HeartRateSample(it, bpm, "test") }
            .toList()

    @Test
    fun `a harder session than usual takes longer to recover from, within the bounds`() {
        val earlier = (1L..4L).map { session("e$it", it * 3) }
        val easyNow = session("easy", 0, minutes = 30)
        val hardNow = session("hard", 0, minutes = 90)
        val earlierSamples = earlier.flatMap { samples(it, 140) }
        val easy = estimateRecoveryTime(easyNow, earlier, earlierSamples + samples(easyNow, 120), inputs, null, zone)
        val hard = estimateRecoveryTime(hardNow, earlier, earlierSamples + samples(hardNow, 170), inputs, null, zone)
        assertNotNull(easy)
        assertNotNull(hard)
        assertTrue(hard!!.hours > easy!!.hours)
        listOf(easy, hard).forEach { assertTrue(it.hours in MinimumRecoveryHours.toInt()..MaximumRecoveryHours.toInt()) }
        assertEquals(4, hard.earlierSessions)
    }

    @Test
    fun `an elevated resting heart rate lengthens the time`() {
        val earlier = (1L..4L).map { session("e$it", it * 3) }
        val now = session("now", 0)
        val all = earlier.flatMap { samples(it, 140) } + samples(now, 150)
        val base = estimateRecoveryTime(now, earlier, all, inputs, null, zone)!!
        val raised = estimateRecoveryTime(now, earlier, all, inputs.copy(restingDeltaPercent = 10.0), null, zone)!!
        assertTrue(raised.hours > base.hours)
    }

    @Test
    fun `fewer than three earlier sessions or no heart rate gives no estimate`() {
        val earlier = (1L..2L).map { session("e$it", it * 3) }
        val now = session("now", 0)
        val all = earlier.flatMap { samples(it, 140) } + samples(now, 150)
        assertNull(estimateRecoveryTime(now, earlier, all, inputs, null, zone))
        val more = (1L..4L).map { session("e$it", it * 3) }
        assertNull(estimateRecoveryTime(now, more, emptyList<HeartRateSample>(), inputs, null, zone))
    }

    @Test
    fun `a later session is not counted among the earlier ones`() {
        val now = session("now", 3)
        val later = (0L..2L).map { session("l$it", it) }
        val all = later.flatMap { samples(it, 140) } + samples(now, 150)
        assertNull(estimateRecoveryTime(now, later, all, inputs, null, zone))
    }
}
