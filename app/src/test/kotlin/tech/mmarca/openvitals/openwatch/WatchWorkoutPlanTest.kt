package tech.mmarca.openvitals.openwatch

import org.junit.Assert.assertEquals
import org.junit.Test
import tech.mmarca.openlink.OpenLinkRecordingRequest
import tech.mmarca.openvitals.openwatch.WatchWorkoutPlan.Parsed

class WatchWorkoutPlanTest {
    private fun goal(text: String) = (WatchWorkoutPlan.parse(text) as Parsed.Plan).goal

    @Test
    fun `the plan of 2 easy, 2 blocks at 4 xx with 2 easy between, and 2 to cool down`() {
        val expected = "steps:d2000:d3000p240-299:d2000:d3000p240-299:d2000"
        assertEquals(expected, goal("2km, 3km@4:xx, 2km, 3km@4:xx, 2km"))
        assertEquals(expected, goal("2km, 2x(3km@4:xx, 2km)"))
        assertEquals(expected, goal("2 km\n3 km @ 4:xx\n2 km\n3 km @ 4:xx\n2 km"))
    }

    @Test
    fun `a step is a distance or a time, with a range, an exact pace or a minute`() {
        assertEquals("steps:t600:d500:t90", goal("10min; 500m; 90s"))
        assertEquals("steps:d1500", goal("1.5km"))
        assertEquals("steps:d400p270-285", goal("400m@4:30-4:45"))
        assertEquals("steps:d400p270-285", goal("400m@4:45-4:30"))
        assertEquals("steps:d1000p260-280", goal("1km@4:30"))
    }

    @Test
    fun `nothing typed is empty, and what the watch could not follow is invalid`() {
        assertEquals(Parsed.Empty, WatchWorkoutPlan.parse("  \n "))
        val tooMany = List(21) { "1km" }.joinToString(",")
        for (text in listOf("2", "2 miles", "km", "2km@", "2km@4", "2km@4:60", "2km@0:30", "2km@4:xx-5:00", "0km", "2kmx", "2x()", "2x(1km", "(1km)", tooMany, "3x(7x(1km))")) {
            assertEquals(text, Parsed.Invalid, WatchWorkoutPlan.parse(text))
        }
    }

    @Test
    fun `every plan has the shape OpenLink carries`() {
        for (text in listOf("2km, 2x(3km@4:xx, 2km)", "10min", "20x(1min, 1min)", "999km")) {
            val parsed = WatchWorkoutPlan.parse(text)
            if (parsed is Parsed.Plan) assertEquals(text, true, OpenLinkRecordingRequest.isGoal(parsed.goal))
        }
    }
}
