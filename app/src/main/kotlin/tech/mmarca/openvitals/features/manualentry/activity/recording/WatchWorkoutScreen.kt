package tech.mmarca.openvitals.features.manualentry.activity.recording

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import tech.mmarca.openvitals.openwatch.offers
import tech.mmarca.openlink.OpenLinkRecordingFeature
import tech.mmarca.openlink.OpenLinkDevice
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import tech.mmarca.openlink.OpenLinkRecordingPhase
import tech.mmarca.openlink.OpenLinkRecordingState
import tech.mmarca.openlink.OpenLinkWorkoutSummary
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.openwatch.WatchLiveState
import tech.mmarca.openvitals.openwatch.WatchWorkoutState
import tech.mmarca.openvitals.ui.components.OpenVitalsButton
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton

/** "Record on the watch" on the start screen, offered where a connected watch can record the chosen type. */
@Composable
internal fun RecordOnWatchSwitch(
    deviceName: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.watch_workout_switch_title, deviceName),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.watch_workout_switch_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** The phone's GPS for the watch's workout, offered where the watch takes it (OpenWatch's `PHONE_GPS`). */
@Composable
internal fun WatchPhoneGpsSwitch(device: OpenLinkDevice, chosen: Boolean, onChosen: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    if (!device.offers(OpenLinkRecordingFeature.PHONE_GPS)) return
    var checked by rememberSaveable { mutableStateOf(chosen) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(R.string.watch_workout_phone_gps_title), style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(R.string.watch_workout_phone_gps_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = { checked = it; onChosen(it) })
    }
}

/** An optional plan for the watch to follow ([WatchWorkoutPlan]): typed as text, with its error under it. */
@Composable
internal fun WatchWorkoutPlanField(text: String, invalid: Boolean, onTextChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = text,
        onValueChange = onTextChange,
        isError = invalid,
        label = { Text(stringResource(R.string.watch_workout_plan_label)) },
        placeholder = { Text("2km, 2x(3km@4:xx, 2km)") },
        supportingText = { Text(stringResource(if (invalid) R.string.watch_workout_plan_invalid else R.string.watch_workout_plan_hint)) },
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * A workout the watch records: where it stands, pause, resume and finish while it runs, and the
 * summary once OpenWatch reports it stopped. The workout itself is the watch's and OpenWatch's.
 */
@Composable
internal fun WatchWorkoutScreen(
    state: WatchWorkoutState,
    live: WatchLiveState,
    unitFormatter: UnitFormatter,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onLap: () -> Unit,
    onFinish: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth().padding(16.dp)) {
        // Scrolls: with the live card and a large font the controls would leave a short screen, and no parent scrolls.
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = stringResource(watchWorkoutPhaseText(state)), style = MaterialTheme.typography.titleMedium)
            if (state.lacksGps) {
                Text(
                    text = stringResource(R.string.watch_workout_running_no_gps),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (!state.phase.isOver && state.phase != OpenLinkRecordingPhase.STARTING) {
                WatchLiveCard(live = live, unitFormatter = unitFormatter)
            }
            if (!state.phase.isOver) {
                Text(
                    text = stringResource(R.string.watch_workout_running_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (state.phase) {
                OpenLinkRecordingPhase.RECORDING -> OpenVitalsOutlinedButton(onClick = onPause, modifier = Modifier.fillMaxWidth().heightIn(min = WatchTouchTarget)) {
                    Text(stringResource(R.string.action_pause))
                }
                OpenLinkRecordingPhase.PAUSED -> OpenVitalsOutlinedButton(onClick = onResume, modifier = Modifier.fillMaxWidth().heightIn(min = WatchTouchTarget)) {
                    Text(stringResource(R.string.action_resume))
                }
                else -> Unit
            }
            if (live.canLap && state.phase == OpenLinkRecordingPhase.RECORDING) {
                val nextStep = live.stepNumber != null
                val description = stringResource(if (nextStep) R.string.watch_live_next_step_cd else R.string.watch_live_lap_cd)
                OpenVitalsOutlinedButton(
                    onClick = onLap,
                    modifier = Modifier.fillMaxWidth().heightIn(min = WatchTouchTarget).semantics { contentDescription = description },
                ) {
                    Text(stringResource(if (nextStep) R.string.watch_live_next_step else R.string.watch_live_lap))
                }
            }
            if (!state.phase.isOver) {
                OpenVitalsButton(onClick = onFinish, modifier = Modifier.fillMaxWidth().heightIn(min = WatchTouchTarget)) {
                    Text(stringResource(R.string.action_finish))
                }
            }
            state.summary?.let { WatchWorkoutSummary(it, unitFormatter) }
            if (state.phase.isOver) {
                OpenVitalsButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.watch_workout_done))
                }
            }
        }
    }
}

@Composable
private fun WatchWorkoutSummary(summary: OpenLinkWorkoutSummary, unitFormatter: UnitFormatter) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = stringResource(R.string.watch_workout_summary_title), style = MaterialTheme.typography.titleSmall)
        summary.zoneSeconds.forEachIndexed { index, seconds ->
            if (seconds > 0) {
                Text(
                    text = stringResource(R.string.watch_workout_zone, index + 1, clock(seconds)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        summary.trimp?.let {
            Text(stringResource(R.string.watch_workout_trimp, it.roundToInt().toString()))
        }
        summary.heartRateRecovery1MinBpm?.let { Text(stringResource(R.string.watch_workout_hrr_1, it)) }
        summary.heartRateRecovery2MinBpm?.let { Text(stringResource(R.string.watch_workout_hrr_2, it)) }
        if (summary.phoneSegments.isNotEmpty()) {
            Text(
                text = stringResource(R.string.watch_workout_phone_segments_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp),
            )
            val time = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()) }
            summary.phoneSegments.forEach { segment ->
                val span = stringResource(
                    R.string.watch_workout_phone_segment,
                    time.format(Instant.ofEpochMilli(segment.startMillis)),
                    time.format(Instant.ofEpochMilli(segment.endMillis)),
                )
                val figures = listOfNotNull(
                    segment.distanceMeters?.let { unitFormatter.distance(it.toDouble()).text },
                    segment.ascentMeters?.takeIf { it > 0 }?.let { stringResource(R.string.watch_workout_phone_ascent, unitFormatter.elevation(it.toDouble()).text) },
                )
                Text(text = (listOf(span) + figures).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** The line for where the workout stands: the phase, and for an end the reason OpenWatch gave. */
internal fun watchWorkoutPhaseText(state: WatchWorkoutState): Int = when (state.phase) {
    OpenLinkRecordingPhase.STARTING -> R.string.watch_workout_phase_starting
    OpenLinkRecordingPhase.RECORDING -> R.string.watch_workout_phase_recording
    OpenLinkRecordingPhase.PAUSED -> R.string.watch_workout_phase_paused
    OpenLinkRecordingPhase.STOPPED -> when (state.reason) {
        OpenLinkRecordingState.REASON_STOPPED_ON_DEVICE -> R.string.watch_workout_stopped_on_watch
        OpenLinkRecordingState.REASON_HOST_STOPPED -> R.string.watch_workout_stopped_by_host
        else -> R.string.watch_workout_phase_stopped
    }
    OpenLinkRecordingPhase.FAILED -> when (state.reason) {
        OpenLinkRecordingState.REASON_BUSY -> R.string.watch_workout_failed_busy
        OpenLinkRecordingState.REASON_NOT_CONNECTED -> R.string.watch_workout_failed_not_connected
        OpenLinkRecordingState.REASON_NO_DEVICE, OpenLinkRecordingState.REASON_NO_ASSOCIATION -> R.string.watch_workout_failed_no_device
        OpenLinkRecordingState.REASON_UNSUPPORTED -> R.string.watch_workout_failed_unsupported
        OpenLinkRecordingState.REASON_NO_GPS -> R.string.watch_workout_failed_no_gps
        else -> R.string.watch_workout_failed
    }
}
