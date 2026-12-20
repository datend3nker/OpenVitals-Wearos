package tech.mmarca.openvitals.features.activity

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import tech.mmarca.healthcalculations.insights.HeartRateRecoveryIssue
import tech.mmarca.healthcalculations.insights.HeartRateRecoveryReason
import tech.mmarca.openvitals.R

/** The one-line reason a recovery reading is not usable, as a plain sentence. */
@Composable
internal fun HeartRateRecoveryReason.label(): String = stringResource(
    when (this) {
        HeartRateRecoveryReason.NO_HEART_RATE_AT_STOP -> R.string.heart_rate_recovery_reason_no_hr_at_stop
        HeartRateRecoveryReason.NO_HEART_RATE_AFTER_STOP -> R.string.heart_rate_recovery_reason_no_hr_after_stop
        HeartRateRecoveryReason.STILL_MOVING -> R.string.heart_rate_recovery_reason_still_moving
        HeartRateRecoveryReason.EASED_OFF_BEFORE_STOP -> R.string.heart_rate_recovery_reason_eased_off
        HeartRateRecoveryReason.NO_HEART_RATE_AT_MARKS -> R.string.heart_rate_recovery_reason_no_hr_at_marks
        HeartRateRecoveryReason.EFFORT_TOO_LOW -> R.string.heart_rate_recovery_reason_effort_low
        HeartRateRecoveryReason.NO_ONE_MINUTE_VALUE -> R.string.heart_rate_recovery_reason_no_one_minute
    },
)

/** The issue whose own explanation says what the reason's label already says. */
internal fun HeartRateRecoveryReason.issue(): HeartRateRecoveryIssue? = when (this) {
    HeartRateRecoveryReason.NO_HEART_RATE_AFTER_STOP -> HeartRateRecoveryIssue.NO_RECOVERY_SAMPLES
    HeartRateRecoveryReason.STILL_MOVING -> HeartRateRecoveryIssue.HEART_RATE_DID_NOT_FALL
    HeartRateRecoveryReason.EASED_OFF_BEFORE_STOP -> HeartRateRecoveryIssue.COOLDOWN_BEFORE_STOP
    HeartRateRecoveryReason.EFFORT_TOO_LOW -> HeartRateRecoveryIssue.SUBMAXIMAL_EFFORT
    else -> null
}
