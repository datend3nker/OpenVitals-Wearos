package tech.mmarca.openvitals.features.dashboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.DisplayValue
import tech.mmarca.openvitals.domain.medication.DoseStanding
import tech.mmarca.openvitals.domain.preferences.DashboardWidgetSize
import tech.mmarca.openvitals.features.medications.MedicationsTileDisplay
import tech.mmarca.openvitals.features.medications.MedicationsTileDose
import tech.mmarca.openvitals.features.medications.labelRes

/**
 * The medications tile. Small, it is one figure and what it is: the doses not logged, in the
 * colour of something missed; else the time of the next dose; else how many were taken today.
 * Given more room it lists today's doses with how each stands: the tall and the wide tile from
 * the first one still open, the large one the whole day. The dashboard is inside the app, so the
 * names show here, as they never do on the home-screen widget.
 */
internal fun MutableList<DashboardWidgetSpec>.addMedicationsTile(
    model: DashboardWidgetDisplayModel,
    title: String,
    meta: DashboardWidgetMeta,
    onClick: (() -> Unit)?,
) {
    add(
        DashboardWidgetSpec(model.id, title) { modifier, size ->
            val tile = model.medications
            val subtitle = tileSubtitle(tile)
            val subtitleColor = if (tile?.hasUnlogged == true) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            val value = model.value ?: DisplayValue("", "")
            val formatters = remember { DateTimeFormatterProvider() }
            if (tile == null || tile.doses.isEmpty() || size == DashboardWidgetSize.SMALL) {
                DashboardPillWidget(
                    title = title,
                    value = value,
                    icon = meta.icon,
                    accentColor = meta.accentColor,
                    subtitle = subtitle,
                    subtitleColor = subtitleColor,
                    modifier = modifier,
                    onClick = onClick,
                )
            } else {
                DashboardLinesTile(
                    title = title,
                    value = value.text,
                    subtitle = subtitle,
                    subtitleColor = subtitleColor,
                    icon = meta.icon,
                    accentColor = meta.accentColor,
                    lines = tile.listedFor(size).map { it.tileLine(formatters) },
                    modifier = modifier,
                    onClick = onClick,
                )
            }
        },
    )
}

@Composable
private fun tileSubtitle(tile: MedicationsTileDisplay?): String = when {
    tile?.hasUnlogged == true -> stringResource(R.string.medications_not_logged)
    tile?.nextDose != null && tile.nextDoseTomorrow -> stringResource(R.string.medications_next_dose) + " · " + stringResource(R.string.medications_tomorrow)
    tile?.nextDose != null -> stringResource(R.string.medications_next_dose)
    else -> stringResource(R.string.medications_taken)
}

/** The large tile lists the whole day; a smaller one starts at the first dose still open, which is the one that matters. */
private fun MedicationsTileDisplay.listedFor(size: DashboardWidgetSize): List<MedicationsTileDose> {
    if (size == DashboardWidgetSize.LARGE) return doses
    val firstOpen = doses.indexOfFirst { it.isOpen }
    return if (firstOpen < 0) doses else doses.drop(firstOpen)
}

@Composable
private fun MedicationsTileDose.tileLine(formatters: DateTimeFormatterProvider): DashboardTileLine {
    val (icon, tint) = when (standing) {
        DoseStanding.TAKEN -> Icons.Filled.CheckCircle to MaterialTheme.colorScheme.primary
        DoseStanding.SKIPPED -> Icons.Outlined.Cancel to MaterialTheme.colorScheme.onSurfaceVariant
        DoseStanding.NOT_LOGGED -> Icons.Outlined.RadioButtonUnchecked to MaterialTheme.colorScheme.error
        else -> Icons.Outlined.RadioButtonUnchecked to MaterialTheme.colorScheme.onSurfaceVariant
    }
    return DashboardTileLine(icon, tint, stringResource(standing.labelRes), formatters.shortTime().format(time) + " · " + name)
}
