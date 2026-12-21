package tech.mmarca.openvitals.features.activity

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Duration
import tech.mmarca.healthcalculations.insights.HeartRateRecoveryReading
import tech.mmarca.healthcalculations.insights.HeartRateRecoveryUnavailable
import tech.mmarca.healthcalculations.insights.SkiRunRecovery
import tech.mmarca.healthcalculations.insights.heartRateRecoveryEffortBandBpm
import tech.mmarca.healthcalculations.insights.heartRateRecoveryUnavailableFor
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.OpenVitalsCard

/** A workout shorter than this is no effort a recovery is asked of. */
private val RECOVERY_REASON_MIN_DURATION: Duration = Duration.ofMinutes(10)

/**
 * Why the detail screen has no recovery card for [workout], or null when the card is there (it says its own
 * reason), when nothing was asked of the workout (no heart rate, a short one) or when the ski card holds the
 * recovery.
 */
internal fun heartRateRecoveryCardUnavailable(
    workout: ExerciseData,
    reading: HeartRateRecoveryReading?,
    heartRateSamples: List<HeartRateSample>,
    skiRecoveries: List<SkiRunRecovery.RunRecovery>,
): HeartRateRecoveryUnavailable? {
    if (reading?.peakBpm != null) return null
    if (heartRateSamples.isEmpty()) return null
    if (Duration.between(workout.startTime, workout.endTime) < RECOVERY_REASON_MIN_DURATION) return null
    if (skiRecoveries.any { it.isUsable }) return null
    return heartRateRecoveryUnavailableFor(workout, reading)
}

/** The recovery card's stand-in when there is none: the reason and nothing else. */
@Composable
internal fun HeartRateRecoveryUnavailableCard(
    reason: HeartRateRecoveryUnavailable,
    maxHeartRateEstimated: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    OpenVitalsCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.TrendingDown,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.heart_rate_recovery_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = reason.label(maxHeartRateEstimated),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

/** The reason as a plain sentence; the light-effort one names the band the peak must be within. */
@Composable
internal fun HeartRateRecoveryUnavailable.label(maxHeartRateEstimated: Boolean): String = when (this) {
    HeartRateRecoveryUnavailable.NO_STOP_DETECTED -> stringResource(R.string.heart_rate_recovery_reason_no_stop)
    HeartRateRecoveryUnavailable.NO_HEART_RATE_AT_STOP -> stringResource(R.string.heart_rate_recovery_reason_no_hr_at_stop)
    HeartRateRecoveryUnavailable.NO_HEART_RATE_AFTER_STOP -> stringResource(R.string.heart_rate_recovery_reason_no_hr_after_stop)
    HeartRateRecoveryUnavailable.STILL_MOVING -> stringResource(R.string.heart_rate_recovery_reason_still_moving)
    HeartRateRecoveryUnavailable.EASED_OFF_BEFORE_STOP -> stringResource(R.string.heart_rate_recovery_reason_eased_off)
    HeartRateRecoveryUnavailable.NO_HEART_RATE_AT_MARKS -> stringResource(R.string.heart_rate_recovery_reason_no_hr_at_marks)
    HeartRateRecoveryUnavailable.EFFORT_TOO_LOW -> stringResource(
        R.string.heart_rate_recovery_reason_effort_low_band,
        heartRateRecoveryEffortBandBpm(maxHeartRateEstimated),
    )
    HeartRateRecoveryUnavailable.NO_ONE_MINUTE_VALUE -> stringResource(R.string.heart_rate_recovery_reason_no_one_minute)
}

/** Why a ski run has no drop to show. */
@Composable
internal fun SkiRunRecovery.Unavailable.label(): String = stringResource(
    when (this) {
        SkiRunRecovery.Unavailable.NO_HEART_RATE_AT_RUN_END -> R.string.activity_ski_recovery_why_no_hr
        SkiRunRecovery.Unavailable.NO_LIFT_FOLLOWED -> R.string.activity_ski_recovery_why_no_lift
        SkiRunRecovery.Unavailable.LIFT_TOO_SHORT -> R.string.activity_ski_recovery_why_lift_short
        SkiRunRecovery.Unavailable.HEART_RATE_ROSE -> R.string.activity_ski_recovery_why_rose
        SkiRunRecovery.Unavailable.NO_HEART_RATE_AT_ONE_MINUTE -> R.string.activity_ski_recovery_why_no_sample
    },
)
