package io.github.eternalliquet.bamboobd2.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import io.github.eternalliquet.bamboobd2.app.ui.PROVENANCE_BANNER_TAG
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Synthetic home and replay only. Native font metrics, no paired device and no transport. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DashboardLayoutTest {
    private val scanner = ScannerPlatform { error("Practice must stay offline") }
    @get:Rule(order = 0) val fakeBluetooth = object : ExternalResource() {
        private val original = BluetoothPlatforms.create
        override fun before() { BluetoothPlatforms.create = { scanner } }
        override fun after() { BluetoothPlatforms.create = original }
    }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    private fun banner(text: String) = rule.onNodeWithTag(PROVENANCE_BANNER_TAG)
        .assertTextEquals(text).assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    private fun fits(label: String) {
        val node = rule.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        assertFalse(label, layouts.single().hasVisualOverflow)
    }

    private fun action(text: String) = rule.onNodeWithText(text).performScrollTo().assertIsDisplayed().also {
        val node = it.fetchSemanticsNode()
        assertTrue(text, node.config.contains(SemanticsActions.OnClick))
        assertTrue(text, node.size.height >= 48 * rule.activity.resources.displayMetrics.density - 1)
        fits(text)
    }

    private fun preview(name: String) {
        val directory = System.getenv("BAMBOOBD2_PREVIEW_DIR") ?: return
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(directory).mkdirs()
        File(directory, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun dashboard(mode: String) {
        val notice = rule.activity.getString(R.string.home_banner)
        val header = banner(notice)
        assertTrue(rule.onNodeWithText("BambooBD2").fetchSemanticsNode().config.contains(SemanticsProperties.Heading))
        fits("BambooBD2")
        fits(notice)
        fits("Choose scanner")
        preview("home-$mode")

        val label = "CAN, one stored code"
        action(label).performClick()
        rule.onNodeWithText(label).assertIsSelected()
        assertEquals(header, banner(notice))
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText(label).assertIsSelected()
        action("Start").performClick()
        ShadowLooper.idleMainLooper(60, TimeUnit.SECONDS)
        rule.waitForIdle()
        val source = rule.activity.getString(R.string.replay_banner)
        val replay = banner(source)
        fits(source)
        preview("results-$mode")
        rule.onNodeWithText("P0133 (stored)").performScrollTo().assertIsDisplayed()
        assertEquals(replay, banner(source))
        assertEquals(0, scanner.opens)
    }

    @Test @Config(qualifiers = "w360dp-h800dp-notnight-mdpi")
    fun lightHomeAndReplay() = dashboard("light")

    @Test @Config(qualifiers = "w320dp-h700dp-night-mdpi", fontScale = 1.4f)
    fun compactDarkHomeAndReplay() = dashboard("dark")

    @Test @Config(qualifiers = "w320dp-h700dp-notnight-mdpi", fontScale = 1.5f)
    fun longChoiceAndSavedNavigation() {
        val label = "No reply to coolant temperature"
        action(label).performClick()
        rule.onNodeWithText(label).assertIsSelected()
        fits(label)
        action("Saved sessions").performClick()
        rule.onNodeWithText("No saved sessions yet.").performScrollTo().assertIsDisplayed()
        assertEquals(0, scanner.opens)
    }
}
