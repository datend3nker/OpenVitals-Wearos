package tech.mmarca.openvitals.features.workoutplans

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt
import tech.mmarca.openvitals.domain.model.PlannedExercisePerformanceTarget

/** What a distance step and its pace are typed as and stored as: kilometres and `m:ss` per km in the form, metres and m/s in the plan. */
internal object WorkoutPlanRunSteps {

    const val MIN_METRES = 100L
    const val MAX_METRES = 999_000L

    /** The pace the form takes, per km: 1:40 to 16:39, three digits of seconds, which the watch's plan takes too. */
    const val MIN_PACE_SECONDS = 100
    const val MAX_PACE_SECONDS = 999

    /** Metres of "2", "2.5" or "2,5" km; null for text that is not a distance of a whole number of metres within range. */
    fun metresOf(kmText: String): Long? {
        val km = kmText.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
        val metres = km.multiply(BigDecimal(1000))
        if (metres.signum() <= 0 || metres.stripTrailingZeros().scale() > 0) return null
        return metres.toLong().takeIf { it in MIN_METRES..MAX_METRES }
    }

    /** "2", "2.5", "1.609": the kilometres of [metres], no trailing zeros. */
    fun kmText(metres: Long): String =
        BigDecimal(metres).divide(BigDecimal(1000), 3, RoundingMode.UNNECESSARY).stripTrailingZeros().toPlainString()

    /** Seconds of "4:15"; null for anything else or outside [MIN_PACE_SECONDS]..[MAX_PACE_SECONDS]. */
    fun paceSecondsOf(text: String): Int? {
        val parts = text.trim().split(':')
        if (parts.size != 2 || parts[1].length != 2) return null
        val minutes = parts[0].toIntOrNull() ?: return null
        val seconds = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return (minutes * 60 + seconds).takeIf { it in MIN_PACE_SECONDS..MAX_PACE_SECONDS }
    }

    fun paceText(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

    /** The pace range a step holds, fastest and slowest seconds per km; null when both fields are blank or either is not a pace, or they are the wrong way round. */
    fun paceRange(fastText: String, slowText: String): Pair<Int, Int>? {
        val fast = paceSecondsOf(fastText) ?: return null
        val slow = paceSecondsOf(slowText) ?: return null
        return (fast to slow).takeIf { fast <= slow }
    }

    /** The heart rate the form takes, whole beats a minute; the watch's plan takes the same. */
    const val MIN_BPM = 30
    const val MAX_BPM = 250

    /** Lowest and highest bpm of two whole numbers; null for anything else, out of range or the wrong way round. */
    fun heartRange(lowText: String, highText: String): Pair<Int, Int>? {
        val low = lowText.trim().toIntOrNull() ?: return null
        val high = highText.trim().toIntOrNull() ?: return null
        return (low to high).takeIf { low >= MIN_BPM && high <= MAX_BPM && low <= high }
    }

    fun heartTarget(low: Int, high: Int) =
        PlannedExercisePerformanceTarget.HeartRate(minBpm = low.toDouble(), maxBpm = high.toDouble())

    /** The range of [heart] when its two ends are whole beats this builder holds; null otherwise. */
    fun heartOf(heart: PlannedExercisePerformanceTarget.HeartRate): Pair<Int, Int>? {
        val low = heart.minBpm.takeIf { it == Math.rint(it) }?.toInt() ?: return null
        val high = heart.maxBpm.takeIf { it == Math.rint(it) }?.toInt() ?: return null
        return (low to high).takeIf { low >= MIN_BPM && high <= MAX_BPM && low <= high }
    }

    /** Seconds a [metres] step takes at the pace range: the fast end first. */
    fun secondsFor(metres: Long, fast: Int, slow: Int): Pair<Long, Long> =
        (metres * fast / 1000) to (metres * slow / 1000)

    /** Metres a [seconds] step covers at the pace range: the slow end first, the shorter. */
    fun metresFor(seconds: Long, fast: Int, slow: Int): Pair<Long, Long> =
        (seconds * 1000 / slow) to (seconds * 1000 / fast)

    /** The speed target of a pace range: the slowest pace is the lowest speed. */
    fun speedTarget(fast: Int, slow: Int) =
        PlannedExercisePerformanceTarget.Speed(minMetersPerSecond = 1000.0 / slow, maxMetersPerSecond = 1000.0 / fast)

    /** Fastest and slowest seconds per km of [speed], or null for a speed outside what a pace field holds. */
    fun paceOf(speed: PlannedExercisePerformanceTarget.Speed): Pair<Int, Int>? {
        if (speed.minMetersPerSecond <= 0.0 || speed.maxMetersPerSecond <= 0.0) return null
        val fast = (1000.0 / speed.maxMetersPerSecond).roundToInt()
        val slow = (1000.0 / speed.minMetersPerSecond).roundToInt()
        val range = MIN_PACE_SECONDS..MAX_PACE_SECONDS
        return (fast to slow).takeIf { fast in range && slow in range && fast <= slow }
    }
}
