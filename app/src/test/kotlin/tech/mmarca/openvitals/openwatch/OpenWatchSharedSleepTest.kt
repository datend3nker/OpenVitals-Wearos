package tech.mmarca.openvitals.openwatch

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.SleepStage
import tech.mmarca.healthcalculations.preferences.SleepWindow

class OpenWatchSharedSleepTest {

    private val zone = ZoneOffset.UTC
    private val window = SleepWindow.Default
    private val today = LocalDate.of(2026, 12, 20)
    private val clock = Clock.fixed(today.atTime(12, 0).toInstant(ZoneOffset.UTC), zone as ZoneId)

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): Instant = date.atTime(hour, minute).toInstant(ZoneOffset.UTC)

    private fun session(id: String, start: Instant, end: Instant, stages: List<SleepStage> = emptyList()) = SleepData(
        id = id, startTime = start, endTime = end, durationMs = end.toEpochMilli() - start.toEpochMilli(),
        source = "tech.mmarca.openwatch", stages = stages,
    )

    private val night = today.minusDays(1).let { evening ->
        val start = at(evening, 22, 30)
        val end = at(today, 6, 30)
        session(
            "n", start, end,
            listOf(
                SleepStage(start, at(evening, 23, 30), SleepStage.STAGE_LIGHT),
                SleepStage(at(evening, 23, 30), at(today, 1, 30), SleepStage.STAGE_DEEP),
                SleepStage(at(today, 1, 30), at(today, 2, 30), SleepStage.STAGE_AWAKE),
                SleepStage(at(today, 2, 30), at(today, 5, 30), SleepStage.STAGE_REM),
                SleepStage(at(today, 5, 30), end, SleepStage.STAGE_LIGHT),
            ),
        )
    }

    @Test
    fun `the resolved night of its wake-up date goes with its stage minutes and bed times`() {
        val nights = OpenWatchSharedSleep.nights(listOf(night), today.minusDays(2), today, window, zone).nights

        val shared = nights.single()
        assertEquals(today.toEpochDay(), shared.epochDay)
        assertEquals(420, shared.asleepMinutes)
        assertEquals(60, shared.awakeMinutes)
        assertEquals(180, shared.remMinutes)
        assertEquals(120, shared.deepMinutes)
        assertEquals(120, shared.lightMinutes)
        assertEquals(480, shared.inBedMinutes)
        assertEquals(22 * 60 + 30, shared.bedStartMinute)
        assertEquals(6 * 60 + 30, shared.bedEndMinute)
    }

    @Test
    fun `a night without stages shares no stage minutes`() {
        val unstaged = night.copy(stages = emptyList())
        val shared = OpenWatchSharedSleep.nights(listOf(unstaged), today, today, window, zone).nights.single()

        assertEquals(480, shared.asleepMinutes)
        assertNull(shared.awakeMinutes)
        assertNull(shared.remMinutes)
        assertNull(shared.deepMinutes)
        assertNull(shared.lightMinutes)
    }

    @Test
    fun `no session means no nights`() {
        assertEquals(emptyList<Any>(), OpenWatchSharedSleep.nights(emptyList(), today.minusDays(13), today, window, zone).nights)
    }

    @Test
    fun `offer reads the last 14 days and is null when Health Connect cannot be read`() = runBlocking {
        var asked: Pair<LocalDate, LocalDate>? = null
        val ok = OpenWatchSharedSleep({ from, to, _ -> asked = from to to; listOf(night) }, { window }, clock)
        assertEquals(1, ok.offer()?.nights?.size)
        assertEquals(today.minusDays(13) to today, asked)

        assertNull(OpenWatchSharedSleep({ _, _, _ -> null }, { window }, clock).offer())
        assertNull(OpenWatchSharedSleep({ _, _, _ -> error("boom") }, { window }, clock).offer())
    }
}
