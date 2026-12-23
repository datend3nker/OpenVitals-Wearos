package tech.mmarca.openvitals.features.activity

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.core.performance.DefaultDispatcherProvider
import tech.mmarca.openvitals.core.performance.DispatcherProvider
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.performance.runCatchingCancellable
import tech.mmarca.openvitals.data.mirror.sync.MirrorSync
import tech.mmarca.openvitals.data.repository.ActivityMarkerRepository
import tech.mmarca.openvitals.data.repository.contract.ObservationRepository
import tech.mmarca.openvitals.data.repository.contract.RunDynamicsRepository
import tech.mmarca.openvitals.data.repository.contract.VitalsRepository
import tech.mmarca.openvitals.data.repository.contract.ActivityChartPreferences
import tech.mmarca.openvitals.data.repository.contract.ActivitySplitPreferences
import tech.mmarca.openvitals.data.repository.contract.BodyEnergyCalibrationPreferences
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.RecordingPreferences
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.domain.model.PlannedExerciseData
import tech.mmarca.openvitals.data.repository.contract.CoMapsNavigationRepository
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.loadObservedMaxHeartRate
import tech.mmarca.healthcalculations.insights.ActivitySplits
import tech.mmarca.healthcalculations.insights.HeartRateRecoveryReading
import tech.mmarca.healthcalculations.insights.buildActivitySplits
import tech.mmarca.healthcalculations.insights.SkiRunRecovery
import tech.mmarca.healthcalculations.insights.calculateHeartRateRecovery
import tech.mmarca.healthcalculations.insights.HeartRateZoneBasis
import tech.mmarca.healthcalculations.insights.HeartRateZones
import tech.mmarca.openvitals.healthconnect.recoveryWindowOf
import tech.mmarca.healthcalculations.preferences.BodyEnergyCalibration
import tech.mmarca.healthcalculations.preferences.BodyProfile
import tech.mmarca.healthcalculations.model.ActivityCadenceSample
import tech.mmarca.openvitals.domain.model.ActivityRecordingMarker
import tech.mmarca.openvitals.domain.model.CoMapsNavigationSnapshot
import tech.mmarca.openvitals.domain.model.PowerSample
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.ExerciseRouteStatus
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SpeedSample
import tech.mmarca.healthcalculations.model.withSampleBackfilledMetrics
import tech.mmarca.openvitals.domain.preferences.ActivityRecordingPreferences
import tech.mmarca.openvitals.domain.preferences.ActivitySplitDistance
import tech.mmarca.openvitals.navigation.ACTIVITY_DETAIL_ID_ARG
import javax.inject.Inject
import java.time.Duration
import java.time.ZoneId
import tech.mmarca.healthcalculations.stats.lowerMedianOrNull
import androidx.health.connect.client.records.ExerciseSessionRecord
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
internal data class ActivityDetailUiState(
    val isLoading: Boolean = true,
    val isDeleting: Boolean = false,
    val workout: ExerciseData? = null,
    val heartRateSamples: List<HeartRateSample> = emptyList(),
    val speedSamples: List<SpeedSample> = emptyList(),
    val cadenceSamples: List<ActivityCadenceSample> = emptyList(),
    val powerSamples: List<PowerSample> = emptyList(),
    val markers: List<ActivityRecordingMarker> = emptyList(),

    /** CoMaps guidance saved beside the activity; app-local, empty for most. */
    val coMapsSamples: List<CoMapsNavigationSnapshot> = emptyList(),

    /** Splits cut against the user's split-distance preference. */
    val splits: ActivitySplits = ActivitySplits.none(),

    /** The distance the derived splits were cut at, for the card headers. */
    val splitDistanceMeters: Double = ActivitySplitDistance.defaultMeters,

    /** The slowest and fastest split in s/km, the pace-bar scale. Null leaves the bars unpainted. */
    val slowestSplitPaceSeconds: Double? = null,
    val fastestSplitPaceSeconds: Double? = null,

    /** Speed rebuilt from the splits, for a session that recorded none. */
    val splitSpeedTrace: ActivitySplitSpeedTrace? = null,

    /** The height profile of the session, oldest first. */
    val elevationSamples: List<ActivityElevationSample> = emptyList(),

    /** How the heart rate fell after the effort stopped, for a session that carries a stop mark. */
    val heartRateRecovery: HeartRateRecoveryReading? = null,

    /** How long the session's heart rate sat in each zone. Null without a basis or a reading. */
    val heartRateZones: ActivityHeartRateZoneTime? = null,

    /** The plan this session was logged against, when it still exists and can be read. */
    val linkedPlan: PlannedExerciseData? = null,

    /** The run's dynamics from a watch's motion sensors (OpenWatch); null for most sessions. */
    val runDynamics: ActivityRunDynamics? = null,

    /** A ski workout's lifts and runs (OpenWatch's minutes); null when it is no ski workout of OpenWatch's. */
    val skiLifts: ActivitySkiLifts? = null,

    /** The VO2 max a device measured during the session or just after it; null for most sessions. */
    val vo2Max: Double? = null,

    /** The workout against the mean of the ones like it before it; null with fewer than three. */
    val comparison: WorkoutComparison? = null,

    /** A rough recovery time after the session, read after the screen has opened; null without enough earlier sessions. */
    val recoveryTime: RecoveryTimeEstimate? = null,

    /** What the workout's own data says, a few plain observations. */
    val insights: List<WorkoutInsight> = emptyList(),

    /** The recording setting a saved route's breaks are found by again; null, off, draws one line. */
    val routeGapMeters: Int? = ActivityRecordingPreferences.DefaultRouteGapMeters,

    val error: ScreenError? = null,
)

