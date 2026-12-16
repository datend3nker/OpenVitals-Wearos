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
    val fine = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val strong = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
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
        // About one point a pixel is enough to draw it; a trace of 30 s at 512 Hz is 15,000 samples.
        val step = (1f / pxPerSample).toInt().coerceAtLeast(1)
        val path = Path()
        var i = 0
        while (i < recording.microvolts.size) {
            val x = i * pxPerSample
            val y = (baseline - recording.microvolts[i] * pxPerMicrovolt).coerceIn(0f, size.height)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            i += step
        }
        drawPath(path, color = HeartColor, style = Stroke(width = 2f))
    }
}
