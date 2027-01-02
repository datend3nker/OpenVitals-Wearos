package tech.mmarca.openvitals.features.planner

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.WeightRecord
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import tech.mmarca.healthcalculations.insights.CardioLoadConfidence
import tech.mmarca.healthcalculations.insights.ChronicLoadDays
import tech.mmarca.healthcalculations.insights.WeighIn
import tech.mmarca.healthcalculations.insights.acuteChronicLoad
import tech.mmarca.healthcalculations.model.DatePeriod
import tech.mmarca.healthcalculations.model.asleepDurationMs
import tech.mmarca.healthcalculations.model.dailySleepSummary
import tech.mmarca.healthcalculations.stats.lowerMedianOrNull
import tech.mmarca.openvitals.core.performance.DispatcherProvider
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.BodyRepository
import tech.mmarca.openvitals.data.repository.contract.HealthRepository
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.SleepRepository
import tech.mmarca.openvitals.data.repository.contract.SleepWindowPreferences
import tech.mmarca.openvitals.data.repository.contract.loadObservedMaxHeartRate
import tech.mmarca.openvitals.features.activity.dailyCardioLoad
import tech.mmarca.openvitals.features.activity.overlapping
import tech.mmarca.openvitals.healthconnect.withStrictHealthConnectReads
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** One day's value of a trend. */
data class TrendPoint(val date: LocalDate, val value: Double)

/** One trend over the period, or why there is none to show. */
sealed interface TrendReading {
    data object Loading : TrendReading
    data object NotAllowed : TrendReading
    data object Unreadable : TrendReading

    /** Days with a value, oldest first. A day without one is absent, never zero. */
    data class Days(val points: List<TrendPoint>) : TrendReading
}

data class PlannerTrends(
    val period: DatePeriod,
    val weight: TrendReading,
    val leanMass: TrendReading,
    /** The cardio load of the seven days ending on each day, in the app's points. */
    val trainingLoad: TrendReading,
    val sleepMillis: TrendReading,
    val restingHeartRate: TrendReading,
    /** As the diet tab says it, from weigh-ins that may reach back before the period. */
    val weightChangeKgPerWeek: Double? = null,
)

private const val MinTrendDays = 28L
private const val MaxTrendDays = 90L

/** Heart rate is read this many days at a time, to keep the raw samples of a long period out of memory. */
private const val LoadChunkDays = 30L

private val HeartRatePermission = HealthPermission.getReadPermission(HeartRateRecord::class)

/** Since the plan began, but at least four weeks to show a trend and at most about three months. */
internal fun trendPeriod(planStartedOn: LocalDate?, today: LocalDate): DatePeriod {
    val earliest = today.minusDays(MaxTrendDays - 1)
    val latest = today.minusDays(MinTrendDays - 1)
    return DatePeriod(start = planStartedOn?.coerceIn(earliest, latest) ?: earliest, end = today)
}

interface PlannerTrendsSource {
    /** Everything but the training load, which comes back as [TrendReading.Loading] if it may be read. */
    suspend fun load(period: DatePeriod): PlannerTrends

    /** The slow one: it reads every heart rate sample of the period. */
    suspend fun loadTrainingLoad(period: DatePeriod): TrendReading
}