@HiltViewModel
internal class ActivityDetailViewModel @Inject constructor(
    private val repository: ActivityRepository,
    private val heartRepository: HeartRepository? = null,
    private val markerRepository: ActivityMarkerRepository? = null,
    private val bodyProfilePreferences: BodyProfilePreferences,
    private val calibrationPreferences: BodyEnergyCalibrationPreferences,
    private val splitPreferences: ActivitySplitPreferences,
    private val chartPreferences: ActivityChartPreferences,
    private val coMapsNavigationRepository: CoMapsNavigationRepository? = null,
    private val runDynamicsRepository: RunDynamicsRepository? = null,
    private val observationRepository: ObservationRepository? = null,
    private val vitalsRepository: VitalsRepository? = null,
    private val mirrorSync: MirrorSync? = null,
    private val recordingPreferences: RecordingPreferences? = null,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    /** The workout the route opened. Blank when it named none: the not-found state. */
    private val activityId: String = savedStateHandle[ACTIVITY_DETAIL_ID_ARG] ?: ""

    private val _uiState = MutableStateFlow(ActivityDetailUiState())
    val uiState: StateFlow<ActivityDetailUiState> = _uiState.asStateFlow()
    private val loadCoordinator = LoadCoordinator()
    private var comparisonJob: Job? = null
    private var recoveryJob: Job? = null

    init {
        load()
        observeSplitDistance()
        observeHeldBackRoute()
    }

    /** A route Health Connect held back is read again once the app is on screen with the grant: show it then. */
    private fun observeHeldBackRoute() {
        val sync = mirrorSync ?: return
        viewModelScope.launch {
            sync.dataChanged.collect {
                if (_uiState.value.workout?.route?.status == ExerciseRouteStatus.CONSENT_REQUIRED) load()
            }
        }
    }

    fun load() {
        if (activityId.isBlank()) {
            _uiState.value = ActivityDetailUiState(
                isLoading = false,
                error = ScreenError.MissingArgument,
            )
            return
        }

        loadCoordinator.launch(viewModelScope) load@{
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            runCatchingCancellable { loadDetail() }
                .onSuccess { loaded ->
                    if (!isCurrent) return@load
                    _uiState.value = loaded
                    loaded.workout?.let {
                        launchComparison(it)
                        launchRecoveryTime(it, loaded.heartRateRecovery)
                    }
                }
                .onFailure {
                    if (!isCurrent) return@load
                    _uiState.value = ActivityDetailUiState(
                        isLoading = false,
                        error = it.toScreenError(R.string.screen_error_load_activity),
                    )
                }
        }
    }

    /** The session first. The reads that hang on it then run together. */
    private suspend fun loadDetail(): ActivityDetailUiState {
        val splitDistanceMeters = currentSplitDistanceMeters()
        val workout = repository.loadWorkout(activityId)
            ?: return ActivityDetailUiState(isLoading = false, error = ScreenError.NotFound)
                .withSplitsCutAt(splitDistanceMeters)
        return coroutineScope {
            // Speed, cadence, power, markers and recovery degrade to empty on failure.
            // The session and the heart-rate read do not.
            val heartRateSamples = async {
                heartRepository?.loadHeartRateSamples(workout.startTime, workout.endTime).orEmpty()
            }
            val speedSamples = async {
                runCatchingCancellable {
                    repository.loadSpeedSamples(workout.startTime, workout.endTime)
                }.getOrDefault(emptyList())
            }
            val cadenceSamples = async {
                runCatchingCancellable {
                    repository.loadActivityCadenceSamples(workout.startTime, workout.endTime)
                }.getOrDefault(emptyList())
            }
            val powerSamples = async {
                runCatchingCancellable {
                    repository.loadPowerSamples(workout.startTime, workout.endTime)
                }.getOrDefault(emptyList())
            }
            val extras = async {
                if (markerRepository == null && coMapsNavigationRepository == null) emptyList()
                else runCatchingCancellable { repository.workoutIds(workout.id) }.getOrNull().orEmpty()
            }
            val markers = async {
                runCatchingCancellable {
                    extraKeys(workout, extras.await()).firstNotNullOfOrNull { id ->
                        markerRepository?.markersForActivity(id)?.takeIf { it.isNotEmpty() }
                    }
                }.getOrNull().orEmpty()
            }
            val coMapsSamples = async(dispatchers.io) {
                runCatchingCancellable {
                    extraKeys(workout, extras.await()).firstNotNullOfOrNull { id ->
                        coMapsNavigationRepository?.loadSamples(id)?.takeIf { it.isNotEmpty() }
                    }
                }.getOrNull().orEmpty()
            }
            // One read of the observed maximum serves the zones and the recovery.
            val zoneHeartRates = async {
                runCatchingCancellable { loadZoneHeartRates(workout) }.getOrNull() ?: ZoneHeartRates()
            }
            val heartRateRecovery = async {
                runCatchingCancellable {
                    loadHeartRateRecovery(workout, zoneHeartRates.await().observedMaxBpm)
                }.getOrNull()
            }
            val runDynamics = async(dispatchers.io) {
                runDynamicsRepository?.let { repo ->
                    runCatchingCancellable { loadActivityRunDynamics(repo, workout.startTime, workout.endTime) }.getOrNull()
                }
            }
            val skiLifts = async(dispatchers.io) {
                observationRepository?.let { repo ->
                    runCatchingCancellable {
                        loadActivitySkiLifts(repo, workout.exerciseType, workout.source, workout.startTime, workout.endTime, workout.notes)
                            ?.let { withSkiRunRecovery(it, workout) }
                    }.getOrNull()
                }
            }
            val vo2Max = async {
                vitalsRepository?.let { repo -> runCatchingCancellable { loadSessionVo2Max(repo, workout) }.getOrNull() }
            }
            val linkedPlan = async {
                workout.plannedExerciseSessionId?.let { planId ->
                    runCatchingCancellable { repository.loadPlannedWorkout(planId) }.getOrNull()
                }
            }
            val heartRate = heartRateSamples.await()
            val speed = speedSamples.await()
            val cadence = cadenceSamples.await()
            val power = powerSamples.await()
            val loadedMarkers = markers.await()
            val loadedCoMapsSamples = coMapsSamples.await()
            val recovery = heartRateRecovery.await()
            val profile = bodyProfilePreferences.bodyProfile()
            val calibration = calibrationPreferences.bodyEnergyCalibration().normalized()
            val plan = linkedPlan.await()
            // Backfill, height profile and splits walk every sample.
            withContext(dispatchers.default) {
                val backfilledWorkout = workout.withSampleBackfilledMetrics(
                    heartRateSamples = heartRate,
                    speedSamples = speed,
                    cadenceSamples = cadence,
                )
                val zoneTime = heartRateZoneTime(heartRate, profile, calibration, zoneHeartRates.await())
                ActivityDetailUiState(
                    isLoading = false,
                    workout = backfilledWorkout,
                    heartRateSamples = heartRate,
                    speedSamples = speed,
                    cadenceSamples = cadence,
                    powerSamples = power,
                    markers = loadedMarkers,
                    coMapsSamples = loadedCoMapsSamples,
                    elevationSamples = elevationProfile(backfilledWorkout.route),
                    heartRateRecovery = recovery,
                    heartRateZones = zoneTime,
                    linkedPlan = plan,
                    runDynamics = runDynamics.await(),
                    skiLifts = skiLifts.await(),
                    vo2Max = vo2Max.await(),
                    routeGapMeters = currentRouteGapMeters(),
                ).withSplitsCutAt(splitDistanceMeters)
            }
        }
    }

    /**
     * The VO2 max read in the session or within [VO2_MAX_AFTER] of its end, the one closest to the end: a watch
     * writes it as the workout ends. One read after a later workout began is that workout's, not this one's.
     */
    private suspend fun loadSessionVo2Max(repo: VitalsRepository, workout: ExerciseData): Double? {
        val zone = ZoneId.systemDefault()
        val until = workout.endTime.plus(VO2_MAX_AFTER)
        val lastDay = until.atZone(zone).toLocalDate()
        val reading = repo.loadVo2Max(workout.startTime.atZone(zone).toLocalDate(), lastDay)
            .filter { !it.time.isBefore(workout.startTime) && !it.time.isAfter(until) }
            .minByOrNull { Duration.between(workout.endTime, it.time).abs() }
            ?: return null
        val isLaterWorkouts = reading.time.isAfter(workout.endTime) &&
            repository.loadWorkouts(workout.endTime.atZone(zone).toLocalDate(), lastDay)
                .any { !it.startTime.isBefore(workout.endTime) && it.startTime.isBefore(reading.time) }
        return reading.vo2MaxMlPerKgPerMin.takeUnless { isLaterWorkouts }
    }

    /**
     * The comparison with the usual workout, after the screen has opened: it reads each earlier
     * workout's figures, which takes seconds the screen should not wait for. A failure leaves
     * the screen as it is, without the comparison; a new load cancels the one still running.
     */
    private fun launchComparison(workout: ExerciseData) {
        comparisonJob?.cancel()
        comparisonJob = viewModelScope.launch {
            val comparison = runCatchingCancellable {
                compareWithUsual(workout, loadComparableWorkouts(workout))
            }.getOrNull() ?: return@launch
            _uiState.update { current ->
                if (current.workout?.id != workout.id) current else current.copy(comparison = comparison).withInsights()
            }
        }
    }

    /**
     * The recovery time after [workout], after the screen has opened: it reads the heart rate of the last
     * four weeks. A failure leaves the screen without it; a new load cancels the one still running.
     */
    private fun launchRecoveryTime(workout: ExerciseData, recovery: HeartRateRecoveryReading?) {
        recoveryJob?.cancel()
        recoveryJob = viewModelScope.launch {
            val estimate = runCatchingCancellable { loadRecoveryTime(workout, recovery) }.getOrNull() ?: return@launch
            _uiState.update { current ->
                if (current.workout?.id != workout.id) current else current.copy(recoveryTime = estimate)
            }
        }
    }

    private suspend fun loadRecoveryTime(workout: ExerciseData, recovery: HeartRateRecoveryReading?): RecoveryTimeEstimate? =
        coroutineScope {
            val heartRepository = heartRepository ?: return@coroutineScope null
            val zone = ZoneId.systemDefault()
            val day = workout.startTime.atZone(zone).toLocalDate()
            val start = day.recoveryLookbackStart()
            val earlier = async {
                repository.loadWorkouts(start, day).filter { it.id != workout.id && it.endTime <= workout.startTime }
            }
            val samples = async { heartRepository.loadHeartRateSamples(start.atStartOfDay(zone).toInstant(), workout.endTime) }
            val restingDays = async { heartRepository.loadDailyRestingHR(start, day) }
            val zoneRates = loadZoneHeartRates(workout)
            val profile = bodyProfilePreferences.bodyProfile()
            val resting = restingDays.await()
            val baseline = resting.filter { it.date != day }.map { it.bpm }.lowerMedianOrNull()
            val today = resting.firstOrNull { it.date == day }?.bpm
            val restingBpm = zoneRates.nightRestingBpm?.toLong() ?: today ?: baseline ?: return@coroutineScope null
            val maxBpm = profile.maxHeartRateBpm?.toLong() ?: zoneRates.observedMaxBpm?.toLong() ?: return@coroutineScope null
            val inputs = RecoveryInputs(
                restingBpm = restingBpm,
                maxBpm = maxBpm,
                sex = profile.sex,
                restingDeltaPercent = if (today != null && baseline != null && baseline > 0L) {
                    (today - baseline).toDouble() / baseline * PERCENT
                } else {
                    null
                },
            )
            withContext(dispatchers.default) {
                estimateRecoveryTime(workout, earlier.await(), samples.await(), inputs, recovery, zone)
            }
        }

    /**
     * The latest workouts like [workout] before it, read the way [workout] was ([ActivityRepository.loadWorkout]),
     * so both sides of the comparison carry the same figures. The sessions alone come first, which the local copy
     * answers; a session's figures cost an aggregate each, so only the latest [COMPARISON_CANDIDATES] of its type
     * are read in full. A workout that cannot be read is left out, never the rest.
     */
    private suspend fun loadComparableWorkouts(workout: ExerciseData): List<ExerciseData> = coroutineScope {
        val zone = ZoneId.systemDefault()
        val candidates = repository.loadWorkouts(
            comparisonWindowStart(workout).atZone(zone).toLocalDate(),
            workout.startTime.atZone(zone).toLocalDate(),
        ).filter(workout::isEarlierOfType).sortedByDescending { it.startTime }.take(COMPARISON_CANDIDATES)
        candidates.map { earlier ->
            async { runCatchingCancellable { repository.loadWorkout(earlier.id) }.getOrNull() }
        }.awaitAll().filterNotNull().filter(workout::isComparable).take(COMPARED_WORKOUTS)
    }

    fun deleteActivity(onDeleted: () -> Unit = {}) {
        val workout = _uiState.value.workout ?: return
        if (!workout.isOwnEntry || workout.id.isBlank()) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isDeleting = true, error = null)
            runCatching {
                repository.deleteActivityEntry(workout.id)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(isDeleting = false, workout = null)
                onDeleted()
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isDeleting = false,
                    error = error.toScreenError(R.string.screen_error_delete_activity),
                )
            }
        }
    }

    private fun extraKeys(workout: ExerciseData, keys: List<String>) =
        (listOf(workout.id) + keys + listOfNotNull(workout.clientRecordId)).distinct()

    /** The zones' observed maximum and resting rate; nothing without a heart repository. Two aggregate reads. */
    private suspend fun loadZoneHeartRates(workout: ExerciseData): ZoneHeartRates = coroutineScope {
        val heartRepository = heartRepository ?: return@coroutineScope ZoneHeartRates()
        val observed = async { heartRepository.loadObservedMaxHeartRate(workout.endTime)?.toInt() }
        val resting = async {
            heartRepository.loadRestingHeartRate(workout.endTime.atZone(ZoneId.systemDefault()).toLocalDate())?.toInt()
        }
        ZoneHeartRates(observed.await(), resting.await())
    }

    /** The recovery reading, or null without a stop mark, in which case no read is issued. */
    private suspend fun loadHeartRateRecovery(workout: ExerciseData, observedMaxBpm: Int?): HeartRateRecoveryReading? {
        val heartRepository = heartRepository ?: return null
        val window = recoveryWindowOf(workout) ?: return null
        val samples = heartRepository.loadHeartRateSamples(window.readStart, window.readEnd)
        val profile = bodyProfilePreferences.bodyProfile()
        return calculateHeartRateRecovery(
            recoveryStart = window.recoveryStart,
            samples = samples,
            restingHeartRateBpm = profile.restingHeartRateBpm,
            ageYears = profile.ageYears(),
            // The same year-long observed maximum as the recovery screen, up to this workout.
            observedMaxHeartRateBpm = observedMaxBpm,
            explicitMaxHeartRateBpm = profile.maxHeartRateBpm,
            sex = profile.sex,
        )
    }

    /**
     * The lifts with the recovery after each run, from the heart rate over the workout and the minutes
     * after it. A failed or empty read leaves the lifts as they were: no recovery is shown, none is guessed.
     */
    private suspend fun withSkiRunRecovery(lifts: ActivitySkiLifts, workout: ExerciseData): ActivitySkiLifts {
        val summary = lifts.summary ?: return lifts
        val heartRepository = heartRepository ?: return lifts
        if (summary.runCount == 0) return lifts
        val samples = runCatchingCancellable {
            heartRepository.loadHeartRateSamples(workout.startTime, workout.endTime.plusSeconds(SKI_RECOVERY_TAIL_SECONDS))
        }.getOrNull().orEmpty()
        val estimated = bodyProfilePreferences.bodyProfile().maxHeartRateBpm == null
        return lifts.copy(recoveries = SkiRunRecovery.fromSegments(summary, samples, estimated))
    }

    /** The series the user last chose for [exerciseType]'s chart, null before they chose. */
    fun savedChartSeries(exerciseType: Int): Set<String>? = chartPreferences.activityChartSeries(exerciseType)

    fun saveChartSeries(exerciseType: Int, series: Set<String>) = chartPreferences.setActivityChartSeries(exerciseType, series)

    private fun currentSplitDistanceMeters(): Double =
        ActivitySplitDistance.normalize(
            splitPreferences.activitySplitDistanceMeters,
        )

    /** The setting as stored, so "off" stays off; the default only where nothing stores it. */
    private fun currentRouteGapMeters(): Int? =
        if (recordingPreferences != null) {
            recordingPreferences.activityRecordingPreferences().routeGapMeters
        } else {
            ActivityRecordingPreferences.DefaultRouteGapMeters
        }

    /** Re-cuts the splits when the preference changes. A state update only. */
    private fun observeSplitDistance() {
        viewModelScope.launch {
            splitPreferences.activitySplitDistanceMetersFlow.collect { meters ->
                val normalized = ActivitySplitDistance.normalize(meters)
                // Set only over the state it was cut from: when a write came between (a load, the
                // comparison), cut again from that one.
                do {
                    val state = _uiState.value
                    if (state.splitDistanceMeters == normalized && state.workout == null) return@collect
                    val recut = withContext(dispatchers.default) { state.withSplitsCutAt(normalized) }
                } while (!_uiState.compareAndSet(state, recut))
            }
        }
    }

    /** The state with its splits re-cut at [splitDistanceMeters], and the insights read from them. */
    private fun ActivityDetailUiState.withSplitsCutAt(
        splitDistanceMeters: Double,
    ): ActivityDetailUiState {
        val workout = workout ?: return copy(
            splitDistanceMeters = splitDistanceMeters,
            splits = ActivitySplits.none(),
            slowestSplitPaceSeconds = null,
            fastestSplitPaceSeconds = null,
            splitSpeedTrace = null,
        )
        val routePoints = workout.route
            .takeIf { it.status == ExerciseRouteStatus.DATA }
            ?.points
            .orEmpty()
        val splits = buildActivitySplits(
            workout = workout,
            routePoints = routePoints,
            speedSamples = speedSamples,
            heartRateSamples = heartRateSamples,
            splitDistanceMeters = splitDistanceMeters,
        )
        return copy(
            splitDistanceMeters = splitDistanceMeters,
            splits = splits,
            slowestSplitPaceSeconds = slowestSplitPaceSeconds(splits),
            fastestSplitPaceSeconds = fastestSplitPaceSeconds(splits),
            splitSpeedTrace = splitSpeedTrace(recordedSpeed = speedSamples, splits = splits),
        ).withInsights()
    }
}

