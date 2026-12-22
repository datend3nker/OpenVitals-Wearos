package tech.mmarca.openvitals.features.activity

import androidx.health.connect.client.records.ExerciseSessionRecord
import java.time.Duration
import java.time.Instant
import tech.mmarca.healthcalculations.model.ActivityCadenceKind
import tech.mmarca.healthcalculations.model.ActivityCadenceSample
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SpeedSample
import tech.mmarca.openvitals.domain.model.PowerSample
import tech.mmarca.openvitals.ui.components.SessionPause

/**
 * What the one overlay chart of a workout can draw. [key] is what the preference keeps, so it never changes.
 */
internal enum class OverlaySeriesId(val key: String) {
    HEART_RATE("heart_rate"),
    SPEED("speed"),
    ELEVATION("elevation"),
    CADENCE_STEPS("cadence_steps"),
    CADENCE_CYCLING("cadence_cycling"),
    POWER("power"),
    CONTACT("dyn_contact"),
    FLIGHT("dyn_flight"),
    STEP_VARIABILITY("dyn_step_variability"),
    IMPACT("dyn_impact"),
    SWING("dyn_swing"),
    FOREARM("dyn_forearm"),
    IMPACT_BALANCE("dyn_impact_balance"),
    CONTACT_BALANCE("dyn_contact_balance"),
}

/** The run dynamics figure a series is, if it is one (the cadence of a run with dynamics is the dynamics' own). */
internal val OverlaySeriesId.dynamicsFigure: RunDynamicsFigure?
    get() = when (this) {
        OverlaySeriesId.CONTACT -> RunDynamicsFigure.CONTACT
        OverlaySeriesId.FLIGHT -> RunDynamicsFigure.FLIGHT
        OverlaySeriesId.STEP_VARIABILITY -> RunDynamicsFigure.STEP_VARIABILITY
        OverlaySeriesId.IMPACT -> RunDynamicsFigure.IMPACT
        OverlaySeriesId.SWING -> RunDynamicsFigure.SWING
        OverlaySeriesId.FOREARM -> RunDynamicsFigure.FOREARM
        OverlaySeriesId.IMPACT_BALANCE -> RunDynamicsFigure.IMPACT_BALANCE
        OverlaySeriesId.CONTACT_BALANCE -> RunDynamicsFigure.CONTACT_BALANCE
        else -> null
    }

/** One reading of a series, [value] in the series' SI unit (bpm, m/s, m, rpm, W). */
internal data class OverlayPoint(val time: Instant, val value: Double)

/** One series over the session: [points] sorted by time. A reading further than [gapAfter] from the last one breaks the line; null: never. */
internal data class OverlayData(
    val id: OverlaySeriesId,
    val points: List<OverlayPoint>,
    val gapAfter: Duration? = null,
) {
    val min: Double = points.minOf { it.value }
    val max: Double = points.maxOf { it.value }
}

/** A point as the chart plots it: [x] across the axis in `0..1`, the line broken before it when [gapBefore]. */
internal data class OverlayPlotPoint(val x: Float, val value: Double, val gapBefore: Boolean = false)

/** The minute-by-minute dynamics are one reading per minute: a miss of more than a minute and a half breaks the line. */
private val DynamicsMinuteGap: Duration = Duration.ofSeconds(90)

/** A series needs this many readings to be a line. */
internal const val MinOverlayPoints = 2

/** The series of a workout that have a line to draw, in the order the chips show them. */
@Suppress("LongParameterList")
internal fun overlaySeriesOf(
    heartRate: List<HeartRateSample>,
    speed: List<SpeedSample>,
    splitSpeed: List<ActivitySpeedTraceSample>,
    elevation: List<ActivityElevationSample>,
    cadence: List<ActivityCadenceSample>,
    dynamics: Map<RunDynamicsFigure, List<Pair<Instant, Double>>>,
    power: List<PowerSample>,
    pauses: List<SessionPause>,
): List<OverlayData> {
    fun series(id: OverlaySeriesId, readings: List<OverlayPoint>, gapAfter: Duration? = null): OverlayData? =
        readings.sortedBy { it.time }
            .filterNot { reading -> pauses.any { !reading.time.isBefore(it.start) && reading.time.isBefore(it.end) } }
            .takeIf { it.size >= MinOverlayPoints && it.all { p -> p.value.isFinite() } }
            ?.let { OverlayData(id, it, gapAfter) }

    val speedReadings = speed.map { OverlayPoint(it.time, it.metersPerSecond) }
        .ifEmpty { splitSpeed.map { OverlayPoint(it.time, it.metersPerSecond) } }
    fun dyn(figure: RunDynamicsFigure) = dynamics[figure].orEmpty().map { OverlayPoint(it.first, it.second) }
    val stepsReadings = dyn(RunDynamicsFigure.CADENCE)
    return listOfNotNull(
        series(OverlaySeriesId.HEART_RATE, heartRate.map { OverlayPoint(it.time, it.beatsPerMinute.toDouble()) }),
        series(OverlaySeriesId.SPEED, speedReadings),
        series(OverlaySeriesId.ELEVATION, elevation.map { OverlayPoint(it.time, it.meters) }),
        series(OverlaySeriesId.CADENCE_STEPS, stepsReadings, DynamicsMinuteGap)
            ?: series(OverlaySeriesId.CADENCE_STEPS, cadence.cadenceOf(ActivityCadenceKind.STEPS)),
        series(OverlaySeriesId.CADENCE_CYCLING, cadence.cadenceOf(ActivityCadenceKind.CYCLING)),
        series(OverlaySeriesId.POWER, power.map { OverlayPoint(it.time, it.watts) }),
    ) + OverlaySeriesId.entries.mapNotNull { id ->
        id.dynamicsFigure?.let { series(id, dyn(it), DynamicsMinuteGap) }
    }
}

