package tech.mmarca.openvitals.features.readiness

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.Spacing

/**
 * The pattern of the person's own recent days: the hours and weekdays whose stress stands out from
 * their usual. A description of their data, not a diagnosis.
 */
@Composable
internal fun StressPatternsCard(
    state: StressPatternsState,
    modifier: Modifier = Modifier,
) {
    if (state == StressPatternsState.Loading) return
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            Text(
                text = stringResource(R.string.stress_patterns_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.stress_patterns_caption),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.md),
            )
            when (state) {
                StressPatternsState.Loading -> Unit
                StressPatternsState.NotEnoughData -> Text(
                    text = stringResource(R.string.stress_patterns_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
                is StressPatternsState.Ready -> {
                    Text(
                        text = if (state.rows.isEmpty()) {
                            stringResource(R.string.stress_patterns_none, state.daysUsed)
                        } else {
                            stringResource(R.string.stress_patterns_basis, state.daysUsed)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    state.rows.forEach { row ->
                        Text(
                            text = stressPatternRowText(row),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = Spacing.sm),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun stressPatternRowText(row: StressPatternRow): String {
    val locale = LocalLocale.current.platformLocale
    val label = row.weekday?.getDisplayName(TextStyle.FULL, locale)
        ?: DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
            .format(LocalTime.of(row.hour ?: 0, 0))
    val points = abs(row.difference).roundToInt()
    return stringResource(
        if (row.difference < 0) R.string.stress_patterns_row_strained else R.string.stress_patterns_row_calm,
        label,
        points,
        row.days,
    )
}
