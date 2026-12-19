package tech.mmarca.openvitals.features.readiness

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test


class StressPatternsForSelectedDayTest {
    private val monday = LocalDate.of(2026, 12, 14)
    private val tuesday = monday.plusDays(1)
    private val ready = StressPatternsState.Ready(daysUsed = 12, rows = emptyList())

    @Test
    fun `patterns read for the selected day are shown`() {
        val state = DailyReadinessUiState(selectedDate = monday, stressPatterns = ready, stressPatternsDate = monday)
        assertEquals(ready, state.stressPatternsForSelectedDay())
    }

    @Test
    fun `patterns read for another day are not shown under the new day`() {
        val state = DailyReadinessUiState(selectedDate = tuesday, stressPatterns = ready, stressPatternsDate = monday)
        assertEquals(StressPatternsState.Loading, state.stressPatternsForSelectedDay())
    }

    @Test
    fun `patterns never read for any day stay loading`() {
        val state = DailyReadinessUiState(selectedDate = monday, stressPatterns = ready, stressPatternsDate = null)
        assertEquals(StressPatternsState.Loading, state.stressPatternsForSelectedDay())
    }
}
