package tech.mmarca.openvitals.features.recovery

import androidx.compose.runtime.Immutable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.SleepDebtDefaultWindowNights
import tech.mmarca.healthcalculations.insights.SleepDebtResult
import tech.mmarca.healthcalculations.insights.SleepNeedRange
import tech.mmarca.healthcalculations.insights.SleepNightObservation
import tech.mmarca.healthcalculations.insights.SleepRegularityIndex
import tech.mmarca.healthcalculations.insights.SleepTimingVariability
import tech.mmarca.healthcalculations.insights.estimateSleepNeed
import tech.mmarca.healthcalculations.insights.sleepDebt
import tech.mmarca.healthcalculations.insights.sleepDurationTargetForAge
import tech.mmarca.healthcalculations.insights.sleepRegularityIndex
import tech.mmarca.healthcalculations.insights.sleepTimingVariability
import tech.mmarca.healthcalculations.insights.totalSleepMinutesByDate
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.preferences.SleepWindow

/** Nights of history the personal need is estimated from; the screens show the last seven. */
internal const val SleepNeedHistoryDays = 60L

/** Half the band the score uses around a need the user states: a stated need is a point, not a range. */
private const val StatedNeedBandMinutes = 30.0

/** Where the need the debt is measured against comes from. */
enum class SleepNeedSource {
    /** The user set it in the body settings. */
    STATED,

    /** The median of the user's own unconstrained nights. */
    ESTIMATED,

    /** Too few unconstrained nights: the age's recommended band, centred. */
    AGE_BAND,
}

/**
 * What the sleep score's detail adds to the score: the need the debt is measured against, the debt,
 * and how regular the sleep is. Each of them is null while there is not enough sleep to say.
 */
@Immutable
data class SleepInsights(
    val needSource: SleepNeedSource = SleepNeedSource.AGE_BAND,
    val needLowMinutes: Double = 0.0,
    val needMedianMinutes: Double = 0.0,
    val needHighMinutes: Double = 0.0,
    val qualifyingNights: Int = 0,
    /** How many of the free nights the wearer confirmed themselves (woke without an alarm). */
    val confirmedFreeNights: Int = 0,
    val debt: SleepDebtResult? = null,
    val regularity: SleepRegularityIndex? = null,
    val timing: SleepTimingVariability? = null,
) {
    /** The range the score takes as the ideal duration, or null so it keeps the age band. */
    val personalNeed: SleepNeedRange?
        get() = if (needSource == SleepNeedSource.AGE_BAND) {
            null
        } else {
            SleepNeedRange(needLowMinutes, needMedianMinutes, needHighMinutes, qualifyingNights)
        }
}

/**
 * The fallback for "nothing cut this night short" when OpenWatch has neither the wearer's answer nor a `sleep.alarm_set` sample
 * for a night ([alarmUnconstrainedNights]): a night whose wake-up date is a Saturday or Sunday.
 */
internal fun isUnconstrainedNight(wakeDate: LocalDate): Boolean =
    wakeDate.dayOfWeek == DayOfWeek.SATURDAY || wakeDate.dayOfWeek == DayOfWeek.SUNDAY

/**
 * The need, the debt and the regularity for the seven nights ending [end]. [sessions] should reach
 * back [SleepNeedHistoryDays]; the need is the stated one, else the estimate from the free nights,
 * else the age band.
 */
internal fun sleepInsightsFor(
    sessions: List<SleepData>,
    end: LocalDate,
    ageYears: Int?,
    statedNeedMinutes: Int?,
    sleepWindow: SleepWindow = SleepWindow.Default,
    zone: ZoneId = ZoneId.systemDefault(),
    alarmSamples: List<AlarmSample> = emptyList(),
    isUnconstrained: (LocalDate) -> Boolean = alarmUnconstrainedNights(sessions, alarmSamples, zone),
): SleepInsights {
    val band = sleepDurationTargetForAge(ageYears)
    val bandMedian = (band.idealMinHours + band.idealMaxHours) / 2.0 * 60.0
    val history = (0 until SleepNeedHistoryDays).map { end.minusDays(it) }
    val minutesByDate = totalSleepMinutesByDate(sessions, history, sleepWindow, zone)
    val stated = statedNeedMinutes?.toDouble()
    val estimated = if (stated == null) {
        estimateSleepNeed(
            nights = minutesByDate.map { (date, minutes) ->
                SleepNightObservation(date, minutes, isUnconstrained(date))
            },
            defaultNeedMinutes = bandMedian,
        )
    } else {
        null
    }
    val answered = wokeNaturallyAnswers(sessions, alarmSamples, zone)
    val confirmed = if (estimated != null) minutesByDate.keys.count { answered(it) == true && isUnconstrained(it) }.coerceAtMost(estimated.qualifyingNights) else 0
    val need = when {
        stated != null -> NeedChoice(SleepNeedSource.STATED, stated - StatedNeedBandMinutes, stated, stated + StatedNeedBandMinutes, 0)
        estimated != null -> NeedChoice(
            SleepNeedSource.ESTIMATED,
            estimated.lowMinutes,
            estimated.medianMinutes,
            estimated.highMinutes,
            estimated.qualifyingNights,
        )
        else -> NeedChoice(SleepNeedSource.AGE_BAND, band.idealMinHours * 60.0, bandMedian, band.idealMaxHours * 60.0, 0)
    }
    return SleepInsights(
        needSource = need.source,
        needLowMinutes = need.low,
        needMedianMinutes = need.median,
        needHighMinutes = need.high,
        qualifyingNights = need.nights,
        confirmedFreeNights = confirmed,
        debt = sleepDebt(
            needMinutes = need.median,
            minutesByDate = minutesByDate,
            endDate = end,
            windowNights = SleepDebtDefaultWindowNights,
        ),
        regularity = sleepRegularityIndex(sessions, end, SleepDebtDefaultWindowNights, sleepWindow, zone),
        timing = sleepTimingVariability(sessions, end, SleepDebtDefaultWindowNights, sleepWindow, zone),
    )
}

private data class NeedChoice(
    val source: SleepNeedSource,
    val low: Double,
    val median: Double,
    val high: Double,
    val nights: Int,
)
