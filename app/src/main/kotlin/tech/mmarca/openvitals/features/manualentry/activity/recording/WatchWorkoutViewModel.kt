package tech.mmarca.openvitals.features.manualentry.activity.recording

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tech.mmarca.openlink.OpenLinkDevice
import tech.mmarca.openlink.OpenLinkLiveMetrics
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.ExerciseRouteStatus
import tech.mmarca.healthcalculations.model.withRouteDistance
import tech.mmarca.openlink.OpenLinkRecordingFeature
import tech.mmarca.openlink.OpenLinkRecordingPhase
import tech.mmarca.openlink.OpenLinkShadow
import kotlinx.coroutines.withContext
import tech.mmarca.openvitals.core.performance.DispatcherProvider
import tech.mmarca.openvitals.core.performance.runCatchingCancellable
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.openwatch.OpenWatchRecordedWorkout
import tech.mmarca.openvitals.openwatch.ShadowTargetUnit
import tech.mmarca.openvitals.openwatch.WatchLiveState
import tech.mmarca.openvitals.openwatch.hasShadowRoute
import tech.mmarca.openvitals.openwatch.offers
import tech.mmarca.openvitals.openwatch.shadowOf
import tech.mmarca.openvitals.openwatch.withTarget
import tech.mmarca.openvitals.openwatch.WatchWorkoutState
import tech.mmarca.openvitals.openwatch.recordingDeviceFor
import tech.mmarca.openvitals.openwatch.watchLiveState

/** The earlier workout a watch workout is to be run against, as the start screen chooses it. */
internal data class ShadowSetupState(
    val exerciseType: Int = 0,
    /** Null while the list loads. */
    val candidates: List<ExerciseData>? = null,
    /** Earlier workouts of the sport have a route this app may not read. */
    val routesWithheld: Boolean = false,
    val selected: OpenLinkShadow? = null,
    val unit: ShadowTargetUnit = ShadowTargetUnit.PERCENT,
    val amount: String = "",
    /** The picked workout is still being read; a start waits for it. */
    val loading: Boolean = false,
    /** The workout picked last has no route a shadow can use. */
    val unusable: Boolean = false,
)

