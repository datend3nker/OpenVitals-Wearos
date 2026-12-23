package tech.mmarca.openvitals.healthconnect

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord

enum class HealthConnectFeature {
    DASHBOARD,
    ACTIVITY,
    ACTIVITIES,
    CALORIES,
    SLEEP,
    HEART,
    HEART_VITALS,
    BODY,
    HYDRATION,
    CAFFEINE,
    NUTRITION,
    MINDFULNESS,
    CYCLE,
    READINESS,
    BODY_ENERGY,
    MANUAL_ENTRY,
    DATA_IMPORT,
    CSV_IMPORT,
    HEALTH_REPORT,
    WORKOUT_PLANS,
    MEDICAL_RECORDS,
    MEDICAL_RECORDS_BROWSE,
    MEDICAL_IMPORT,
    PLANNER,
    PLANNER_TRENDS,
    ;

    fun requiredReadPermissions(manager: HealthConnectManager): Set<String> = when (this) {
        DASHBOARD -> manager.minimumOnboardingPermissions
        ACTIVITY -> manager.corePermissions + manager.activityExtrasPermissions
        ACTIVITIES -> manager.corePermissions
        CALORIES -> manager.corePermissions + manager.activityExtrasPermissions
        SLEEP -> setOf(HealthPermission.getReadPermission(SleepSessionRecord::class))
        HEART -> manager.heartPermissions
        HEART_VITALS -> manager.heartPermissions + manager.vitalsPermissions
        BODY -> manager.bodyPermissions
        HYDRATION -> manager.nutritionHydrationPermissions
        CAFFEINE -> setOf(HealthPermission.getReadPermission(NutritionRecord::class))
        NUTRITION -> setOf(HealthPermission.getReadPermission(NutritionRecord::class))
        MINDFULNESS -> manager.mindfulnessPermissions
        CYCLE -> manager.cyclePermissions
        READINESS -> manager.minimumOnboardingPermissions
        BODY_ENERGY -> setOf(
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(RestingHeartRateRecord::class),
            HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(RespiratoryRateRecord::class),
        )
        // The log's grid opens with any write permission; each entry screen asks for its own.
        MANUAL_ENTRY -> emptySet()
        DATA_IMPORT -> manager.dataImportWritePermissions
        // The needed permissions are unknown until the columns are mapped.
        CSV_IMPORT -> emptySet()
        // The report builder asks for the selected metrics' reads and builds on a partial grant.
        HEALTH_REPORT -> emptySet()
        // Empty where Health Connect lacks planned exercise, so the screen shows its own state.
        WORKOUT_PLANS -> manager.plannedExercisePermissions
        // All thirteen are asked at once. The screen still renders on a partial grant.
        MEDICAL_RECORDS -> manager.medicalRecordsPermissions
        // The category and record screens: the records home asks, these do not repeat it.
        MEDICAL_RECORDS_BROWSE -> emptySet()
        // The wizard asks for write itself, before it reads anything, like the CSV import.
        MEDICAL_IMPORT -> emptySet()
        // Food and body weight, and the training the energy check subtracts.
        PLANNER -> setOf(
            HealthPermission.getReadPermission(NutritionRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(WeightRecord::class),
            HealthPermission.getReadPermission(HeightRecord::class),
            HealthPermission.getReadPermission(BodyFatRecord::class),
            HealthPermission.getReadPermission(LeanBodyMassRecord::class),
        )
        // What the trends beside the plan read. Each one refused leaves only its own trend out.
        PLANNER_TRENDS -> setOf(
            HealthPermission.getReadPermission(WeightRecord::class),
            HealthPermission.getReadPermission(LeanBodyMassRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(RestingHeartRateRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(StepsRecord::class),
            // With steps, what the cardio load counts on a day without heart rate.
            HealthPermission.getReadPermission(DistanceRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        )
    }

    fun missingReadPermissions(
        manager: HealthConnectManager,
        grantedPermissions: Set<String>,
    ): Set<String> = requiredReadPermissions(manager) - grantedPermissions

    fun hasMinimumAccess(
        manager: HealthConnectManager,
        grantedPermissions: Set<String>,
    ): Boolean = manager.minimumOnboardingPermissions.all { it in grantedPermissions }
}
