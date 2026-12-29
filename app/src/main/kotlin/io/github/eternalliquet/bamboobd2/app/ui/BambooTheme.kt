package io.github.eternalliquet.bamboobd2.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val BambooLight = lightColorScheme(
    background = Color(0xFFEDF3EF),
    onBackground = Color(0xFF10271D),
    surface = Color(0xFFF8FBF9),
    onSurface = Color(0xFF10271D),
    surfaceTint = Color(0xFF00633A),
    surfaceDim = Color(0xFFD8E4DD),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFE6EFEB),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFE1EFE6),
    surfaceContainerHighest = Color(0xFFD8E7DF),
    surfaceVariant = Color(0xFFDDE8E1),
    onSurfaceVariant = Color(0xFF40594D),
    primary = Color(0xFF00633A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCBF3D8),
    onPrimaryContainer = Color(0xFF053D24),
    secondary = Color(0xFF315E54),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD0E6DE),
    onSecondaryContainer = Color(0xFF1B4237),
    tertiary = Color(0xFF774B0E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE3B7),
    onTertiaryContainer = Color(0xFF4D2D00),
    error = Color(0xFFA7222A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE1DE),
    onErrorContainer = Color(0xFF6B1118),
    outline = Color(0xFF587366),
    outlineVariant = Color(0xFF668072),
    inverseSurface = Color(0xFF142923),
    inverseOnSurface = Color(0xFFECF6F0),
    inversePrimary = Color(0xFF7DE4AB),
).withFixedTones()

internal val BambooDark = darkColorScheme(
    background = Color(0xFF091511),
    onBackground = Color(0xFFECF6F0),
    surface = Color(0xFF0F1F1A),
    onSurface = Color(0xFFECF6F0),
    surfaceTint = Color(0xFF7DE4AB),
    surfaceDim = Color(0xFF091511),
    surfaceBright = Color(0xFF2A4238),
    surfaceContainerLowest = Color(0xFF06100D),
    surfaceContainerLow = Color(0xFF14211F),
    surfaceContainer = Color(0xFF142923),
    surfaceContainerHigh = Color(0xFF1C332C),
    surfaceContainerHighest = Color(0xFF263D35),
    surfaceVariant = Color(0xFF2C453B),
    onSurfaceVariant = Color(0xFFB6CBC1),
    primary = Color(0xFF7DE4AB),
    onPrimary = Color(0xFF022F1C),
    primaryContainer = Color(0xFF104D33),
    onPrimaryContainer = Color(0xFFB9F7D3),
    secondary = Color(0xFFA9D7C9),
    onSecondary = Color(0xFF0B372D),
    secondaryContainer = Color(0xFF203A34),
    onSecondaryContainer = Color(0xFFC1E5D8),
    tertiary = Color(0xFFF0C586),
    onTertiary = Color(0xFF402A08),
    tertiaryContainer = Color(0xFF553B16),
    onTertiaryContainer = Color(0xFFFFDFB1),
    error = Color(0xFFFFADA8),
    onError = Color(0xFF590C14),
    errorContainer = Color(0xFF6D1D24),
    onErrorContainer = Color(0xFFFFDBD9),
    outline = Color(0xFF8FA69A),
    outlineVariant = Color(0xFF7D968A),
    inverseSurface = Color(0xFFECF6F0),
    inverseOnSurface = Color(0xFF13231B),
    inversePrimary = Color(0xFF00633A),
).withFixedTones()

// Material's fixed roles keep the same colors in both modes.
private fun ColorScheme.withFixedTones() = copy(
    primaryFixed = Color(0xFFCBF3D8),
    primaryFixedDim = Color(0xFF7DE4AB),
    onPrimaryFixed = Color(0xFF022F1C),
    onPrimaryFixedVariant = Color(0xFF104D33),
    secondaryFixed = Color(0xFFD0E6DE),
    secondaryFixedDim = Color(0xFFA9D7C9),
    onSecondaryFixed = Color(0xFF0B372D),
    onSecondaryFixedVariant = Color(0xFF1B4237),
    tertiaryFixed = Color(0xFFFFE3B7),
    tertiaryFixedDim = Color(0xFFF0C586),
    onTertiaryFixed = Color(0xFF402A08),
    onTertiaryFixedVariant = Color(0xFF553B16),
)

private fun type(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = height.sp, fontWeight = weight)

private val BambooType = Typography(
    headlineSmall = type(24, 30, FontWeight.Bold),
    titleLarge = type(21, 27, FontWeight.Bold),
    titleMedium = type(17, 23, FontWeight.SemiBold),
    titleSmall = type(15, 21, FontWeight.SemiBold),
    bodyLarge = type(16, 23),
    bodyMedium = type(15, 21),
    bodySmall = type(13, 18),
    labelLarge = type(14, 20, FontWeight.SemiBold),
    labelMedium = type(13, 18, FontWeight.Medium),
)

private val BambooShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun BambooTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) BambooDark else BambooLight
    MaterialTheme(colorScheme = colors, typography = BambooType, shapes = BambooShapes) {
        // Keep the background behind transparent system bars during navigation transitions too.
        Surface(Modifier.fillMaxSize(), color = colors.background, content = content)
    }
}

@Composable
fun BambooPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.30f)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

// Keep disabled labels legible without changing button behavior, semantics or hit areas.
@Composable
internal fun bambooButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
internal fun bambooFlatButtonColors(): ButtonColors = ButtonDefaults.textButtonColors(
    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
)
