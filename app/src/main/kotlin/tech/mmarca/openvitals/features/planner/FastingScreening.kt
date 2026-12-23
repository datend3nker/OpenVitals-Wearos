package tech.mmarca.openvitals.features.planner

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tech.mmarca.healthcalculations.insights.PlannerHealthAnswers
import tech.mmarca.healthcalculations.insights.PlannerScreening
import tech.mmarca.healthcalculations.insights.ScreeningLevel
import tech.mmarca.healthcalculations.insights.ScreeningReason
import tech.mmarca.healthcalculations.insights.ScreeningVerdict
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.BodyRepository
import tech.mmarca.openvitals.data.repository.contract.PlannerPreferences
import tech.mmarca.openvitals.domain.model.FastingKind
import tech.mmarca.openvitals.domain.model.PlannerSettings
import tech.mmarca.openvitals.features.planner.reminders.FastingReminderSettings
import tech.mmarca.openvitals.healthconnect.withStrictHealthConnectReads

/** Block reasons that may only mean a value is not known right now. */
private val UnknownValueReasons = setOf(
    ScreeningReason.AGE_UNKNOWN,
    ScreeningReason.BODY_SIZE_UNKNOWN,
    ScreeningReason.ABOVE_STUDIED_AGE,
)

/**
 * What a screening verdict does to the stored permission. A failed profile read never grants it,
 * and a block that only says a value is unknown never drops a running fast.
 */
fun PlannerSettings.withScreening(
    screened: PlannerHealthAnswers,
    verdict: ScreeningVerdict,
    profileReadFailed: Boolean,
): PlannerSettings {
    // Worked out from older answers: the next run is on its way.
    if (screened != answers) return this
    val blocked = verdict.level == ScreeningLevel.BLOCK
    val unknownOnly = blocked && UnknownValueReasons.containsAll(verdict.reasons)
    return when {
        !blocked -> if (profileReadFailed) this else copy(fastingAllowed = true)
        unknownOnly -> if (profileReadFailed) this else copy(fastingAllowed = false)
        else -> copy(fastingAllowed = false, activeFast = null)
    }
}

/** The one writer of [PlannerSettings.fastingAllowed], which reminders and the dashboard trust. */
interface FastingScreening {

    /** Screens again from the current answers and profile, and re-plans the reminder. */
    fun rescreenInBackground()
}

/**
 * Lives as long as the app, so a profile edited in settings counts without the planner being
 * open. Each run reads its inputs after taking the lock, so an older result never lands last.
 */
@Singleton
class FastingScreeningKeeper @Inject constructor(
    private val planner: PlannerPreferences,
    private val bodyProfile: BodyProfilePreferences,
    private val body: BodyRepository,
    private val reminders: FastingReminderSettings,
) : FastingScreening {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var watching = false

    /** Called whenever the app comes to the front. */
    fun onForeground() {
        if (!watching) {
            watching = true
            scope.launch {
                bodyProfile.bodyProfileFlow.distinctUntilChanged().collect { rescreenIfPlanned() }
            }
        } else {
            scope.launch { rescreenIfPlanned() }
        }
    }

    override fun rescreenInBackground() {
        scope.launch { rescreen() }
    }

    /** Without a fasting plan there is nothing to guard, and no Health Connect read to spend. */
    private suspend fun rescreenIfPlanned() {
        if (planner.settings.value.fasting.kind != FastingKind.NONE) rescreen()
    }

    suspend fun rescreen(today: LocalDate = LocalDate.now()) = mutex.withLock {
        val answers = planner.settings.value.answers ?: return@withLock
        val declared = bodyProfile.bodyProfile()
        val resolved = runCatching { withStrictHealthConnectReads { body.resolveBodyProfile(declared) } }
            .onFailure { if (it is CancellationException) throw it }
        val verdict = PlannerScreening.screen(answers, resolved.getOrDefault(declared), today).fasting
        planner.update { it.withScreening(answers, verdict, resolved.isFailure) }
        reminders.applyStoredConfig()
    }
}
