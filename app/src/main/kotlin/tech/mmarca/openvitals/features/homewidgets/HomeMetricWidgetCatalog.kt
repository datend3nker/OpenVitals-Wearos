package tech.mmarca.openvitals.features.homewidgets

import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId

fun DashboardWidgetId.homeMetricTitleRes(): Int = when (this) {
    DashboardWidgetId.STEPS -> R.string.metric_steps
    DashboardWidgetId.DISTANCE -> R.string.metric_distance
    DashboardWidgetId.CALORIES_OUT -> R.string.metric_calories_out
    DashboardWidgetId.ACTIVE_CALORIES -> R.string.metric_active_calories
    DashboardWidgetId.FLOORS -> R.string.metric_floors_climbed
    DashboardWidgetId.ELEVATION -> R.string.metric_elevation_gained
    DashboardWidgetId.WHEELCHAIR_PUSHES -> R.string.metric_wheelchair_pushes
    DashboardWidgetId.WORKOUT -> R.string.metric_workout
    DashboardWidgetId.SLEEP -> R.string.metric_sleep
    DashboardWidgetId.BODY_ENERGY -> R.string.metric_body_energy
    DashboardWidgetId.HYDRATION -> R.string.metric_hydration
    DashboardWidgetId.CALORIES_IN -> R.string.metric_calories_in
    DashboardWidgetId.PROTEIN -> R.string.metric_protein
    DashboardWidgetId.CARBS -> R.string.metric_carbs
    DashboardWidgetId.FAT -> R.string.metric_fat
    DashboardWidgetId.CAFFEINE -> R.string.metric_caffeine
    DashboardWidgetId.WEIGHT -> R.string.metric_weight
    DashboardWidgetId.HEIGHT -> R.string.metric_height
    DashboardWidgetId.BMI -> R.string.metric_bmi
    DashboardWidgetId.FFMI -> R.string.metric_ffmi
    DashboardWidgetId.BODY_FAT -> R.string.metric_body_fat
    DashboardWidgetId.LEAN_MASS -> R.string.metric_lean_mass
    DashboardWidgetId.BMR -> R.string.metric_bmr
    DashboardWidgetId.BONE_MASS -> R.string.metric_bone_mass
    DashboardWidgetId.BODY_WATER_MASS -> R.string.metric_body_water_mass
    DashboardWidgetId.AVG_HEART_RATE -> R.string.metric_avg_heart_rate
    DashboardWidgetId.RESTING_HEART_RATE -> R.string.metric_resting_heart_rate
    DashboardWidgetId.HRV -> R.string.metric_hrv
    DashboardWidgetId.BLOOD_PRESSURE -> R.string.metric_blood_pressure
    DashboardWidgetId.SPO2 -> R.string.metric_spo2
    DashboardWidgetId.VO2_MAX -> R.string.metric_vo2_max
    DashboardWidgetId.RESPIRATORY_RATE -> R.string.metric_respiratory_rate
    DashboardWidgetId.BODY_TEMPERATURE -> R.string.metric_body_temp
    DashboardWidgetId.BLOOD_GLUCOSE -> R.string.metric_blood_glucose
    DashboardWidgetId.SKIN_TEMPERATURE -> R.string.metric_skin_temperature
    DashboardWidgetId.WEEKLY_CARDIO_LOAD,
    DashboardWidgetId.CARDIO_LOAD -> R.string.metric_weekly_cardio_load
    DashboardWidgetId.MINDFULNESS -> R.string.metric_mindfulness
    DashboardWidgetId.CYCLE -> R.string.metric_cycle
    DashboardWidgetId.MEDICAL_RECORDS -> R.string.medical_records_title
    DashboardWidgetId.OPENWATCH -> R.string.metric_watch
    DashboardWidgetId.MEDICATIONS -> R.string.medications_title
    DashboardWidgetId.PLANNER -> R.string.screen_planner
    DashboardWidgetId.STRESS -> R.string.metric_stress
}

/** CYCLE has its own concealed-by-default widget; a placed metric tile for it keeps rendering. */
fun homeMetricWidgetCatalog(): List<DashboardWidgetId> = DashboardWidgetId.entries.filterNot { it in WithoutHomeWidget }

private val WithoutHomeWidget = setOf(
    DashboardWidgetId.CARDIO_LOAD, DashboardWidgetId.CAFFEINE, DashboardWidgetId.CYCLE, DashboardWidgetId.MEDICAL_RECORDS,
    DashboardWidgetId.MEDICATIONS, DashboardWidgetId.PLANNER, DashboardWidgetId.STRESS,
)