/** Reads each trend on its own, so a refused or failed one leaves the others. */
class HealthConnectPlannerTrendsSource @Inject constructor(
    private val health: HealthRepository,
    private val body: BodyRepository,
    private val sleep: SleepRepository,
    private val heart: HeartRepository,
    private val activity: ActivityRepository,
    private val bodyProfile: BodyProfilePreferences,
    private val sleepWindow: SleepWindowPreferences,
    private val dispatchers: DispatcherProvider,
) : PlannerTrendsSource {

    override suspend fun load(period: DatePeriod): PlannerTrends = coroutineScope {
        val granted = grantedOrNull()
        val zone = ZoneId.systemDefault()

        // The four-week trend needs weigh-ins from before a short period.
        val weight = async {
            read(granted, HealthPermission.getReadPermission(WeightRecord::class)) {
                body.loadWeightEntries(period.start.minusDays(TrendWindowDays), period.end)
                    .groupBy { it.time.atZone(zone).toLocalDate() }
                    .map { (date, entries) -> TrendPoint(date, entries.maxBy { it.time }.weightKg) }
                    .sortedBy { it.date }
            }
        }
        val leanMass = async {
            read(granted, HealthPermission.getReadPermission(LeanBodyMassRecord::class)) {
                body.loadLeanBodyMassEntries(period.start, period.end)
                    .groupBy { it.time.atZone(zone).toLocalDate() }
                    .map { (date, entries) -> TrendPoint(date, entries.maxBy { it.time }.massKg) }
                    .sortedBy { it.date }
            }
        }
        // Each night as the sleep screen counts it.
        val sleepDurations = async {
            read(granted, HealthPermission.getReadPermission(SleepSessionRecord::class)) {
                // A night can have a part that ended before midnight, the day before the period.
                val sessions = sleep.loadSleepSessions(period.start.minusDays(1), period.end)
                (0..ChronoUnit.DAYS.between(period.start, period.end)).mapNotNull { offset ->
                    val date = period.start.plusDays(offset)
                    dailySleepSummary(sessions, date, sleepWindow.sleepWindow, zone)
                        ?.asleepDurationMs()
                        ?.takeIf { it > 0L }
                        ?.let { TrendPoint(date, it.toDouble()) }
                }
            }
        }
        val resting = async {
            read(granted, HealthPermission.getReadPermission(RestingHeartRateRecord::class)) {
                heart.loadDailyRestingHR(period.start, period.end)
                    .map { TrendPoint(it.date, it.bpm.toDouble()) }
                    .sortedBy { it.date }
            }
        }
        val load = when {
            granted == null -> TrendReading.Unreadable
            HeartRatePermission !in granted -> TrendReading.NotAllowed
            else -> TrendReading.Loading
        }
        val weights = weight.await()
        val allWeighIns = (weights as? TrendReading.Days)?.points.orEmpty()
        PlannerTrends(
            period = period,
            weight = if (weights is TrendReading.Days) {
                TrendReading.Days(weights.points.filter { it.date >= period.start })
            } else {
                weights
            },
            leanMass = leanMass.await(),
            trainingLoad = load,
            sleepMillis = sleepDurations.await(),
            restingHeartRate = resting.await(),
            weightChangeKgPerWeek = allWeighIns.lastOrNull()?.let { latest ->
                weeklyWeightChangeKg(allWeighIns.map { WeighIn(it.date, it.value) }, latest.date)
            },
        )
    }

    override suspend fun loadTrainingLoad(period: DatePeriod): TrendReading =
        read(grantedOrNull(), HeartRatePermission) { weeklyLoad(period, ZoneId.systemDefault()) }

    private suspend fun grantedOrNull(): Set<String>? =
        runCatching { health.grantedPermissions() }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull()

    private suspend fun read(
        granted: Set<String>?,
        permission: String,
        block: suspend () -> List<TrendPoint>,
    ): TrendReading {
        if (granted == null) return TrendReading.Unreadable
        if (permission !in granted) return TrendReading.NotAllowed
        return runCatching { withStrictHealthConnectReads { block() } }
            .onFailure { if (it is CancellationException) throw it }
            .fold(onSuccess = { TrendReading.Days(it) }, onFailure = { TrendReading.Unreadable })
    }

    /** The same daily scores as the cardio load screen, summed over each day's last week. */
    private suspend fun weeklyLoad(period: DatePeriod, zone: ZoneId): List<TrendPoint> {
        val daily = dailyLoads(period.start.minusDays(ChronicLoadDays - 1L), period.end, zone)
        return (0..ChronoUnit.DAYS.between(period.start, period.end)).mapNotNull { offset ->
            val date = period.start.plusDays(offset)
            // A week without one scored day is unknown, not a week of rest.
            if (daily.keys.none { it > date.minusDays(7) && it <= date }) return@mapNotNull null
            acuteChronicLoad(daily, date)?.let { TrendPoint(date, it.acuteLoad) }
        }
    }

    /** Each day's cardio load from [first] to [last] as the cardio load screen scores it; a day without data is absent. */
    suspend fun dailyLoads(first: LocalDate, last: LocalDate, zone: ZoneId): Map<LocalDate, Double> {
        val resting = heart.loadDailyRestingHR(first, last).associate { it.date to it.bpm }
        // The cardio load screen compares a day with the median of the last 30.
        val baseline = resting.filterKeys { it > last.minusDays(LoadChunkDays) }.values.lowerMedianOrNull()
        val observedMax = heart.loadObservedMaxHeartRate(last.plusDays(1).atStartOfDay(zone).toInstant())
        val profile = bodyProfile.bodyProfile().normalized(last)
        val daily = mutableMapOf<LocalDate, Double>()
        var start = first
        while (!start.isAfter(last)) {
            val end = minOf(start.plusDays(LoadChunkDays - 1), last)
            val steps = activity.loadDailySteps(start, end).associateBy { it.date }
            val workouts = activity.loadWorkouts(start.minusDays(1), end)
            val samples = heart.loadHeartRateSamples(start, end)
            withContext(dispatchers.default) {
                val samplesByDay = samples.sortedBy { it.time }.groupBy { it.time.atZone(zone).toLocalDate() }
                (0..ChronoUnit.DAYS.between(start, end)).forEach { offset ->
                    val date = start.plusDays(offset)
                    val score = dailyCardioLoad(
                        date = date,
                        zone = zone,
                        steps = steps[date],
                        samples = samplesByDay[date].orEmpty(),
                        dayWorkouts = workouts.overlapping(date, zone),
                        restingHeartRate = resting[date],
                        baselineRestingHeartRate = baseline,
                        observedMaxHeartRate = observedMax,
                        profile = profile,
                    )
                    if (score.confidence != CardioLoadConfidence.NO_DATA) daily[date] = score.score.toDouble()
                }
            }
            start = end.plusDays(1)
        }
        return daily
    }
}
