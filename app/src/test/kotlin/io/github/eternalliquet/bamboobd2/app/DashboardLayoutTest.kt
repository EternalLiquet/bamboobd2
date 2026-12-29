package io.github.eternalliquet.bamboobd2.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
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

    private fun fits(label: String) = rule.onNodeWithText(label, useUnmergedTree = true).assertFullLabel()

    private fun action(text: String) = rule.onNodeWithText(text).performScrollTo().assertIsDisplayed().also {
        val node = it.fetchSemanticsNode()
        assertTrue(text, node.config.contains(SemanticsActions.OnClick))
        val density = rule.activity.resources.displayMetrics.density
        assertTrue("$text is ${node.size.height} px at ${density}x", node.size.height >= 48 * density - 1)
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
        val window = android.util.TypedValue()
        assertTrue(rule.activity.theme.resolveAttribute(android.R.attr.windowBackground, window, true))
        assertEquals(if (mode == "dark") 0xFF091511.toInt() else 0xFFEDF3EF.toInt(), window.data)
        val notice = rule.activity.getString(R.string.home_banner)
        val header = banner(notice)
        assertTrue(rule.onNodeWithText("BambooBD2").fetchSemanticsNode().config.contains(SemanticsProperties.Heading))
        preview("home-$mode")
        fits("BambooBD2")
        fits(notice)
        fits("Choose scanner")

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
        preview("results-$mode")
        fits(source)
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
        androidx.lifecycle.ViewModelProvider(rule.activity)[AppViewModel::class.java]
            .getApplication<android.app.Application>().filesDir.resolve("sessions").deleteRecursively()
        action("Saved sessions").performClick()
        banner(rule.activity.getString(R.string.saved_banner))
        rule.onNodeWithText("No saved sessions yet.").performScrollTo().assertIsDisplayed()
        assertEquals(0, scanner.opens)
    }
}

// The text semantics pass can round its own width differently from Compose's layout.
// Check that every glyph line fits the measured node, allowing one physical pixel for rounding.
internal fun SemanticsNodeInteraction.assertFullLabel() {
    val node = fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
    val result = layouts.single()
    val description = "${result.layoutInput.text} measured ${node.size} layout ${result.size}"
    assertTrue(description, result.lineCount > 0 && !result.multiParagraph.didExceedMaxLines)
    for (line in 0 until result.lineCount) {
        val right = result.getLineRight(line)
        val bottom = result.getLineBottom(line)
        assertTrue("$description line $line ends at $right x $bottom",
            !result.isLineEllipsized(line) && result.getLineLeft(line) >= -1f &&
                right <= node.size.width + 1f && bottom <= node.size.height + 1f)
    }
}
