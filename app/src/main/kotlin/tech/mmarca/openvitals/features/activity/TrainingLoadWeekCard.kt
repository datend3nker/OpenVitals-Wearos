package tech.mmarca.openvitals.features.activity

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import java.util.Locale
import tech.mmarca.healthcalculations.insights.AcuteChronicLoad
import tech.mmarca.healthcalculations.insights.TrainingLoadVerdict
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.Spacing
import kotlin.math.roundToInt

/**
 * The last week's cardio load against the usual week of the last four, with a plain verdict. A
 * comparison of this week with the last weeks, not a prediction of injury.
 */
@Composable
internal fun TrainingLoadWeekCard(
    load: AcuteChronicLoad,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val verdict = load.verdict
    val accent = when (verdict) {
        TrainingLoadVerdict.SPIKE -> scheme.error
        TrainingLoadVerdict.BUILDING -> scheme.tertiary
        TrainingLoadVerdict.STEADY -> scheme.primary
        TrainingLoadVerdict.DETRAINING, null -> scheme.onSurfaceVariant
    }
    OpenVitalsCard(modifier = modifier) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.TrendingUp,
                    contentDescription = null,
                    tint = accent,
                )
                Spacer(Modifier.width(Spacing.md))
                Text(
                    text = stringResource(R.string.training_load_week_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = verdict?.let { stringResource(trainingLoadVerdictLabel(it)) }
                    ?: stringResource(R.string.training_load_week_verdict_none),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent,
            )
            Spacer(Modifier.height(Spacing.md))
            Row {
                LoadFigure(
                    label = stringResource(R.string.training_load_week_acute),
                    value = load.acuteLoad.roundToInt().toString(),
                    modifier = Modifier.weight(1f),
                )
                LoadFigure(
                    label = stringResource(R.string.training_load_week_chronic),
                    value = load.chronicWeeklyLoad.roundToInt().toString(),
                    modifier = Modifier.weight(1f),
                )
                LoadFigure(
                    label = stringResource(R.string.training_load_week_ratio),
                    value = load.ratio?.let { String.format(Locale.getDefault(), "%.2f", it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
            }
            if (verdict != null) {
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = stringResource(trainingLoadVerdictExplanation(verdict)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.training_load_week_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LoadFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

internal fun trainingLoadVerdictLabel(verdict: TrainingLoadVerdict): Int = when (verdict) {
    TrainingLoadVerdict.DETRAINING -> R.string.training_load_verdict_detraining
    TrainingLoadVerdict.STEADY -> R.string.training_load_verdict_steady
    TrainingLoadVerdict.BUILDING -> R.string.training_load_verdict_building
    TrainingLoadVerdict.SPIKE -> R.string.training_load_verdict_spike
}

private fun trainingLoadVerdictExplanation(verdict: TrainingLoadVerdict): Int = when (verdict) {
    TrainingLoadVerdict.DETRAINING -> R.string.training_load_verdict_detraining_explanation
    TrainingLoadVerdict.STEADY -> R.string.training_load_verdict_steady_explanation
    TrainingLoadVerdict.BUILDING -> R.string.training_load_verdict_building_explanation
    TrainingLoadVerdict.SPIKE -> R.string.training_load_verdict_spike_explanation
}
