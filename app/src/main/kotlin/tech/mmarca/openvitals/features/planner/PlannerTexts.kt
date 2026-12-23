package tech.mmarca.openvitals.features.planner

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import java.time.Duration
import tech.mmarca.healthcalculations.insights.ActivityLevel
import tech.mmarca.healthcalculations.insights.BmrInput
import tech.mmarca.healthcalculations.insights.DietGoal
import tech.mmarca.healthcalculations.insights.DietWarning
import tech.mmarca.healthcalculations.insights.FastingPreset
import tech.mmarca.healthcalculations.insights.ScreeningReason
import tech.mmarca.openvitals.R

@StringRes
internal fun ScreeningReason.textRes(): Int = when (this) {
    ScreeningReason.PREGNANT -> R.string.planner_reason_pregnant
    ScreeningReason.BREASTFEEDING -> R.string.planner_reason_breastfeeding
    ScreeningReason.EATING_DISORDER_HISTORY -> R.string.planner_reason_eating_disorder
    ScreeningReason.TYPE_1_DIABETES -> R.string.planner_reason_type1
    ScreeningReason.INSULIN_OR_SULFONYLUREA -> R.string.planner_reason_insulin
    ScreeningReason.UNDER_18 -> R.string.planner_reason_under_age
    ScreeningReason.AGE_UNKNOWN -> R.string.planner_reason_age_unknown
    ScreeningReason.UNDERWEIGHT -> R.string.planner_reason_underweight
    ScreeningReason.BODY_SIZE_UNKNOWN -> R.string.planner_reason_body_size_unknown
    ScreeningReason.ABOVE_STUDIED_AGE -> R.string.planner_reason_above_age
}

/** Reasons the body profile can clear, so the screen offers the way there. */
internal val ProfileReasons = setOf(ScreeningReason.AGE_UNKNOWN, ScreeningReason.BODY_SIZE_UNKNOWN)

@StringRes
internal fun DietWarning.textRes(): Int = when (this) {
    DietWarning.RATE_CAPPED -> R.string.planner_warning_rate_capped
    DietWarning.RAISED_TO_ENERGY_FLOOR -> R.string.planner_warning_raised_to_floor
    DietWarning.BELOW_ENERGY_FLOOR -> R.string.planner_warning_below_floor
    DietWarning.RATE_ABOVE_CAP -> R.string.planner_warning_rate_above_cap
    DietWarning.DEFICIT_NOT_ADVISED -> R.string.planner_warning_deficit_not_advised
    DietWarning.LOW_ENERGY_AVAILABILITY -> R.string.planner_warning_low_availability
    DietWarning.REDUCED_ENERGY_AVAILABILITY -> R.string.planner_warning_reduced_availability
    DietWarning.PROTEIN_BELOW_REFERENCE -> R.string.planner_warning_protein_low
    DietWarning.PROTEIN_ABOVE_STUDIED -> R.string.planner_warning_protein_high
    DietWarning.FIBRE_BELOW_REFERENCE -> R.string.planner_warning_fibre_low
    DietWarning.MEASURED_FAR_FROM_FORMULA -> R.string.planner_warning_measured_far
    DietWarning.MEASURED_OUT_OF_RANGE -> R.string.planner_warning_measured_out_of_range
}

@StringRes
internal fun DietGoal.titleRes(): Int = when (this) {
    DietGoal.WEIGHT_LOSS -> R.string.planner_goal_loss
    DietGoal.MUSCLE_GAIN -> R.string.planner_goal_muscle
    DietGoal.GENERAL_HEALTH -> R.string.planner_goal_health
}

@StringRes
internal fun DietGoal.bodyRes(): Int = when (this) {
    DietGoal.WEIGHT_LOSS -> R.string.planner_goal_loss_body
    DietGoal.MUSCLE_GAIN -> R.string.planner_goal_muscle_body
    DietGoal.GENERAL_HEALTH -> R.string.planner_goal_health_body
}

@StringRes
internal fun ActivityLevel.titleRes(): Int = when (this) {
    ActivityLevel.SEDENTARY -> R.string.planner_activity_sedentary
    ActivityLevel.ACTIVE -> R.string.planner_activity_active
    ActivityLevel.VIGOROUS -> R.string.planner_activity_vigorous
}

@StringRes
internal fun BmrInput.titleRes(): Int = when (this) {
    BmrInput.WEIGHT -> R.string.planner_input_weight
    BmrInput.HEIGHT -> R.string.planner_input_height
    BmrInput.BIRTH_YEAR -> R.string.planner_input_age
    BmrInput.SEX -> R.string.planner_input_sex
}

internal fun FastingPreset.label(): String = when (this) {
    FastingPreset.TWELVE_TWELVE -> "12:12"
    FastingPreset.FOURTEEN_TEN -> "14:10"
    FastingPreset.SIXTEEN_EIGHT -> "16:8"
    FastingPreset.FIVE_TWO -> "5:2"
}

/** "5 h 20 min", or "20 min" under an hour. */
@Composable
internal fun durationText(duration: Duration): String {
    val minutes = duration.toMinutes().coerceAtLeast(0)
    return if (minutes >= 60 && minutes % 60 == 0L) {
        stringResource(R.string.planner_duration_whole_hours, (minutes / 60).toInt())
    } else if (minutes >= 60) {
        stringResource(R.string.planner_duration_hours, (minutes / 60).toInt(), (minutes % 60).toInt())
    } else {
        stringResource(R.string.planner_duration_minutes, minutes.toInt())
    }
}
