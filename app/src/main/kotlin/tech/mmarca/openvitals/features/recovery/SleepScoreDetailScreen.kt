package tech.mmarca.openvitals.features.recovery

import androidx.compose.material3.FilterChip
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import tech.mmarca.openvitals.ui.components.DetailRow
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.ZoneId
import kotlin.math.roundToLong
import tech.mmarca.openvitals.R
import tech.mmarca.healthcalculations.insights.SleepScoreConfidence
import tech.mmarca.healthcalculations.insights.SleepScoreEstimate
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.DisplayValue
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.ui.components.FullScreenLoading
import tech.mmarca.openvitals.ui.components.PullToRefreshBox
import tech.mmarca.openvitals.ui.components.ReferenceLinkButton
import tech.mmarca.openvitals.ui.components.ScreenErrorContent
import tech.mmarca.openvitals.ui.components.SectionHeader
import tech.mmarca.openvitals.ui.components.OpenVitalsCardHorizontalPadding
import tech.mmarca.openvitals.ui.components.OpenVitalsSectionSpacing
import tech.mmarca.openvitals.ui.components.localizedDayTitle
import tech.mmarca.openvitals.ui.theme.SleepColor
import tech.mmarca.openvitals.ui.theme.Spacing

private const val AasmSleepDurationUrl =
    "https://aasm.org/advocacy/position-statements/adult-sleep-duration-health-advisory/"
private const val NsfSleepDurationUrl =
    "https://doi.org/10.1016/j.sleh.2015.10.004"
private const val NsfSleepQualityUrl =
    "https://doi.org/10.1016/j.sleh.2016.11.006"
private const val GarminSleepScoreUrl =
    "https://www.garmin.com/en-US/blog/health/garmin-sleep-score-and-sleep-insights/"
private const val SleepHealthFrameworkUrl = "https://pubmed.ncbi.nlm.nih.gov/24470692/"
private const val SleepEfficiencyUrl = "https://www.ncbi.nlm.nih.gov/medgen/1669302"

@Composable
fun SleepScoreDetailScreen(
    viewModel: RecoveryViewModel,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    PullToRefreshBox(
        isRefreshing = state.isLoading && state.days.isNotEmpty(),
        onRefresh = { viewModel.load() },
        modifier = Modifier.fillMaxSize(),
    ) {
        when {
            state.isLoading && state.days.isEmpty() -> FullScreenLoading()
            state.error != null && state.days.isEmpty() -> ScreenErrorContent(
                state.error,
                fallbackMessage = stringResource(R.string.unknown_error),
            )
            else -> SleepScoreDetailContent(
                day = state.today,
                insights = state.insights,
                unitFormatter = unitFormatter,
                dateTimeFormatterProvider = dateTimeFormatterProvider,
                averageRating = state.averageRating,
                onRate = viewModel::rate,
                ratingFailed = state.ratingFailed,
            )
        }
    }
}