/** The workout a watch records for OpenVitals, for the activity screen: its state, and the offer to start one. */
@HiltViewModel
class WatchWorkoutViewModel @Inject constructor(
    private val workout: OpenWatchRecordedWorkout,
    private val activities: ActivityRepository,
    private val heart: HeartRepository,
    private val bodyProfile: BodyProfilePreferences,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _shadow = MutableStateFlow(ShadowSetupState())
    internal val shadow: StateFlow<ShadowSetupState> = _shadow.asStateFlow()

    /** Reads the picked workout; a new pick or another sport cancels it, so the latest choice stands. */
    private var building: Job? = null

    /** The earlier workouts of [exerciseType] to choose from, the newest first; another sport drops the choice. */
    fun loadShadowCandidates(exerciseType: Int, today: LocalDate = LocalDate.now()) {
        if (_shadow.value.exerciseType != exerciseType) {
            building?.cancel()
            _shadow.value = ShadowSetupState(exerciseType = exerciseType)
        }
        viewModelScope.launch {
            val found = runCatchingCancellable { activities.loadWorkouts(today.minusDays(SHADOW_DAYS), today) }.getOrDefault(emptyList())
                .filter { it.exerciseType == exerciseType }
                .sortedByDescending { it.startTime }
            _shadow.update { state ->
                if (state.exerciseType != exerciseType) return@update state
                state.copy(
                    candidates = found.filter { it.hasShadowRoute }.take(SHADOW_CHOICES).map { it.withRouteDistance() },
                    routesWithheld = found.any { it.route.status == ExerciseRouteStatus.CONSENT_REQUIRED },
                )
            }
        }
    }

    /** Takes the workout [id] as the shadow; null runs without one. */
    fun selectShadow(id: String?) {
        building?.cancel()
        _shadow.update { it.copy(selected = null, loading = id != null, unusable = false) }
        if (id == null) return
        building = viewModelScope.launch {
            val built = runCatchingCancellable {
                activities.loadWorkout(id)?.let { full ->
                    val beats = runCatchingCancellable { heart.loadHeartRateSamples(full.startTime, full.endTime) }.getOrDefault(emptyList())
                    // Only the readings of whoever recorded the workout are taken to be its heart rate.
                    val weightKg = bodyProfile.bodyProfile().weightKg
                    // A long route takes a while to work through: not on the main thread.
                    withContext(dispatchers.default) { shadowOf(full, beats.filter { it.source == full.source }, weightKg) }
                }
            }.getOrNull()
            _shadow.update { it.copy(selected = built, loading = false, unusable = built == null) }
        }
    }

    internal fun setShadowTarget(unit: ShadowTargetUnit, amount: String) {
        val digits = amount.filter(Char::isDigit).take(3)
        // What the field shows is what is sent: a percentage ends at the contract's maximum.
        val shown = if (unit == ShadowTargetUnit.PERCENT && (digits.toIntOrNull() ?: 0) > OpenLinkShadow.MAX_IMPROVEMENT_PERCENT) {
            OpenLinkShadow.MAX_IMPROVEMENT_PERCENT.toString()
        } else {
            digits
        }
        _shadow.update { it.copy(unit = unit, amount = shown) }
    }

    val state: StateFlow<WatchWorkoutState?> = workout.state
    val devices: StateFlow<List<OpenLinkDevice>> = workout.devices

    /** The last figure heard, with the session it belongs to, so a resumed collection of the same session keeps it. */
    private val lastMetrics = MutableStateFlow<Pair<String, OpenLinkLiveMetrics>?>(null)

    /**
     * The live figures of the workout held. The watch's figures are heard only while this is collected (the
     * screen collects it with its lifecycle), so a screen that is not shown costs nothing; the last figure is
     * kept for when it is shown again.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal val live: StateFlow<WatchLiveState> = flow {
        coroutineScope {
            launch {
                state.map { it?.sessionId }.distinctUntilChanged().flatMapLatest { session ->
                    if (session == null) emptyFlow() else workout.metrics(session).map { session to it }
                }.collect { lastMetrics.value = it }
            }
            val zoneBounds = workout.zoneBounds()
            emitAll(
                combine(state, devices, lastMetrics) { held, devices, metrics ->
                    watchLiveState(
                        metrics = metrics?.takeIf { held != null && it.first == held.sessionId }?.second,
                        phase = held?.phase ?: OpenLinkRecordingPhase.STARTING,
                        device = held?.let { h -> devices.firstOrNull { it.id == h.deviceId } },
                        zoneBounds = zoneBounds,
                    )
                },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), WatchLiveState())

    var phoneGps: Boolean
        get() = workout.phoneGps
        set(value) { workout.phoneGps = value }

    fun deviceFor(devices: List<OpenLinkDevice>, exerciseType: Int): OpenLinkDevice? = recordingDeviceFor(devices, exerciseType)

    /** A chosen shadow of this sport goes with the start, and takes the place of a plan's goal. */
    fun start(deviceId: String, exerciseType: Int, goal: String? = null) {
        val setup = _shadow.value
        val device = devices.value.firstOrNull { it.id == deviceId }
        val against = setup.selected
            ?.takeIf { setup.exerciseType == exerciseType && device.offers(OpenLinkRecordingFeature.SHADOW) }
            ?.withTarget(setup.unit, setup.amount.toIntOrNull() ?: 0)
        workout.start(deviceId, exerciseType, goal.takeIf { against == null }, against)
    }
    fun pause() = workout.pause()
    fun resume() = workout.resume()
    fun lap() = workout.lap()
    fun finish() = workout.stop()
    fun done() = workout.dismiss()

    private companion object {
        const val SHADOW_DAYS = 365L
        const val SHADOW_CHOICES = 20
    }
}
