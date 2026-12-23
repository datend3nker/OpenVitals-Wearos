package tech.mmarca.openvitals.features.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import tech.mmarca.healthcalculations.model.DatePeriod
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.OpenVitalsListRow
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen
import tech.mmarca.openvitals.ui.theme.LayoutMetrics
import tech.mmarca.openvitals.ui.theme.Spacing

private const val MinRangeLoad = 20.0
private const val MinRangeSleepMillis = 2 * 3_600_000.0
private const val MinRangeBpm = 8.0

/** The way from either planner tab to the trends. */
@Composable
internal fun TrendsRow(onClick: () -> Unit) {
    OpenVitalsListRow(
        title = stringResource(R.string.planner_trends_title),
        supporting = stringResource(R.string.planner_trends_entry_body),
        icon = Icons.AutoMirrored.Outlined.ShowChart,
        onClick = onClick,
    )
}

/**
 * The user's own records over the plan's period, one small chart each on the same dates. It only
 * shows them: nothing here says the plan caused a change. Each card opens the screen with the detail.
 */
@Composable
fun PlannerTrendsScreen(
    viewModel: PlannerTrendsViewModel,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    onOpenWeight: () -> Unit,
    onOpenLeanMass: () -> Unit,
    onOpenTrainingLoad: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenRestingHeartRate: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    WithHealthConnectFeatureScreen(
        feature = HealthConnectFeature.PLANNER_TRENDS,
        isLoading = state.trends == null,
    ) {
        val trends = state.trends ?: return@WithHealthConnectFeatureScreen
        val date = dateTimeFormatterProvider.mediumDate()
        val period = trends.period
        PlannerList {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        stringResource(
                            R.string.planner_trends_period,
                            date.format(period.start),
                            date.format(period.end),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    state.planStartedOn?.let {
                        SecondaryText(stringResource(R.string.planner_trends_plan_started, date.format(it)))
                    }
                }
            }
            item {
                TrendCard(
                    title = stringResource(R.string.metric_weight),
                    reading = trends.weight,
                    period = period,
                    minRange = MinRangeKg,
                    format = { unitFormatter.bodyMass(it).text },
                    headline = { unitFormatter.bodyMass(it.last().value).text },
                    detail = { points ->
                        listOf(
                            latestText(points, date::format),
                            weightChangeText(trends.weightChangeKgPerWeek, unitFormatter),
                        )
                    },
                    onOpen = onOpenWeight,
                )
            }
            // Only a scale that measures it records lean mass: without any there is nothing to show.
            if (trends.leanMass != TrendReading.Days(emptyList())) {
                item {
                    TrendCard(
                        title = stringResource(R.string.metric_lean_mass),
                        reading = trends.leanMass,
                        period = period,
                        minRange = MinRangeKg,
                        format = { unitFormatter.bodyMass(it).text },
                        headline = { unitFormatter.bodyMass(it.last().value).text },
                        detail = { points -> listOf(latestText(points, date::format)) },
                        onOpen = onOpenLeanMass,
                    )
                }
            }
            item {
                val load: @Composable (Double) -> String = { unitFormatter.count(it.roundToInt()) }
                TrendCard(
                    title = stringResource(R.string.planner_trends_load),
                    reading = trends.trainingLoad,
                    period = period,
                    minRange = MinRangeLoad,
                    format = load,
                    headline = { load(it.last().value) },
                    detail = { points ->
                        listOf(
                            stringResource(
                                R.string.planner_trends_load_value,
                                stringResource(R.string.metric_cardio_load),
                                date.format(points.last().date),
                            ),
                        )
                    },
                    emptyText = stringResource(R.string.planner_trends_load_no_data),
                    onOpen = onOpenTrainingLoad,
                )
            }
            item {
                val sleep: @Composable (Double) -> String = { unitFormatter.duration(it.roundToLong()) }
                TrendCard(
                    title = stringResource(R.string.metric_sleep),
                    reading = trends.sleepMillis,
                    period = period,
                    minRange = MinRangeSleepMillis,
                    format = sleep,
                    headline = { points -> sleep(remember(points) { points.map { it.value }.average() }) },
                    detail = { points ->
                        listOf(pluralStringResource(R.plurals.planner_trends_nights, points.size, points.size))
                    },
                    onOpen = onOpenSleep,
                )
            }
            item {
                val bpm: @Composable (Double) -> String = { unitFormatter.heartRate(it.roundToLong()).text }
                TrendCard(
                    title = stringResource(R.string.metric_resting_heart_rate),
                    reading = trends.restingHeartRate,
                    period = period,
                    minRange = MinRangeBpm,
                    format = bpm,
                    headline = { points -> bpm(remember(points) { points.map { it.value }.average() }) },
                    detail = { points ->
                        listOf(pluralStringResource(R.plurals.planner_trends_days, points.size, points.size))
                    },
                    onOpen = onOpenRestingHeartRate,
                )
            }
            item { NoteRow(stringResource(R.string.planner_trends_note)) }
        }
    }
}

@Composable
private fun latestText(points: List<TrendPoint>, format: (LocalDate) -> String): String =
    stringResource(R.string.planner_weight_latest, format(points.last().date))

/** One trend: its headline value, what that value is, the line, and the span the line covers. */
@Composable
private fun TrendCard(
    title: String,
    reading: TrendReading,
    period: DatePeriod,
    minRange: Double,
    format: @Composable (Double) -> String,
    headline: @Composable (List<TrendPoint>) -> String,
    detail: @Composable (List<TrendPoint>) -> List<String>,
    onOpen: () -> Unit,
    emptyText: String = stringResource(R.string.planner_trends_no_data),
) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Column(
            modifier = Modifier.padding(LayoutMetrics.cardPadding),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
            }
            val points = (reading as? TrendReading.Days)?.points.orEmpty()
            if (points.isEmpty()) {
                SecondaryText(
                    when (reading) {
                        TrendReading.Loading -> stringResource(R.string.loading)
                        TrendReading.NotAllowed -> stringResource(R.string.planner_trends_not_allowed)
                        TrendReading.Unreadable -> stringResource(R.string.planner_trends_unreadable)
                        is TrendReading.Days -> emptyText
                    },
                )
                return@Column
            }
            Text(headline(points), style = MaterialTheme.typography.headlineSmall)
            detail(points).forEach { SecondaryText(it) }
            // One value is no line.
            if (points.size >= 2) {
                val dated = remember(points) { points.map { it.date to it.value } }
                val bounds = remember(points) { points.minOf { it.value } to points.maxOf { it.value } }
                val low = format(bounds.first)
                val high = format(bounds.second)
                DatedSparkline(
                    points = dated,
                    from = period.start,
                    to = period.end,
                    minRange = minRange,
                    description = stringResource(R.string.planner_trends_chart_description, title, low, high),
                )
                Text(
                    stringResource(R.string.planner_trends_range, low, high),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