private fun List<ActivityCadenceSample>.cadenceOf(kind: ActivityCadenceKind): List<OverlayPoint> =
    filter { it.kind == kind }.map { OverlayPoint(it.time, it.rate) }

/** Whether a session of [exerciseType] reads its speed as a pace (min/km), as a runner does. */
internal fun overlayPrefersPace(exerciseType: Int): Boolean =
    exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING ||
        exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL ||
        exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_WALKING ||
        exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_HIKING ||
        exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_SNOWSHOEING

private val DefaultOverlayOrder = listOf(OverlaySeriesId.HEART_RATE, OverlaySeriesId.SPEED, OverlaySeriesId.ELEVATION)

/** A bike with no route: what the trainer measures. */
private val TrainerOverlayOrder = listOf(OverlaySeriesId.HEART_RATE, OverlaySeriesId.POWER, OverlaySeriesId.CADENCE_CYCLING)

/**
 * What the chart shows before the user has chosen for this kind of workout: heart rate with the speed and the height
 * profile where there are some, a trainer ride's heart rate with its power and cadence. At most three lines read
 * well together; a workout with none of those starts with its first one or two.
 */
internal fun defaultOverlaySelection(exerciseType: Int, available: Set<OverlaySeriesId>): Set<OverlaySeriesId> {
    val preferred = if (exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY) {
        TrainerOverlayOrder
    } else {
        DefaultOverlayOrder
    }
    val chosen = preferred.filter { it in available }
    if (chosen.isNotEmpty()) return chosen.toSet()
    return OverlaySeriesId.entries.filter { it in available }.take(2).toSet()
}

/**
 * The selection to draw: the saved one limited to what this workout has. A saved choice that names nothing here (the
 * user chose for runs with GPS, this one has none) falls back to the default; one the user emptied stays empty.
 */
internal fun resolveOverlaySelection(
    saved: Set<String>?,
    exerciseType: Int,
    available: Set<OverlaySeriesId>,
): Set<OverlaySeriesId> {
    if (saved == null) return defaultOverlaySelection(exerciseType, available)
    if (saved.isEmpty()) return emptySet()
    val kept = OverlaySeriesId.entries.filter { it.key in saved && it in available }.toSet()
    return kept.ifEmpty { defaultOverlaySelection(exerciseType, available) }
}

/** [value] across [min]..[max] in `0..1`; a series that never moves sits in the middle. */
internal fun normalizeOverlayValue(value: Double, min: Double, max: Double): Float {
    val span = max - min
    if (span <= 0.0 || !span.isFinite()) return 0.5f
    return ((value - min) / span).coerceIn(0.0, 1.0).toFloat()
}

/** [data] along the axis [xOf] gives, the line broken where a pause or [OverlayData.gapAfter] lies between two readings. */
internal fun overlayPlotPoints(
    data: OverlayData,
    pauses: List<SessionPause>,
    xOf: (Instant) -> Float,
): List<OverlayPlotPoint> = data.points.mapIndexed { i, point ->
    val previous = data.points.getOrNull(i - 1)
    val gap = previous != null && (
        (data.gapAfter != null && Duration.between(previous.time, point.time) > data.gapAfter) ||
            pauses.any { it.end.isAfter(previous.time) && it.start.isBefore(point.time) }
        )
    OverlayPlotPoint(x = xOf(point.time), value = point.value, gapBefore = gap)
}

/**
 * At most about [maxPoints] points that still show every peak: the points of each unbroken stretch go into equal
 * buckets by index and each bucket keeps its lowest and highest reading, in order, the stretch's ends always. The
 * breaks stay where they were. A six hour ride at 1 Hz is 21,600 points; the chart draws a thousand.
 */