@Composable
internal fun SleepScoreDetailContent(
    day: RecoveryDay,
    insights: SleepInsights,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    averageRating: Double? = null,
    onRate: ((Int) -> Unit)? = null,
    ratingFailed: Boolean = false,
) {
    var showCalculation by rememberSaveable { mutableStateOf(false) }
    var showInsightsMore by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1080.dp),
            contentPadding = PaddingValues(vertical = Spacing.sm),
        ) {
            item {
                SleepScoreSummaryCard(
                    day = day,
                    unitFormatter = unitFormatter,
                    averageRating = averageRating,
                    onRate = onRate,
                    ratingFailed = ratingFailed,
                    modifier = detailCardModifier(),
                )
            }
            item { SectionHeader(stringResource(R.string.sleep_score_breakdown_title)) }
            item {
                SleepScoreBreakdownCard(
                    estimate = day.sleepScore,
                    unitFormatter = unitFormatter,
                    modifier = detailCardModifier(),
                )
            }
            item { SectionHeader(stringResource(R.string.sleep_score_day_numbers_title)) }
            item {
                SleepScoreFactsCard(
                    day = day,
                    insights = insights,
                    unitFormatter = unitFormatter,
                    dateTimeFormatterProvider = dateTimeFormatterProvider,
                    modifier = detailCardModifier(),
                )
            }
            item { SectionHeader(stringResource(R.string.sleep_insights_title)) }
            item {
                SleepInsightsCard(
                    insights = insights,
                    unitFormatter = unitFormatter,
                    expanded = showInsightsMore,
                    onToggleExpanded = { showInsightsMore = !showInsightsMore },
                    modifier = detailCardModifier(),
                )
            }
            item { SectionHeader(stringResource(R.string.sleep_score_calculation_title)) }
            item {
                SleepScoreExplanationCard(
                    estimate = day.sleepScore,
                    unitFormatter = unitFormatter,
                    expanded = showCalculation,
                    onToggleExpanded = { showCalculation = !showCalculation },
                    modifier = detailCardModifier(),
                )
            }
            item { SectionHeader(stringResource(R.string.references_backed_links)) }
            item { SleepScoreReferencesCard(modifier = detailCardModifier()) }
            item { Spacer(Modifier.height(Spacing.lg)) }
        }
    }
}

