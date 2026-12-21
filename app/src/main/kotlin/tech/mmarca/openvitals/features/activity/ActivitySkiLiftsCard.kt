package tech.mmarca.openvitals.features.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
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
import tech.mmarca.healthcalculations.insights.SkiRunRecovery
import tech.mmarca.healthcalculations.insights.SkiSegments
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.Spacing

/**
 * A ski workout's lifts and runs: how many, the time on lifts and the height they gained, and the
 * descent only when it is known. A heuristic from the climb and the steps per minute, said so on the card.
 */
@Composable
internal fun ActivitySkiLiftsCard(
    lifts: ActivitySkiLifts,
    unitFormatter: UnitFormatter,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val summary = lifts.summary
    OpenVitalsCard(modifier = modifier) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.TrendingUp,
                    contentDescription = null,
                    tint = scheme.primary,
                )
                Spacer(Modifier.width(Spacing.md))
                Text(
                    text = stringResource(R.string.activity_ski_lifts_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(Spacing.md))
            if (summary == null) {
                Text(
                    text = stringResource(R.string.activity_ski_lifts_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = stringResource(R.string.activity_ski_lifts_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                SkiFigures(summary, unitFormatter)
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = stringResource(R.string.activity_ski_lifts_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                SkiRunsList(summary, lifts.recoveries, unitFormatter)
                if (lifts.recoveries.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.lg))
                    SkiRunRecoveryList(lifts.recoveries)
                }
            }
        }
    }
}

/** The runs as the day's laps: each one's time, the height it dropped and the heart rate at its end. */
@Composable
private fun SkiRunsList(
    summary: SkiSegments.Summary,
    recoveries: List<SkiRunRecovery.RunRecovery>,
    unitFormatter: UnitFormatter,
) {
    val runs = summary.segments.filter { it.type == SkiSegments.Type.RUN }
    if (runs.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Spacer(Modifier.height(Spacing.lg))
    Text(
        text = stringResource(R.string.activity_ski_runs_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
    )
    runs.forEachIndexed { index, run ->
        val parts = mutableListOf(unitFormatter.duration(run.endMillis - run.startMillis))
        run.dropMetres?.let { parts += "↓ " + unitFormatter.elevation(it).text }
        recoveries.firstOrNull { it.number == index + 1 }?.peakBpm?.let {
            parts += unitFormatter.heartRate(it).text
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.activity_ski_recovery_run, index + 1),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = parts.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SkiFigures(summary: SkiSegments.Summary, unitFormatter: UnitFormatter) {
    Row {
        SkiFigure(stringResource(R.string.activity_ski_lifts_lifts), summary.liftCount.toString(), Modifier.weight(1f))
        SkiFigure(stringResource(R.string.activity_ski_lifts_runs), summary.runCount.toString(), Modifier.weight(1f))
        SkiFigure(stringResource(R.string.activity_ski_lifts_lift_time), unitFormatter.duration(summary.liftMillis), Modifier.weight(1f))
    }
    Spacer(Modifier.height(Spacing.md))
    Row {
        SkiFigure(
            stringResource(R.string.activity_ski_lifts_lift_climb),
            unitFormatter.elevation(summary.liftClimbMetres).text,
            Modifier.weight(1f),
        )
        val descent = summary.runDropMetres
        if (descent != null) {
            SkiFigure(stringResource(R.string.activity_ski_lifts_descent), unitFormatter.elevation(descent).text, Modifier.weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun SkiFigure(label: String, value: String, modifier: Modifier = Modifier) {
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

/**
 * The fall of the heart rate one minute after each run, while the wearer sits on the lift: one bar per
 * run with a usable value, and one line for the runs without. The note says what the value is not.
 */
@Composable
private fun SkiRunRecoveryList(recoveries: List<SkiRunRecovery.RunRecovery>) {
    val scheme = MaterialTheme.colorScheme
    val usable = recoveries.filter { it.isUsable }
    Text(
        text = stringResource(R.string.activity_ski_recovery_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(Spacing.sm))
    val largest = usable.maxOfOrNull { it.oneMinuteDropBpm ?: 0L }?.coerceAtLeast(1L) ?: 1L
    usable.forEach { run ->
        val drop = run.oneMinuteDropBpm ?: return@forEach
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
        ) {
            Text(
                text = stringResource(R.string.activity_ski_recovery_run, run.number),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.width(Spacing.xxxl + Spacing.huge),
            )
            Box(modifier = Modifier.weight(1f).height(Spacing.sm)) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(drop.toFloat() / largest)
                        .background(scheme.primary, MaterialTheme.shapes.extraSmall),
                )
            }
            Text(
                text = stringResource(R.string.activity_ski_recovery_drop, drop),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(Spacing.xxxl + Spacing.huge).padding(start = Spacing.sm),
            )
        }
    }
    val skipped = recoveries.size - usable.size
    if (skipped > 0) {
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = stringResource(R.string.activity_ski_recovery_skipped, skipped),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        recoveries.filter { !it.isUsable }.forEach { run ->
            val why = run.unavailable ?: return@forEach
            Text(
                text = stringResource(R.string.activity_ski_recovery_run_reason, run.number, why.label()),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(Spacing.sm))
    Text(
        text = stringResource(R.string.activity_ski_recovery_note),
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
    )
}
