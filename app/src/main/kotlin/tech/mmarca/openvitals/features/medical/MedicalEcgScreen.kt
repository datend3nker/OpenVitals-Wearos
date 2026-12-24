package tech.mmarca.openvitals.features.medical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.model.ReportEcgRecording
import tech.mmarca.openvitals.features.reports.ecgLabels
import tech.mmarca.openvitals.ui.components.EmptyState
import tech.mmarca.openvitals.ui.components.FullScreenLoading
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.ScreenErrorContent
import tech.mmarca.openvitals.ui.theme.Emphasis
import tech.mmarca.openvitals.ui.theme.HeartColor
import tech.mmarca.openvitals.ui.theme.LayoutMetrics
import tech.mmarca.openvitals.ui.theme.Spacing

/** One millimetre of the ECG paper on screen; the trace runs at 25 mm/s and 10 mm/mV, as the report prints it. */
private val Millimetre = 2.5.dp
private const val MM_PER_SECOND = 25f
private const val MM_PER_MILLIVOLT = 10f
private const val STRIP_HEIGHT_MM = 40

/** The ECGs a watch recorded, newest first, each as a strip on a 1 mm grid that scrolls sideways. */
@Composable
fun MedicalEcgScreen(viewModel: MedicalEcgViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val error = state.error
    when {
        state.isLoading && state.recordings.isEmpty() -> FullScreenLoading()
        error != null -> ScreenErrorContent(error)
        state.recordings.isEmpty() -> EmptyState(message = stringResource(R.string.medical_ecg_empty), icon = Icons.Outlined.MonitorHeart)
        else -> LazyColumn(contentPadding = PaddingValues(vertical = Spacing.sm)) {
            item(key = "scope") {
                Text(
                    text = ecgLabels(LocalContext.current).scope,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = LayoutMetrics.screenGutter, vertical = Spacing.sm),
                )
            }
            items(state.recordings, key = { it.start.toEpochMilli() }) { recording -> EcgCard(recording) }
        }
    }
}

@Composable
private fun EcgCard(recording: ReportEcgRecording) {
    val heading = ecgLabels(LocalContext.current).heading(recording.start, recording.bpm, recording.rhythm)
    OpenVitalsCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LayoutMetrics.screenGutter, vertical = Spacing.xs),
    ) {
        Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm)) {
            Text(text = heading, style = MaterialTheme.typography.titleSmall)
            Column(modifier = Modifier.horizontalScroll(rememberScrollState())) { EcgStrip(recording) }
        }
    }
}

/** The trace on its grid: a fine line every millimetre, a stronger one every fifth. */
@Composable
private fun EcgStrip(recording: ReportEcgRecording) {
    val seconds = recording.microvolts.size.toFloat() / recording.sampleRateHz
    val widthMm = (seconds * MM_PER_SECOND).toInt().coerceAtLeast(1)
    val fine = MaterialTheme.colorScheme.outlineVariant.copy(alpha = Emphasis.disabled)
    val strong = MaterialTheme.colorScheme.outlineVariant.copy(alpha = Emphasis.strong)
    Canvas(
        modifier = Modifier
            .width(Millimetre * widthMm)
            .height(Millimetre * STRIP_HEIGHT_MM),
    ) {
        val mm = Millimetre.toPx()
        for (i in 0..widthMm) {
            drawLine(if (i % 5 == 0) strong else fine, Offset(i * mm, 0f), Offset(i * mm, size.height), strokeWidth = if (i % 5 == 0) 1.2f else 0.6f)
        }
        for (j in 0..STRIP_HEIGHT_MM) {
            drawLine(if (j % 5 == 0) strong else fine, Offset(0f, j * mm), Offset(size.width, j * mm), strokeWidth = if (j % 5 == 0) 1.2f else 0.6f)
        }
        val baseline = size.height / 2f
        val pxPerSample = (MM_PER_SECOND * mm) / recording.sampleRateHz
        val pxPerMicrovolt = MM_PER_MILLIVOLT * mm / 1000f
        val samples = recording.microvolts
        val path = Path()
        var drawing = false
        for (index in ecgDrawPoints(samples, (1f / pxPerSample).toInt().coerceAtLeast(1))) {
            if (index == ECG_GAP) {
                drawing = false
                continue
            }
            val x = index * pxPerSample
            val y = (baseline - samples[index] * pxPerMicrovolt).coerceIn(0f, size.height)
            if (drawing) path.lineTo(x, y) else path.moveTo(x, y)
            drawing = true
        }
        drawPath(path, color = HeartColor, style = Stroke(width = 2f))
    }
}

/** Marks a stretch of samples the watch did not get, between the indices [ecgDrawPoints] returns. */
internal const val ECG_GAP = -1

/**
 * The samples to draw: a trace of 30 s at 512 Hz is 15,000, more than the pixels it is drawn on, so each stretch of
 * [bucket] samples (one pixel wide) is drawn by its lowest and its highest, in the order they came, and a peak is
 * never skipped. A stretch with no sample is a [ECG_GAP].
 */
internal fun ecgDrawPoints(samples: ShortArray, bucket: Int): List<Int> {
    val points = ArrayList<Int>()
    var from = 0
    while (from < samples.size) {
        val to = minOf(from + bucket, samples.size)
        var low = -1
        var high = -1
        for (i in from until to) {
            if (samples[i] == ReportEcgRecording.MISSING_SAMPLE) continue
            if (low < 0 || samples[i] < samples[low]) low = i
            if (high < 0 || samples[i] > samples[high]) high = i
        }
        when {
            low < 0 -> if (points.lastOrNull() != ECG_GAP) points.add(ECG_GAP)
            low == high -> points.add(low)
            else -> {
                points.add(minOf(low, high))
                points.add(maxOf(low, high))
            }
        }
        from = to
    }
    return points
}