/** The hero: the score, in words and by how sure it is, and the morning rating when there is one. */
@Composable
private fun SleepScoreSummaryCard(
    day: RecoveryDay,
    unitFormatter: UnitFormatter,
    averageRating: Double? = null,
    onRate: ((Int) -> Unit)? = null,
    ratingFailed: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val estimate = day.sleepScore
    val verdict = sleepScoreRatingOrNull(estimate)?.let { stringResource(sleepScoreRatingLabelRes(it)) }
    val confidence = sleepScoreConfidenceLabel(estimate.confidence)
    DetailCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.DarkMode,
                contentDescription = null,
                tint = SleepColor,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = localizedDayTitle(day.date),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.recovery_sleep_score),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.width(Spacing.md))
            Text(
                text = sleepScoreDisplayValue(estimate, unitFormatter).value,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = listOfNotNull(verdict, confidence).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // A night can be rated here afterwards; without one there is only what was already rated.
        val rate = onRate?.takeIf { day.sessions.isNotEmpty() }
        if (rate != null || day.morningRating != null || averageRating != null) {
            Spacer(Modifier.height(Spacing.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.sleep_score_morning_rating),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = day.morningRating?.let { stringResource(R.string.sleep_score_morning_rating_value, it) }
                            ?: stringResource(R.string.sleep_score_morning_rating_none),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (averageRating != null) {
                        Text(
                            text = stringResource(
                                R.string.sleep_score_morning_rating_average,
                                String.format(LocalLocale.current.platformLocale, "%.1f", averageRating),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (rate != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    (1..5).forEach { rating ->
                        FilterChip(
                            selected = day.morningRating == rating,
                            onClick = { rate(rating) },
                            label = { Text(rating.toString()) },
                        )
                    }
                }
                if (ratingFailed) {
                    Text(stringResource(R.string.unknown_error), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** The three pillars as bars of points out of what each can earn, the quality pillar's parts under it. */
@Composable
private fun SleepScoreBreakdownCard(
    estimate: SleepScoreEstimate,
    unitFormatter: UnitFormatter,
    modifier: Modifier = Modifier,
) {
    DetailCard(modifier = modifier) {
        sleepScoreParts(estimate).forEachIndexed { index, part ->
            if (index > 0) Spacer(Modifier.height(if (part.isSubPart) Spacing.sm else Spacing.lg))
            SleepScorePartBar(
                part = part,
                unitFormatter = unitFormatter,
                // The efficiency's own figure rides on its bar, so it is not a second row below.
                detail = if (part.kind == SleepScorePart.Kind.EFFICIENCY) {
                    unitFormatter.percent(estimate.sleepEfficiencyPercent, 0).text
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun SleepScorePartBar(
    part: SleepScorePart,
    unitFormatter: UnitFormatter,
    detail: String? = null,
) {
    val label = stringResource(part.labelRes)
    val points = unitFormatter.decimal(part.points, 1)
    val maxPoints = unitFormatter.decimal(part.maxPoints, 0)
    val description = stringResource(R.string.sleep_score_part_cd, label, points, maxPoints) +
        detail?.let { ", $it" }.orEmpty()
    val indent = if (part.isSubPart) Spacing.lg else 0.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indent)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = if (detail != null) "$label · $detail" else label,
                style = if (part.isSubPart) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall,
                fontWeight = if (part.isSubPart) null else FontWeight.SemiBold,
                color = if (part.isSubPart) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = "$points / $maxPoints",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Spacing.sm)
                .clip(RoundedCornerShape(Spacing.xs))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(part.fraction)
                    .height(Spacing.sm)
                    .clip(RoundedCornerShape(Spacing.xs))
                    .background(SleepColor),
            )
        }
    }
}

/** The night's own figures in labelled groups; each figure appears once on this page. */
@Composable
private fun SleepScoreFactsCard(
    day: RecoveryDay,
    insights: SleepInsights,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
    modifier: Modifier = Modifier,
) {
    val estimate = day.sleepScore
    val noData = stringResource(R.string.no_data)
    DetailCard(modifier = modifier) {
        FactGroup(title = stringResource(R.string.sleep_score_group_duration), isFirst = true) {
            DetailRow(
                stringResource(R.string.sleep_score_total_sleep),
                unitFormatter.duration((estimate.sleepDurationMinutes * 60_000).roundToLong()),
            )
            DetailRow(
                stringResource(R.string.sleep_score_time_in_bed),
                unitFormatter.duration((estimate.timeInBedMinutes * 60_000).roundToLong()),
            )
            DetailRow(
                stringResource(R.string.sleep_score_waso),
                DisplayValue(unitFormatter.count(estimate.wakeAfterSleepOnsetMinutes.roundToLong()), "min").text,
            )
            estimate.durationTarget?.let { target ->
                // A personal range is rarely whole hours; the age band is, unless the debt lifted its upper limit.
                val decimals = if (insights.needSource == SleepNeedSource.AGE_BAND && estimate.sleepDebtBandExtraHours <= 0.0) 0 else 1
                DetailRow(
                    stringResource(R.string.sleep_score_duration_target),
                    "${unitFormatter.decimal(target.idealMinHours, decimals)}–${unitFormatter.decimal(target.idealMaxHours, decimals)} h",
                )
            }
            // The debt of the nights before moved the band's upper limit; say so, or a long night looks unpenalised for no reason.
            if (estimate.sleepDebtBandExtraHours > 0.0) {
                DetailRow(
                    stringResource(R.string.sleep_score_debt_band),
                    "+${unitFormatter.decimal(estimate.sleepDebtBandExtraHours, 1)} h",
                )
            }
        }
        if (estimate.deepSleepPercentOfSleep != null || estimate.remSleepPercentOfSleep != null) {
            FactGroup(title = stringResource(R.string.sleep_score_group_stages)) {
                estimate.deepSleepPercentOfSleep?.let {
                    DetailRow(stringResource(R.string.sleep_score_deep_percent), unitFormatter.percent(it, 0).text)
                }
                estimate.remSleepPercentOfSleep?.let {
                    DetailRow(stringResource(R.string.sleep_score_rem_percent), unitFormatter.percent(it, 0).text)
                }
            }
        }
        if (estimate.overnightHrvRmssdMs != null || estimate.overnightHrvBaselineRmssdMs != null) {
            FactGroup(title = stringResource(R.string.sleep_score_group_hrv)) {
                estimate.overnightHrvRmssdMs?.let {
                    DetailRow(stringResource(R.string.sleep_score_overnight_hrv), DisplayValue(unitFormatter.decimal(it, 1), "ms").text)
                }
                estimate.overnightHrvBaselineRmssdMs?.let {
                    DetailRow(stringResource(R.string.sleep_score_hrv_baseline), DisplayValue(unitFormatter.decimal(it, 1), "ms").text)
                }
            }
        }
        FactGroup(title = stringResource(R.string.sleep_score_group_schedule)) {
            DetailRow(
                stringResource(R.string.recovery_sleep_schedule),
                sleepScheduleText(day, dateTimeFormatterProvider),
            )
            DetailRow(
                stringResource(R.string.sleep_score_regularity),
                estimate.regularityDifferenceMinutes
                    ?.let { DisplayValue(unitFormatter.count(it.roundToLong()), "min").text }
                    ?: noData,
            )
        }
    }
}

@Composable
private fun FactGroup(
    title: String,
    isFirst: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!isFirst) {
        Spacer(Modifier.height(Spacing.md))
        HorizontalDivider()
        Spacer(Modifier.height(Spacing.md))
    }
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(Spacing.xs))
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs), content = content)
}

/** The method behind the score, collapsed; the figures only the method needs sit in its open view. */
@Composable
private fun SleepScoreExplanationCard(
    estimate: SleepScoreEstimate,
    unitFormatter: UnitFormatter,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DetailCard(modifier = modifier) {
        Text(
            text = stringResource(R.string.sleep_score_calculation_summary),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (expanded) {
            Spacer(Modifier.height(Spacing.lg))
            Text(
                text = stringResource(R.string.sleep_score_formula),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.sleep_score_formula_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.sleep_score_components_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.sleep_score_not_diagnostic),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.lg))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                DetailRow(
                    stringResource(R.string.sleep_score_baseline_nights),
                    unitFormatter.count(estimate.regularityBaselineNights),
                )
                DetailRow(
                    stringResource(R.string.sleep_score_stage_records),
                    unitFormatter.count(estimate.sleepStageCount),
                )
            }
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = sleepScoreDataQualityLabel(estimate),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        OpenVitalsOutlinedButton(onClick = onToggleExpanded) {
            Text(
                text = stringResource(
                    if (expanded) {
                        R.string.action_hide_calculation
                    } else {
                        R.string.action_show_calculation
                    }
                )
            )
        }
    }
}

/** Need, debt and regularity as rows; where the need comes from and the caveat sit behind "More". */
@Composable
private fun SleepInsightsCard(
    insights: SleepInsights,
    unitFormatter: UnitFormatter,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val noData = stringResource(R.string.no_data)
    DetailCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            DetailRow(
                stringResource(R.string.sleep_insights_need),
                "${unitFormatter.decimal(insights.needLowMinutes / 60.0, 1)}–" +
                    "${unitFormatter.decimal(insights.needHighMinutes / 60.0, 1)} h",
            )
            DetailRow(
                stringResource(R.string.sleep_insights_debt),
                insights.debt?.let { unitFormatter.duration((it.debtMinutes * 60_000).roundToLong()) } ?: noData,
            )
            DetailRow(
                stringResource(R.string.sleep_insights_sri),
                insights.regularity?.let { unitFormatter.decimal(it.index, 0) } ?: noData,
            )
            DetailRow(
                stringResource(R.string.sleep_insights_onset_spread),
                insights.timing?.let { DisplayValue("±" + unitFormatter.count(it.onsetSdMinutes.roundToLong()), "min").text } ?: noData,
            )
            DetailRow(
                stringResource(R.string.sleep_insights_wake_spread),
                insights.timing?.let { DisplayValue("±" + unitFormatter.count(it.wakeSdMinutes.roundToLong()), "min").text } ?: noData,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = when (insights.needSource) {
                    SleepNeedSource.STATED -> stringResource(R.string.sleep_insights_need_stated)
                    SleepNeedSource.ESTIMATED -> if (insights.confirmedFreeNights > 0) {
                        stringResource(
                            R.string.sleep_insights_need_estimated_confirmed,
                            unitFormatter.count(insights.qualifyingNights),
                            unitFormatter.count(insights.confirmedFreeNights),
                        )
                    } else {
                        stringResource(
                            R.string.sleep_insights_need_estimated,
                            unitFormatter.count(insights.qualifyingNights),
                        )
                    }
                    SleepNeedSource.AGE_BAND -> stringResource(R.string.sleep_insights_need_age_band)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.sleep_insights_caveat),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OpenVitalsTextButton(onClick = onToggleExpanded) {
            Text(stringResource(if (expanded) R.string.legend_less else R.string.legend_more))
        }
    }
}

@Composable
private fun SleepScoreReferencesCard(
    modifier: Modifier = Modifier,
) {
    DetailCard(modifier = modifier) {
        ReferenceLinkButton(
            title = stringResource(R.string.reference_garmin_sleep_score),
            url = GarminSleepScoreUrl,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        ReferenceLinkButton(
            title = stringResource(R.string.reference_nsf_sleep_duration),
            url = NsfSleepDurationUrl,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        ReferenceLinkButton(
            title = stringResource(R.string.reference_aasm_sleep_duration),
            url = AasmSleepDurationUrl,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        ReferenceLinkButton(
            title = stringResource(R.string.reference_nsf_sleep_quality),
            url = NsfSleepQualityUrl,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        ReferenceLinkButton(
            title = stringResource(R.string.reference_multidimensional_sleep_health),
            url = SleepHealthFrameworkUrl,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        ReferenceLinkButton(
            title = stringResource(R.string.reference_sleep_efficiency_definition),
            url = SleepEfficiencyUrl,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    }
}

@Composable
private fun DetailCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    OpenVitalsCard(
        modifier = modifier.fillMaxWidth(),
        ) {
        Column(
            modifier = Modifier.padding(OpenVitalsCardHorizontalPadding),
            content = content,
        )
    }
}

private fun detailCardModifier(): Modifier =
    Modifier.padding(horizontal = OpenVitalsCardHorizontalPadding, vertical = OpenVitalsSectionSpacing)

@Composable
private fun sleepScoreDisplayValue(estimate: SleepScoreEstimate, unitFormatter: UnitFormatter): DisplayValue =
    if (estimate.confidence == SleepScoreConfidence.NO_DATA) {
        DisplayValue(stringResource(R.string.no_data), "")
    } else {
        DisplayValue(unitFormatter.count(estimate.score), "")
    }

@Composable
private fun sleepScoreConfidenceLabel(confidence: SleepScoreConfidence): String =
    stringResource(
        when (confidence) {
            SleepScoreConfidence.HIGH -> R.string.sleep_score_confidence_high
            SleepScoreConfidence.MEDIUM -> R.string.sleep_score_confidence_medium
            SleepScoreConfidence.LOW -> R.string.sleep_score_confidence_low
            SleepScoreConfidence.NO_DATA -> R.string.sleep_score_confidence_no_data
        }
    )

@Composable
private fun sleepScoreDataQualityLabel(estimate: SleepScoreEstimate): String =
    when {
        estimate.confidence == SleepScoreConfidence.NO_DATA -> stringResource(R.string.sleep_score_quality_no_data)
        estimate.usesSleepStages && estimate.usesExplicitAwakeStages && estimate.usesOvernightHrv ->
            stringResource(R.string.sleep_score_quality_stage_awake_hrv)
        estimate.usesSleepStages && estimate.usesExplicitAwakeStages -> stringResource(R.string.sleep_score_quality_stage_awake)
        estimate.usesSleepStages -> stringResource(R.string.sleep_score_quality_stage_only)
        else -> stringResource(R.string.sleep_score_quality_session_only)
    }

@Composable
private fun sleepScheduleText(
    day: RecoveryDay,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
): String {
    val session = day.mainSleepSession ?: return stringResource(R.string.no_data)
    val zone = ZoneId.systemDefault()
    val formatter = dateTimeFormatterProvider.shortTime()
    val start = formatter.format(session.startTime.atZone(zone))
    val end = formatter.format(session.endTime.atZone(zone))
    return "$start - $end"
}
