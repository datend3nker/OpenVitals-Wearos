package tech.mmarca.openvitals.features.sleep

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.HealthConnectSourceResolver

/**
 * Which app this one night comes from, when several recorded it: "Default" follows the setting
 * ([choice] null), an app takes this night alone. Shown only when more than one app has the night.
 */
@Composable
internal fun SleepNightSourcePicker(
    sources: List<String>,
    choice: String?,
    onChoose: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = (sources + listOfNotNull(choice)).distinct()
    if (options.size < 2) return
    val context = LocalContext.current.applicationContext
    val resolver = remember(context) { HealthConnectSourceResolver(context) }
    val defaultLabel = stringResource(R.string.sleep_night_source_default)
    fun label(source: String) = resolver.resolve(source).label ?: source
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.sleep_night_source_label),
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = { open = true }) {
            Text(choice?.let(::label) ?: defaultLabel)
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text(defaultLabel) },
                    onClick = { open = false; onChoose(null) },
                )
                options.forEach { source ->
                    DropdownMenuItem(
                        text = { Text(label(source)) },
                        onClick = { open = false; onChoose(source) },
                    )
                }
            }
        }
    }
}