internal fun decimateOverlayPoints(points: List<OverlayPlotPoint>, maxPoints: Int): List<OverlayPlotPoint> {
    if (points.size <= maxPoints) return points
    val stretches = mutableListOf<List<OverlayPlotPoint>>()
    var from = 0
    for (i in 1..points.size) {
        if (i == points.size || points[i].gapBefore) {
            stretches += points.subList(from, i)
            from = i
        }
    }
    return stretches.flatMap { stretch ->
        val budget = (maxPoints.toLong() * stretch.size / points.size).toInt().coerceAtLeast(MinStretchBudget)
        decimateStretch(stretch, budget)
    }
}

private const val MinStretchBudget = 4

private fun decimateStretch(stretch: List<OverlayPlotPoint>, budget: Int): List<OverlayPlotPoint> {
    if (stretch.size <= budget) return stretch
    val buckets = (budget - 2).coerceAtLeast(2) / 2
    val inner = stretch.subList(1, stretch.size - 1)
    val kept = linkedSetOf(0)
    for (bucket in 0 until buckets) {
        val lo = (inner.size.toLong() * bucket / buckets).toInt()
        val hi = (inner.size.toLong() * (bucket + 1) / buckets).toInt()
        if (hi <= lo) continue
        var minAt = lo
        var maxAt = lo
        for (i in lo until hi) {
            if (inner[i].value < inner[minAt].value) minAt = i
            if (inner[i].value > inner[maxAt].value) maxAt = i
        }
        listOf(minAt, maxAt).sorted().forEach { kept += it + 1 }
    }
    kept += stretch.lastIndex
    return kept.sorted().map { stretch[it] }
}

/**
 * The reading nearest to [x], for the cursor. Null where the series has nothing near: beyond its ends, or inside a
 * break, by more than [tolerance] of the axis.
 */
internal fun nearestOverlayPoint(points: List<OverlayPlotPoint>, x: Float, tolerance: Float = 0.01f): OverlayPlotPoint? {
    if (points.isEmpty()) return null
    var lo = 0
    var hi = points.lastIndex
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (points[mid].x < x) lo = mid + 1 else hi = mid
    }
    // lo is the first point at or after x; its predecessor is the other candidate.
    val after = points[lo]
    val before = points.getOrNull(lo - 1)
    val nearest = if (before != null && x - before.x <= after.x - x) before else after
    val distance = kotlin.math.abs(nearest.x - x)
    if (distance <= tolerance) return nearest
    val between = before != null && after.x >= x && before.x <= x
    // Inside an unbroken stretch the line is there, so the nearer reading stands for it.
    return if (between && !after.gapBefore) nearest else null
}

/**
 * How far along the route the session was at a moment, built from the recorded speed: the speed times the time between
 * two readings, where they are no more than [MaxStepSeconds] apart (a pause, a lost signal adds nothing).
 */
internal class OverlayDistanceTrack private constructor(
    private val times: LongArray,
    private val meters: DoubleArray,
) {
    val totalMeters: Double get() = meters.last()

    /** Metres at [time], between the readings straight, before the first 0 and after the last the total. */
    fun metersAt(time: Instant): Double {
        val at = time.toEpochMilli()
        if (at <= times.first()) return 0.0
        if (at >= times.last()) return totalMeters
        var lo = 0
        var hi = times.lastIndex
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (times[mid] <= at) lo = mid else hi = mid
        }
        val span = (times[hi] - times[lo]).toDouble()
        val share = if (span <= 0.0) 0.0 else (at - times[lo]) / span
        return meters[lo] + (meters[hi] - meters[lo]) * share
    }

    /** [metersAt] across the whole route, in `0..1`. */
    fun fractionAt(time: Instant): Float = (metersAt(time) / totalMeters).toFloat().coerceIn(0f, 1f)

    companion object {
        const val MaxStepSeconds = 30L

        /** Shorter than this is a spot on the map, not a route to put on an axis. */
        const val MinTotalMeters = 100.0

        fun of(speed: List<SpeedSample>, pauses: List<SessionPause> = emptyList()): OverlayDistanceTrack? {
            val sorted = speed.sortedBy { it.time }
                .filter { it.metersPerSecond.isFinite() && it.metersPerSecond >= 0.0 }
            if (sorted.size < 2) return null
            val times = LongArray(sorted.size) { sorted[it].time.toEpochMilli() }
            val meters = DoubleArray(sorted.size)
            for (i in 1 until sorted.size) {
                val pausedMs = pauses.sumOf {
                    (minOf(times[i], it.end.toEpochMilli()) - maxOf(times[i - 1], it.start.toEpochMilli())).coerceAtLeast(0L)
                }
                val seconds = (times[i] - times[i - 1] - pausedMs) / 1000.0
                val step = if (seconds in 0.0..MaxStepSeconds.toDouble()) {
                    (sorted[i].metersPerSecond + sorted[i - 1].metersPerSecond) / 2 * seconds
                } else {
                    0.0
                }
                meters[i] = meters[i - 1] + step
            }
            return if (meters.last() >= MinTotalMeters) OverlayDistanceTrack(times, meters) else null
        }
    }
}
