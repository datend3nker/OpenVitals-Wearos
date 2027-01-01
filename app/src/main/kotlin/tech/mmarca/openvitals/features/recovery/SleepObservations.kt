package tech.mmarca.openvitals.features.recovery

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.coroutines.cancellation.CancellationException
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.openlink.OpenLinkObservation
import tech.mmarca.openvitals.data.repository.contract.ObservationRepository

/**
 * One sample of OpenWatch's `sleep.alarm_set`: whether an alarm was set at [at]. A [confirmed] one is the
 * wearer's own answer to "did you wake by yourself?" (`sleep.woke_naturally`, given at [at], after the
 * wake-up): [alarmSet] is then true when they did not.
 */
internal data class AlarmSample(val at: Instant, val alarmSet: Boolean, val confirmed: Boolean = false)

/** A confirmed answer counts for a night when it is given at most this long after the wake-up. */
internal val AnswerReach: Duration = Duration.ofHours(36)

/** An answer may come this long before the wake-up the sleep data shows (another source ends the night a little later). */
internal val AnswerSlack: Duration = Duration.ofMinutes(30)

/**
 * What the wearer said about a night's wake-up: true when they woke by themselves, false when not, null when they
 * did not say. An answer belongs to the night whose wake-up it follows: from [AnswerSlack] before it to [AnswerReach]
 * after it, and never past [AnswerSlack] before the next night's wake-up (OpenWatch asks one night at a time, so an
 * answer given after the next wake-up is that night's). The latest answer in that span counts: a late correction wins.
 */
internal fun wokeNaturallyAnswers(
    sessions: List<SleepData>,
    samples: List<AlarmSample>,
    zone: ZoneId = ZoneId.systemDefault(),
): (LocalDate) -> Boolean? {
    val answers = samples.filter { it.confirmed }.sortedBy { it.at }
    if (answers.isEmpty()) return { null }
    val wakeUps = sessions.groupBy { it.endTime.atZone(zone).toLocalDate() }
        .mapValues { (_, nights) -> nights.maxOf { it.endTime } }
    val wakes = wakeUps.values.sorted()
    return { wakeDate ->
        wakeUps[wakeDate]?.let { wake ->
            val from = wake.minus(AnswerSlack)
            val until = listOfNotNull(wake.plus(AnswerReach), wakes.firstOrNull { it.isAfter(wake) }?.minus(AnswerSlack)).min()
            answers.lastOrNull { !it.at.isBefore(from) && it.at.isBefore(until) }?.let { !it.alarmSet }
        }
    }
}

/** A sample counts for a night when it is at most this long before the wake-up. */
internal val AlarmSampleReach: Duration = Duration.ofHours(24)

/**
 * Whether a night is unconstrained: the wearer's confirmed answer ([wokeNaturallyAnswers]) when there is one, else what the watch saw: the latest `sleep.alarm_set` sample
 * before the night's wake-up (within [AlarmSampleReach]) says no alarm was set. A night with no
 * such sample, or no sleep to take a wake-up from, falls back to [fallback], the weekend rule.
 */
internal fun alarmUnconstrainedNights(
    sessions: List<SleepData>,
    samples: List<AlarmSample>,
    zone: ZoneId = ZoneId.systemDefault(),
    fallback: (LocalDate) -> Boolean = ::isUnconstrainedNight,
): (LocalDate) -> Boolean {
    if (samples.isEmpty()) return fallback
    val answered = wokeNaturallyAnswers(sessions, samples, zone)
    val sorted = samples.filter { !it.confirmed }.sortedBy { it.at }
    val wakeUps = sessions.groupBy { it.endTime.atZone(zone).toLocalDate() }
        .mapValues { (_, nights) -> nights.maxOf { it.endTime } }
    return { wakeDate ->
        val wakeUp = wakeUps[wakeDate]
        // The wearer's own answer beats the alarm clock's guess, which beats the weekend rule.
        val sample = wakeUp?.let { wake ->
            sorted.lastOrNull { it.at.isBefore(wake) && !it.at.isBefore(wake.minus(AlarmSampleReach)) }
        }
        answered(wakeDate) ?: if (sample != null) !sample.alarmSet else fallback(wakeDate)
    }
}

/** The observations the sleep screens use, from what OpenWatch handed over. */
@Singleton
class SleepObservations @Inject constructor(
    private val observations: ObservationRepository,
) {
    /**
     * The alarm samples and the wearer's answers ("did you wake by yourself?", [AlarmSample.confirmed]) from the day
     * before [from] to the end of [to]; empty without OpenWatch's.
     */
    internal suspend fun alarmSamples(from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<AlarmSample> {
        val start = from.minusDays(1).atStartOfDay(zone).toInstant()
        val end = to.plusDays(1).atStartOfDay(zone).toInstant()
        val alarms = observations.between(ObservationRepository.SLEEP_ALARM_SET, start, end).map { AlarmSample(it.at, it.value >= 0.5) }
        // An answer comes up to AnswerReach after the last wake-up: that window is read whole, whatever the alarm query's end.
        // A failed lookup of them is no failure of the alarms and ratings the caller already has: no answers then.
        val answers = try {
            observations.between(ObservationRepository.SLEEP_WOKE_NATURALLY, start, end.plus(AnswerReach))
                .map { AlarmSample(it.at, alarmSet = it.value < 0.5, confirmed = true) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            emptyList()
        }
        return alarms + answers
    }

    /**
     * Sets the rating of [date]'s night, entered here. It is kept at that date's midnight in UTC, so it
     * names the same date in whatever zone it is read, and setting it again replaces it.
     */
    suspend fun rate(date: LocalDate, rating: Int) {
        require(rating in 1..5) { "rating out of range" }
        observations.store(
            listOf(
                OpenLinkObservation(
                    key = ObservationRepository.SLEEP_RATING,
                    atMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                    value = rating.toDouble(),
                    deviceId = ObservationRepository.ENTERED_HERE,
                ),
            ),
        )
    }

    /**
     * The rating (1 to 5) of each local day from [from] to [to]: the one entered here, else the latest a
     * watch sent. Two of a watch's at the same instant: the one from the greater device id wins,
     * whatever order [between] answers in.
     */
    suspend fun ratingsByDate(from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, Int> =
        observations.between(
            ObservationRepository.SLEEP_RATING,
            // A day either side: what was entered here sits at UTC midnight.
            from.minusDays(1).atStartOfDay(zone).toInstant(),
            to.plusDays(2).atStartOfDay(zone).toInstant(),
        ).filter { it.value in 1.0..5.0 }
            .sortedWith(
                compareBy<ObservationRepository.Observed> { it.deviceId == ObservationRepository.ENTERED_HERE }
                    .thenBy { it.at }
                    .thenBy { it.deviceId.orEmpty() },
            )
            .associate {
                val dayZone = if (it.deviceId == ObservationRepository.ENTERED_HERE) ZoneOffset.UTC else zone
                it.at.atZone(dayZone).toLocalDate() to it.value.toInt()
            }
            .filterKeys { it in from..to }
    // associate keeps the last of a day: one entered here, else the newest, at a tie the greatest device id.
}
