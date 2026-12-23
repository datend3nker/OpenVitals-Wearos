package tech.mmarca.openvitals.features.planner

import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.CollapsibleSectionCard
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton

/** A statement and the paper behind it. */
internal data class SourcedNote(@param:StringRes val text: Int, val source: String, val doi: String)

internal val FastingSources = listOf(
    SourcedNote(R.string.planner_why_fasting_no_better, "Semnani-Azad et al., BMJ 2025", "10.1136/bmj-2024-082007"),
    SourcedNote(R.string.planner_why_fasting_short_window, "Chen et al., Diabetes Metab Syndr 2025", "10.1016/j.dsx.2025.103278"),
    SourcedNote(R.string.planner_why_five_two, "Harvie et al., Int J Obes 2011", "10.1038/ijo.2010.171"),
)

internal val DietSources = listOf(
    SourcedNote(R.string.planner_why_energy, "Mifflin et al., Am J Clin Nutr 1990", "10.1093/ajcn/51.2.241"),
    SourcedNote(R.string.planner_why_adaptive, "Hall et al., Lancet 2011", "10.1016/S0140-6736(11)60812-X"),
    SourcedNote(R.string.planner_why_rate, "Helms et al., J Int Soc Sports Nutr 2014", "10.1186/1550-2783-11-20"),
    SourcedNote(R.string.planner_why_protein, "Morton et al., Br J Sports Med 2018", "10.1136/bjsports-2017-097608"),
    SourcedNote(R.string.planner_why_fibre, "Reynolds et al., Lancet 2019", "10.1016/S0140-6736(18)31809-9"),
    SourcedNote(R.string.planner_why_availability, "Mountjoy et al., Br J Sports Med 2023", "10.1136/bjsports-2023-106994"),
)

/** Closed by default: the sources are there for whoever asks, not in everyone's way. */
@Composable
internal fun SourcesCard(notes: List<SourcedNote>) {
    val context = LocalContext.current
    CollapsibleSectionCard(title = stringResource(R.string.planner_why_title)) {
        notes.forEach { note ->
            Text(
                stringResource(note.text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OpenVitalsTextButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, "https://doi.org/${note.doi}".toUri()))
                    }
                },
            ) {
                Text(note.source)
            }
        }
    }
}
