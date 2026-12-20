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
}
