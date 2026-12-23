package tech.mmarca.openvitals.features.planner

import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.preferences.BodyProfile
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.BodyRepository
import tech.mmarca.openvitals.data.repository.contract.NutritionRepository
import tech.mmarca.openvitals.domain.model.DailyMacros
import tech.mmarca.openvitals.domain.model.WeightEntry
import tech.mmarca.openvitals.healthconnect.withStrictHealthConnectReads

/** What the planner reads from Health Connect and the body profile. */
data class PlannerHealthData(
    val profile: BodyProfile = BodyProfile(),
    val macros: List<DailyMacros> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val fatFreeMassKg: Double? = null,
    /** Null when workouts or their energy could not be read. */
    val workouts: List<ExerciseData>? = null,
    /** The body profile could not be read, so a missing weight or height may well exist. */
    val profileReadFailed: Boolean = false,
    val intakeReadFailed: Boolean = false,
    val weightReadFailed: Boolean = false,
)

interface PlannerDataSource {
    suspend fun load(declared: BodyProfile, today: LocalDate): PlannerHealthData
}

const val IntakeHistoryDays = 28L
const val WeightHistoryDays = 90L

class HealthConnectPlannerDataSource @Inject constructor(
    private val nutrition: NutritionRepository,
    private val body: BodyRepository,
    private val activity: ActivityRepository,
) : PlannerDataSource {

    override suspend fun load(declared: BodyProfile, today: LocalDate): PlannerHealthData {
        // Strict: a refused read must not pass for "nothing logged".
        suspend fun <T> read(block: suspend () -> T): T? = runCatching { withStrictHealthConnectReads { block() } }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull()

        val resolved = read { body.resolveBodyProfile(declared) }
        val profile = resolved ?: declared
        val macros = read { nutrition.loadDailyMacros(today.minusDays(IntakeHistoryDays), today) }
        val weights = read { body.loadWeightEntries(today.minusDays(WeightHistoryDays), today) }
        val leanMass = read { body.loadLatestLeanBodyMass() }
        val bodyFat = if (leanMass != null) {
            null
        } else {
            read { body.loadBodyFatEntries(today.minusDays(WeightHistoryDays), today) }
                ?.maxByOrNull { it.time }
                ?.percent
        }
        val workouts = read {
            activity.loadWorkoutsWithEnergy(today.minusDays(IntakeHistoryDays), today.minusDays(1))
        }
        val fatFree = leanMass ?: bodyFat?.let { percent ->
            profile.weightKg?.times(1.0 - percent / 100.0)
        }
        return PlannerHealthData(
            profile = profile,
            macros = macros.orEmpty(),
            weights = weights.orEmpty(),
            fatFreeMassKg = fatFree,
            workouts = workouts,
            profileReadFailed = resolved == null,
            intakeReadFailed = macros == null,
            weightReadFailed = weights == null,
        )
    }
}
