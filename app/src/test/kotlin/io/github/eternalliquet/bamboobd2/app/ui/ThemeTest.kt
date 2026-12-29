package io.github.eternalliquet.bamboobd2.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    private fun checkContrast(foreground: Color, background: Color, minimum: Float = 4.5f) {
        val a = foreground.luminance()
        val b = background.luminance()
        val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
        assertTrue("$foreground on $background has contrast $ratio, expected >= $minimum", ratio >= minimum)
    }

    @Test
    fun textControlsAndSystemBarBackdropsHaveContrastInBothModes() {
        for (scheme in listOf(BambooLight, BambooDark)) with(scheme) {
            checkContrast(if (scheme === BambooDark) Color.White else Color.Black, background)
            checkContrast(onBackground, background)
            checkContrast(onPrimary, primary)
            checkContrast(onPrimaryContainer, primaryContainer)
            checkContrast(primary, primaryContainer)
            checkContrast(onSecondaryContainer, secondaryContainer)
            checkContrast(onError, error)
            checkContrast(onErrorContainer, errorContainer)
            val surfaces = listOf(
                background, surface, surfaceVariant, surfaceBright, surfaceDim, surfaceContainerLowest,
                surfaceContainerLow, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest,
            )
            for (base in surfaces) {
                for (text in listOf(onSurface, onSurfaceVariant, primary, secondary, tertiary, error)) {
                    checkContrast(text, base)
                }
                checkContrast(outline, base, 3f)
                checkContrast(outlineVariant, base, 3f)
            }
        }
    }
}
