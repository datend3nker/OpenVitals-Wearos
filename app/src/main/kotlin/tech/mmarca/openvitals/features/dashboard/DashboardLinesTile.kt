package tech.mmarca.openvitals.features.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tech.mmarca.openvitals.ui.components.AutoResizeText
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.lineHeightOf
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.accentSurfaceContainerColor

// The chart tiles' frame, so the two kinds of tile sit together.
private val TilePaddingHorizontal = 12.dp
private val TilePaddingVertical = 10.dp
private val TileIconSize = 28.dp
private val TileIconGlyphSize = 16.dp
private val TileIconGap = 10.dp
private val LineGap = 2.dp
private val LineMarkSize = 12.dp

/** A tile's figure at the top, and under it as many of its lines as fit at the user's font size. */
@Composable
internal fun DashboardLinesTile(
    title: String,
    value: String,
    subtitle: String,
    subtitleColor: Color,
    icon: ImageVector,
    accentColor: Color,
    lines: List<DashboardTileLine>,
    modifier: Modifier,
    onClick: (() -> Unit)?,
) {
    OpenVitalsCard(modifier = modifier.fillMaxSize(), onClick = onClick, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = TilePaddingHorizontal, vertical = TilePaddingVertical)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(TileIconSize)
                        .background(
                            color = accentSurfaceContainerColor(accentColor, amoledAlpha = 0.16f, fallback = MaterialTheme.colorScheme.surfaceContainerHighest),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(TileIconGlyphSize))
                }
                Spacer(Modifier.width(TileIconGap))
                Column(modifier = Modifier.weight(1f)) {
                    AutoResizeText(text = title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = subtitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.size(Spacing.xs))
            val lineStyle = MaterialTheme.typography.bodySmall
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val fit = with(LocalDensity.current) { (maxHeight / (lineHeightOf(lineStyle) + LineGap)).toInt().coerceIn(0, lines.size) }
                Column(verticalArrangement = Arrangement.spacedBy(LineGap)) {
                    lines.take(fit).forEach { TileLineRow(it) }
                }
            }
        }
    }
}

/** One line of a [DashboardLinesTile]: a mark, what it means, and its text. */
internal data class DashboardTileLine(val icon: ImageVector, val tint: Color, val description: String?, val text: String)

@Composable
private fun TileLineRow(line: DashboardTileLine) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = line.icon, contentDescription = line.description, tint = line.tint, modifier = Modifier.size(LineMarkSize))
        Spacer(Modifier.width(Spacing.xs))
        Text(text = line.text, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
