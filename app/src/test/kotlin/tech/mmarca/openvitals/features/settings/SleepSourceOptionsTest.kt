package tech.mmarca.openvitals.features.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import tech.mmarca.openvitals.domain.preferences.SleepSourcePreferences

class SleepSourceOptionsTest {

    @Test
    fun `automatic and OpenWatch lead, then each other source once`() {
        val options = sleepSourceOptions(
            seen = listOf("com.sec.android.app.shealth", "tech.mmarca.openwatch.ci", "com.sec.android.app.shealth"),
            selected = SleepSourcePreferences.OPENWATCH,
        ) { "label:$it" }

        assertEquals(
            listOf(SleepSourcePreferences.AUTOMATIC, SleepSourcePreferences.OPENWATCH, "com.sec.android.app.shealth"),
            options.map { it.key },
        )
        assertEquals("label:com.sec.android.app.shealth", options.last().label)
    }

    @Test
    fun `a chosen app that wrote nothing lately stays in the list`() {
        val options = sleepSourceOptions(emptyList(), "com.example.sleep") { it }

        assertEquals("com.example.sleep", options.last().key)
    }
}
