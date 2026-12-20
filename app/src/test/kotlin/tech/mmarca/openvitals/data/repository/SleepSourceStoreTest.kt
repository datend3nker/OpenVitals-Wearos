package tech.mmarca.openvitals.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test
import tech.mmarca.openvitals.domain.preferences.SleepSourcePreferences
import tech.mmarca.openvitals.domain.preferences.preferredSleepSources
import tech.mmarca.openvitals.util.FakeSharedPreferences

class SleepSourceStoreTest {

    private val prefs = FakeSharedPreferences()

    @Test
    fun `nothing stored reads as OpenWatch`() {
        assertEquals(SleepSourcePreferences.OPENWATCH, SleepSourceStore(prefs).preferredSleepSource)
    }

    @Test
    fun `a choice survives a restart and reaches the flow`() {
        val store = SleepSourceStore(prefs)

        store.preferredSleepSource = "com.sec.android.app.shealth"

        assertEquals("com.sec.android.app.shealth", store.preferredSleepSourceFlow.value)
        assertEquals("com.sec.android.app.shealth", SleepSourceStore(prefs).preferredSleepSource)

        store.preferredSleepSource = SleepSourcePreferences.AUTOMATIC
        assertEquals(SleepSourcePreferences.AUTOMATIC, SleepSourceStore(prefs).preferredSleepSource)
    }

    @Test
    fun `OpenWatch names every build of it, automatic names none, a package names itself`() {
        val seen = listOf("tech.mmarca.openwatch", "tech.mmarca.openwatch.ci", "com.sec.android.app.shealth")

        assertEquals(setOf("tech.mmarca.openwatch", "tech.mmarca.openwatch.ci"), preferredSleepSources(SleepSourcePreferences.OPENWATCH, seen))
        assertEquals(emptySet<String>(), preferredSleepSources(SleepSourcePreferences.AUTOMATIC, seen))
        assertEquals(setOf("com.sec.android.app.shealth"), preferredSleepSources("com.sec.android.app.shealth", seen))
        assertEquals(emptySet<String>(), preferredSleepSources(SleepSourcePreferences.OPENWATCH, listOf("com.sec.android.app.shealth")))
    }

    @Test
    fun `a night's own source is kept for that night only and reset by null`() {
        val today = java.time.LocalDate.parse("2026-12-20")
        val store = SleepSourceStore(prefs) { today }
        val night = today.minusDays(3)

        store.setNightSource(night, "com.sec.android.app.shealth")

        assertEquals("com.sec.android.app.shealth", SleepSourceStore(prefs) { today }.nightSource(night))
        assertEquals(null, store.nightSource(night.plusDays(1)))
        assertEquals(SleepSourcePreferences.OPENWATCH, store.preferredSleepSource)

        store.setNightSource(night, null)
        assertEquals(null, store.nightSource(night))
    }

    @Test
    fun `choices older than a year are dropped when the next one is saved`() {
        val today = java.time.LocalDate.parse("2026-12-20")
        val store = SleepSourceStore(prefs) { today }
        val old = today.minusDays(400)
        prefs.edit().putString("preferred_sleep_source_nights", "$old=a;${today.minusDays(5)}=b").apply()

        store.setNightSource(today.minusDays(1), "c")

        assertEquals(null, store.nightSource(old))
        assertEquals("b", store.nightSource(today.minusDays(5)))
        assertEquals("c", store.nightSource(today.minusDays(1)))
    }

    @Test
    fun `the choice resolves per night against the sources seen`() {
        val today = java.time.LocalDate.parse("2026-12-20")
        val store = SleepSourceStore(prefs) { today }
        val zone = java.time.ZoneOffset.UTC
        val night = today.minusDays(2)
        store.setNightSource(night, "phone")
        val choice = tech.mmarca.openvitals.domain.preferences.SleepSourceChoice(store.preferredSleepSource, store.choice().nights, zone)
        val seen = listOf("phone", "tech.mmarca.openwatch")

        assertEquals(setOf("phone"), choice.sourcesAt(night.atTime(7, 0).toInstant(zone), seen))
        assertEquals(setOf("tech.mmarca.openwatch"), choice.sourcesAt(today.atTime(7, 0).toInstant(zone), seen))
    }
}
