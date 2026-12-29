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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.eternalliquet.bamboobd2.app.assertFullLabel
import io.github.eternalliquet.bamboobd2.core.model.Provenance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class DashboardComponentsTest {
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
            title.assertIsDisplayed().assertFullLabel()
            source.assertIsDisplayed().assertFullLabel()
            val notice = source.getUnclippedBoundsInRoot()
            assertTrue(title.getUnclippedBoundsInRoot().bottom <= notice.top)
            assertTrue(notice.bottom <= rule.onNodeWithText("First result").getUnclippedBoundsInRoot().top)
        }
    }

    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.5f)
    fun privateConsentIsReachableAfterLongReportAndExportStartsDisabled() {
        rule.setContent {
            BambooTheme {
                IdentificationReviewDialog("Synthetic report line\n".repeat(80), {}, { error("Unexpected export") })
            }
        }
        rule.onNodeWithText("Choose export destination").assertIsNotEnabled()
        rule.onNode(isToggleable()).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("I reviewed this report for private identifiers.")
            .performScrollTo().assertIsDisplayed()
    }
}
