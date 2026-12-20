package tech.mmarca.openvitals.features.sleep

import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.SleepNeedRange
import tech.mmarca.healthcalculations.insights.SleepScoreEstimate
import tech.mmarca.healthcalculations.insights.SleepScoreLookbackDays
import tech.mmarca.healthcalculations.insights.calculateSleepScoreForDate
import tech.mmarca.healthcalculations.insights.overnightHrvInputsFromDaily
import tech.mmarca.healthcalculations.model.DailyHrv
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.preferences.SleepWindow

/**
 * The one way a day's sleep score is worked out, for the sleep screen, the home card and the score's detail: the day's
 * merged sleep (naps joined to the night), the daily HRV of the lookback nights for the recovery pillar, the age band
 * or the personal need. A screen that reads its inputs another way (the night's sessions only, an HRV average of its
 * own) shows a different number for the same night, so none does.
 */
internal fun sleepScoreForDay(
    date: LocalDate,
    sessions: List<SleepData>,
    sleepWindow: SleepWindow,
    ageYears: Int?,
    dailyHrv: List<DailyHrv>,
    personalNeed: SleepNeedRange?,
    zone: ZoneId = ZoneId.systemDefault(),
): SleepScoreEstimate = calculateSleepScoreForDate(
    selectedDate = date,
    sessions = sessions,
    sleepWindow = sleepWindow,
    zone = zone,
    ageYears = ageYears,
    overnightHrv = overnightHrvInputsFromDaily(
        dailyHrv = dailyHrv,
        start = date.minusDays(SleepScoreLookbackDays - 1),
        end = date,
    )[date],
    personalNeed = personalNeed,
)
