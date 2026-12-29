package io.github.eternalliquet.bamboobd2.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.eternalliquet.bamboobd2.app.R
import io.github.eternalliquet.bamboobd2.core.model.Provenance

const val PROVENANCE_BANNER_TAG = "provenance_banner"

/** A saved view does not know whether a scanner is connected elsewhere. */
internal fun savedBanner(source: Provenance?): Int = when (source) {
    Provenance.LIVE -> R.string.saved_live_banner
    Provenance.REPLAY -> R.string.replay_banner
    Provenance.SIMULATED -> R.string.simulated_banner
    null -> R.string.saved_banner
}

/** Keep the source or screen-specific safety notice above the scrolling content. */
@Composable
fun DiagnosticScaffold(
    title: String,
    provenance: Provenance? = null,
    banner: Int? = null,
    navigationIcon: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val wordmark = title == stringResource(R.string.app_name)
    val notice = stringResource(
        banner ?: when (provenance) {
            Provenance.SIMULATED -> R.string.simulated_banner
            Provenance.REPLAY -> R.string.replay_banner
            Provenance.LIVE -> R.string.live_banner
            null -> R.string.offline_banner
        },
    )
    Scaffold(
        // Apply safe insets once to all slots, including a custom top or bottom bar.
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(Modifier.fillMaxWidth().background(colors.surfaceContainerLow)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind { drawContours(colors.onSurface) }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    navigationIcon()
                    Text(
                        title,
                        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                        color = if (wordmark) colors.primary else colors.onSurface,
                        style = if (wordmark) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                    )
                    if (wordmark) MechanicPanda()
                }
                Surface(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    color = colors.secondaryContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = notice,
                        color = colors.onSecondaryContainer,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp).testTag(PROVENANCE_BANNER_TAG),
                    )
                }
            }
        },
        bottomBar = bottomBar,
        content = content,
    )
}

// Light machining marks and a six-bolt flange. Clip the drawing to the title strip.
private fun DrawScope.drawContours(ink: Color) = clipRect {
    val etching = ink.copy(alpha = 0.085f)
    translate(left = size.width - 142.dp.toPx(), top = size.height / 2) {
        scale(density, density, pivot = Offset.Zero) {
            repeat(22) { i ->
                val x = 6f * i
                drawLine(ink.copy(alpha = 0.035f), Offset(x, 32f), Offset(x + 40f, -32f), 0.8f)
            }
            val center = Offset(97f, -7f)
            val rim = Stroke(1.1f)
            drawCircle(etching, 42f, center, style = rim)
            drawCircle(etching, 24f, center, style = rim)
            drawCircle(etching, 19f, center, style = rim)
            repeat(6) { i ->
                rotate(60f * i + 12f, center) {
                    drawCircle(etching, 4f, center + Offset(33f, 0f), style = rim)
                }
            }
        }
    }
}

// Original, silent mark in a 52 x 44 coordinate space. Its colors convey no diagnostic state.
@Composable
private fun MechanicPanda() {
    Canvas(Modifier.size(52.dp, 44.dp)) {
        scale(size.width / 52f, size.height / 44f, pivot = Offset.Zero) {
            val ink = Color(0xFF10231F)
            val ivory = Color(0xFFF4FFF8)
            val metal = Color(0xFFC7D9D4)
            val outline = Stroke(1.5f)
            for (x in listOf(8f, 34f)) {
                drawCircle(metal, 7f, Offset(x, 13f))
                drawCircle(ink, 6f, Offset(x, 13f))
            }
            drawOval(ivory, Offset(3f, 9f), Size(36f, 32f))
            drawOval(ink, Offset(3f, 9f), Size(36f, 32f), style = outline)
            for (side in listOf(-1f, 1f)) {
                val eye = Offset(21f + side * 8f, 25f)
                rotate(-side * 30f, eye) {
                    drawOval(ink, eye - Offset(4.5f, 6f), Size(9f, 12f))
                }
                drawCircle(ivory, 1.45f, eye - Offset(side * 1f, 1f))
            }
            drawOval(ink, Offset(18.5f, 28f), Size(5f, 3.5f))
            drawArc(ink, 25f, 130f, false, Offset(17f, 29f), Size(8f, 6f), style = outline)

            val cap = Path().apply {
                moveTo(7f, 14f)
                cubicTo(7f, -2f, 35f, -2f, 35f, 14f)
                close()
            }
            drawPath(cap, Color(0xFF39B773))
            drawPath(cap, ink, style = outline)
            drawOval(Color(0xFF096443), Offset(5f, 11f), Size(32f, 7f))
            drawOval(ink, Offset(5f, 11f), Size(32f, 7f), style = outline)
            drawLine(ivory, Offset(19f, 8f), Offset(23f, 6f), 1.7f, StrokeCap.Round)

            rotate(26f, pivot = Offset(42f, 30f)) {
                val wrench = Path().apply {
                    moveTo(40f, 19f)
                    cubicTo(35f, 21f, 36f, 27f, 40f, 28f)
                    lineTo(40f, 39f)
                    cubicTo(40f, 42f, 44f, 42f, 44f, 39f)
                    lineTo(44f, 28f)
                    cubicTo(48f, 27f, 49f, 21f, 44f, 19f)
                    lineTo(44f, 24f)
                    lineTo(40f, 24f)
                    close()
                }
                drawPath(wrench, metal)
                drawPath(wrench, ink, style = Stroke(1.1f))
                drawCircle(ink, 1f, Offset(42f, 38f))
            }
        }
    }
}
