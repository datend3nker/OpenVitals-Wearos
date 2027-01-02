package tech.mmarca.openvitals.openwatch

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenWatchSharedDayFiguresTest {

    private val clock = Clock.fixed(Instant.parse("2027-01-02T12:00:00Z"), ZoneOffset.UTC)
    private val today = LocalDate.of(2027, 1, 2)

    @Test
    fun `four weeks of loads are offered, rounded`() = runTest {
        var asked: Pair<LocalDate, LocalDate>? = null
        val offer = OpenWatchSharedDayFigures({ from, to -> asked = from to to; mapOf(today to 41.6) }, clock).offer()
        assertEquals(today.minusDays(27) to today, asked)
        assertEquals(listOf(42), offer?.days?.map { it.cardioLoad })
    }

    @Test
    fun `a read that fails offers nothing`() = runTest {
        assertNull(OpenWatchSharedDayFigures({ _, _ -> error("refused") }, clock).offer())
        assertNull(OpenWatchSharedDayFigures({ _, _ -> null }, clock).offer())
    }
}