/**
 * The state with its insights read again from its splits, zones and comparison. The workout is the
 * sample-backfilled one, so its cadence is there when the session's own aggregate was missing.
 */
private fun ActivityDetailUiState.withInsights(): ActivityDetailUiState {
    val workout = workout ?: return copy(insights = emptyList())
    return copy(
        insights = workoutInsights(
            // The pacing sentences and tips speak of running.
            splits = if (workout.isRun()) splits else ActivitySplits.none(),
            zoneTime = heartRateZones,
            comparison = comparison,
            runCadenceSpm = workout.averageStepsCadenceRate?.takeIf { workout.isRun() },
            impactAsymmetryPercent = runDynamics?.summary?.impactAsymmetryPercent,
        ),
    )
}

/**
 * What the zones' basis reads besides the profile: the year's observed maximum up
 * to the workout, and the resting rate of its day, which only judges whether that
 * maximum is believable. The same two inputs OpenWatch's zone sync reads.
 */
private data class ZoneHeartRates(val observedMaxBpm: Int? = null, val nightRestingBpm: Int? = null)

/** The time in each zone: on the user's own limits when set, else on the profile's basis. Null when there is neither. */
private fun heartRateZoneTime(
    samples: List<HeartRateSample>,
    profile: BodyProfile,
    calibration: BodyEnergyCalibration,
    heartRates: ZoneHeartRates,
): ActivityHeartRateZoneTime? {
    if (samples.size < 2) return null
    val manual = calibration.manualZoneThresholdsBpm.takeIf { calibration.useManualZones }
    val basis = HeartRateZoneBasis.of(
        profile,
        observedMaxBpm = heartRates.observedMaxBpm,
        nightRestingBpm = heartRates.nightRestingBpm,
    )
    val bounds = HeartRateZones.boundsOf(manual, basis) ?: return null
    return ActivityHeartRateZoneTime(bounds, HeartRateZones.timeInZones(samples, bounds.lowerBpm))
}

/** How long after a ski workout the heart rate is read, for the last run's marks. */
private const val SKI_RECOVERY_TAIL_SECONDS = 180L

private const val PERCENT = 100.0

/** How many earlier workouts like this one the comparison's mean is taken over. */
private const val COMPARED_WORKOUTS = 8

/** How many earlier workouts of the type are read in full to find [COMPARED_WORKOUTS] of a like size. */
private const val COMPARISON_CANDIDATES = 16

/** How long after a session a VO2 max still belongs to it: a watch writes it as the workout is saved. */
private val VO2_MAX_AFTER: Duration = Duration.ofMinutes(30)

private fun ExerciseData.isRun(): Boolean =
    exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING ||
        exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL
