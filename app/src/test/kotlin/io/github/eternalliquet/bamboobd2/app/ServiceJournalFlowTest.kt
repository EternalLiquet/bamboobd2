package io.github.eternalliquet.bamboobd2.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import io.github.eternalliquet.bamboobd2.core.offline.DistanceUnit
import io.github.eternalliquet.bamboobd2.core.offline.DueIndicator
import io.github.eternalliquet.bamboobd2.core.offline.ReminderEntry
import io.github.eternalliquet.bamboobd2.core.offline.ReminderKind
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class ServiceJournalFlowTest {
    private val scanner = ScannerPlatform { error("The journal must not open a socket") }
    @get:Rule(order = 0) val fakeBluetooth = object : ExternalResource() {
        private val original = BluetoothPlatforms.create
        override fun before() { BluetoothPlatforms.create = { scanner } }
        override fun after() { BluetoothPlatforms.create = original }
    }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()
    private val vm get() = ViewModelProvider(rule.activity)[AppViewModel::class.java]
    private val store get() = vm.serviceJournal
    private fun entries() = runBlocking { requireNotNull(store.list()) }

    @Before fun clearTestJournal() {
        entries().forEach { assertTrue(runBlocking { store.remove(it) }) }
    }

    private fun waitFor(text: String) = rule.waitUntil(5_000) {
        ShadowLooper.idleMainLooper()
        rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(text: String) = rule.onNodeWithText(text).performScrollTo().assertIsDisplayed().performClick()
    private fun enter(index: Int, value: String) =
        rule.onAllNodes(hasSetTextAction())[index].performScrollTo().performTextReplacement(value)

    private fun openEditor() {
        tap("Service journal")
        waitFor("Add entry")
        rule.onNodeWithText("Manual entries · Offline").assertIsDisplayed()
        tap("Add entry")
    }

    @Test fun comparesOnlyMatchingEntriesAfterRotationAndRemovesOnlyOnConfirmation() {
        val older = ReminderEntry(System.currentTimeMillis() - 60_000, 2, ReminderKind.INTERMEDIATE, 200, DistanceUnit.MILES)
        val otherItem = older.copy(recordedAt = older.recordedAt + 1, kind = ReminderKind.SERVICE, distance = 350)
        val otherCar = older.copy(recordedAt = older.recordedAt + 2, slot = 1, distance = 700)
        val previous = listOf(older, otherItem, otherCar)
        runBlocking { previous.forEach { assertTrue(store.add(it)) } }
        val guard = vm.experimentReuseRequired.value

        openEditor()
        tap("Slot 2")
        tap("Interm. service")
        enter(0, "0")
        tap("mi")
        enter(1, "-4")
        enter(2, "2028-11")
        tap("Overdue")
        rule.activityRule.scenario.recreate()
        waitFor("Save entry")
        rule.onNodeWithText("Interm. service").assertIsSelected()
        rule.onNodeWithText("Slot 2").assertIsSelected()
        assertEquals(previous.reversed(), entries())
        tap("Save entry")
        waitFor("Add entry")
        val all = entries()
        assertEquals(4, all.size)
        val saved = all.first()
        assertEquals(ReminderEntry(saved.recordedAt, 2, ReminderKind.INTERMEDIATE, 0, DistanceUnit.MILES,
            -4, "2028-11", DueIndicator.OVERDUE), saved)

        rule.onNodeWithContentDescription("Back").performClick()
        tap("Service journal")
        waitFor("Add entry")
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(1)
        rule.onAllNodes(hasText("Slot 2 · Interm. service"))[0].assertIsDisplayed()
        rule.onNodeWithText("0 mi · -4 days").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Due month · 2028-11").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Display status · Overdue").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Distance −200 mi").performScrollTo().assertIsDisplayed()
        val date = DateFormat.getDateTimeInstance().format(Date(saved.recordedAt))
        val remove = "Remove Slot 2 · Interm. service from $date"
        rule.onNodeWithContentDescription(remove).performScrollTo().performClick()
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(all, entries())
        rule.onNodeWithContentDescription(remove).performClick()
        rule.onNodeWithText("Remove").performClick()
        waitFor("Entry removed.")
        assertEquals(previous.reversed(), entries())
        assertEquals(guard, vm.experimentReuseRequired.value)
        assertEquals(0, scanner.opens)
    }

    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 2f)
    fun invalidTextDoesNotDisappearIntoAnOtherwiseValidStatusOnlyEntry() {
        openEditor()
        tap("Slot 3")
        tap("Service")
        tap("Due")
        enter(1, "4.5")
        tap("Save entry")
        rule.onNodeWithText("Use whole numbers for distance and days.").performScrollTo().assertIsDisplayed()
        assertTrue(entries().isEmpty())
        enter(1, "000000000000")
        tap("Save entry")
        rule.onNodeWithText("Correct or clear the highlighted field.").performScrollTo().assertIsDisplayed()
        assertTrue(entries().isEmpty())
        tap("Clear Days")
        tap("Save entry")
        waitFor("Add entry")
        val saved = entries().single()
        assertEquals(ReminderEntry(saved.recordedAt, 3, ReminderKind.SERVICE, indicator = DueIndicator.DUE), saved)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(1)
        rule.onNodeWithText("Distance unknown · Days unknown").performScrollTo().assertIsDisplayed()
        assertEquals(0, scanner.opens)
    }
}
