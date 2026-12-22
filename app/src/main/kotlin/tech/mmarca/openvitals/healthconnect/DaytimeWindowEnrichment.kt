package tech.mmarca.openvitals.healthconnect

import java.time.Duration
import java.time.Instant
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.HrvSample

/** One Health Connect steps record: the span it covers and its count. */
internal data class StepSpan(val start: Instant, val end: Instant, val count: Long)

/** How long one of the watch's daytime HRV windows is (the watch's `DaytimeHrvSchedule.WINDOW_MILLIS`). */
internal val DaytimeWindowLength: Duration = Duration.ofSeconds(60)

/**
 * Gives the watch's daytime HRV windows the two things daytime stress reads besides the window
 * itself, both from what Health Connect holds, since only the window's rMSSD is written to it:
 *
 * - [HrvSample.meanNnMs]: **approximated**, never measured: `60000 / mean heart rate` of the heart
 *   rate samples inside the same window (`[time, time + 60 s]`; the record's time is the window's
 *   start). It is the mean NN only to the extent the watch's heart rate samples describe that minute;
 *   the 1/mean of the rates is not the mean of the intervals (Jensen's inequality, small at rest).
 *   A window with no heart rate sample inside it gets none, and so gives no daytime stress value.
 * - [HrvSample.moving]: a steps record with a positive count that overlaps the window. The watch
 *   already starts a window only after a still probe; this is the second, independent check.
 *   Without any steps record the window counts as at rest, which is what the watch measured.
 *
 * Limits, accepted: the heart rate samples are any writer's, the window's own record only says whose
 * window it is; a failed steps read answers like no steps (the watch's still probe is then the only rest
 * check); a steps record spanning more than the window marks it moving though the steps may not have
 * fallen in it (the safe direction: the window is left out).
 *
 * Evidence: MeanNN is a valid ultra-short feature for stress, rMSSD of 60 s is not (Castaldo et al.
 * 2019, doi:10.1186/s12911-019-0742-y).
 */
internal fun enrichDaytimeWindows(
    windows: List<HrvSample>,
    heartRates: List<HeartRateSample>,
    steps: List<StepSpan>,
): List<HrvSample> {
    val sortedHr = heartRates.filter { it.beatsPerMinute > 0 }.sortedBy { it.time }
    val hrTimes = sortedHr.map { it.time }
    return windows.map { window ->
        val from = window.time
        val to = from.plus(DaytimeWindowLength)
        val first = hrTimes.binarySearch { it.compareTo(from).let { c -> if (c >= 0) 1 else -1 } }.let { -it - 1 }
        val inside = sortedHr.subList(first, sortedHr.size).takeWhile { !it.time.isAfter(to) }
        val meanNn = inside.takeIf { it.isNotEmpty() }
            ?.let { 60_000.0 / it.map { sample -> sample.beatsPerMinute.toDouble() }.average() }
        val moving = steps.any { it.count > 0 && spanOverlaps(it, from, to) }
        window.copy(meanNnMs = meanNn, moving = moving)
    }
}

private fun spanOverlaps(span: StepSpan, from: Instant, to: Instant): Boolean =
    if (span.end.isAfter(span.start)) span.start.isBefore(to) && span.end.isAfter(from)
    else !span.start.isBefore(from) && span.start.isBefore(to)

/** [enrichDaytimeWindows] with what it needs read from Health Connect: the heart rate inside the windows and the steps around them. */
internal suspend fun enrichDaytimeWindows(
    heartReader: HeartHealthReader,
    activityReader: ActivityHealthReader,
    windows: List<HrvSample>,
): List<HrvSample> {
    if (windows.isEmpty()) return windows
    val first = windows.minOf { it.time }
    val last = windows.maxOf { it.time }.plus(DaytimeWindowLength)
    return enrichDaytimeWindows(
        windows = windows,
        heartRates = heartReader.readHeartRateInWindows(windows),
        steps = activityReader.readStepSpans(first.minus(Duration.ofMinutes(5)), last),
    )
}
