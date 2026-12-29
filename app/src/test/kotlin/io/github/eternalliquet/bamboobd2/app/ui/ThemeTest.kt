package io.github.eternalliquet.bamboobd2.app.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.eternalliquet.bamboobd2.core.model.Provenance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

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

@RunWith(RobolectricTestRunner::class)
class DiagnosticHeaderTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun compactHeaderFitsLargeTextAndFollowsSystemModeChanges() {
        val dark = mutableStateOf(false)
        val heading = "Synthetic replay results"
        var active = Color.Unspecified
        rule.setContent {
            val config = Configuration(LocalConfiguration.current).apply {
                val night = if (dark.value) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            }
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.4f),
            ) {
                Box(Modifier.width(320.dp)) {
                    BambooTheme {
                        val primary = MaterialTheme.colorScheme.primary
                        SideEffect { active = primary }
                        DiagnosticScaffold(heading, Provenance.REPLAY, navigationIcon = { BackButton {} }) { insets ->
                            Text("First result", Modifier.padding(insets))
                        }
                    }
                }
            }
        }
        for (mode in listOf(false, true)) {
            rule.runOnIdle { dark.value = mode }
            rule.waitForIdle()
            assertEquals(if (mode) BambooDark.primary else BambooLight.primary, active)
            rule.onNodeWithContentDescription("Back")
                .assertTouchHeightIsEqualTo(48.dp).assertTouchWidthIsEqualTo(48.dp)
            val title = rule.onNodeWithText(heading)
            val source = rule.onNodeWithTag(PROVENANCE_BANNER_TAG).assertTextContains("REPLAY", substring = true)
            title.assertTextFits()
            source.assertTextFits()
            val notice = source.getUnclippedBoundsInRoot()
            assertTrue(title.getUnclippedBoundsInRoot().bottom <= notice.top)
            assertTrue(notice.bottom <= rule.onNodeWithText("First result").getUnclippedBoundsInRoot().top)
        }
    }

    private fun SemanticsNodeInteraction.assertTextFits() {
        assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { read ->
            val results = mutableListOf<TextLayoutResult>()
            assertTrue(read(results))
            assertFalse(results.single().hasVisualOverflow)
        }
    }
}
