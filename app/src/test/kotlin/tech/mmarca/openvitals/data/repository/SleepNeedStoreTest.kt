package tech.mmarca.openvitals.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tech.mmarca.openvitals.data.repository.contract.SleepNeedPreferences
import tech.mmarca.openvitals.util.FakeSharedPreferences

class SleepNeedStoreTest {

    private val prefs = FakeSharedPreferences()

    @Test
    fun `nothing stored reads as unset`() {
        val store = SleepNeedStore(prefs)

        assertNull(store.sleepNeedMinutes)
        assertNull(store.sleepNeedMinutesFlow.value)
    }

    @Test
    fun `a stated need survives a restart, reaches the flow and clears`() {
        val store = SleepNeedStore(prefs)

        store.sleepNeedMinutes = 8 * 60 + 15

        assertEquals(8 * 60 + 15, store.sleepNeedMinutesFlow.value)
        assertEquals(8 * 60 + 15, SleepNeedStore(prefs).sleepNeedMinutes)

        store.sleepNeedMinutes = null
        assertNull(SleepNeedStore(prefs).sleepNeedMinutes)
    }

    @Test
    fun `a need outside the bounds is clamped on write and on read`() {
        val store = SleepNeedStore(prefs)

        store.sleepNeedMinutes = 20 * 60
        assertEquals(SleepNeedPreferences.MAX_MINUTES, store.sleepNeedMinutes)

        prefs.edit().putInt("sleep_need_minutes", 60).apply()
        assertEquals(SleepNeedPreferences.MIN_MINUTES, SleepNeedStore(prefs).sleepNeedMinutes)
    }
}
