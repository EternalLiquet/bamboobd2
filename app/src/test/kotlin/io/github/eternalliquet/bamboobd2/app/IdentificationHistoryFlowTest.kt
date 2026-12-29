package io.github.eternalliquet.bamboobd2.app

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationExperiment
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class IdentificationHistoryFlowTest {
    private val scanner = ScannerPlatform { error("Offline history must never open a socket") }
    @get:Rule(order = 0) val fakeBluetooth = object : ExternalResource() {
        private val original = BluetoothPlatforms.create
        override fun before() { BluetoothPlatforms.create = { scanner } }
        override fun after() { BluetoothPlatforms.create = original }
    }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()
    private val vm get() = ViewModelProvider(rule.activity)[AppViewModel::class.java]

    private fun waitFor(text: String) = rule.waitUntil(5_000) {
        ShadowLooper.idleMainLooper()
        rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun back() = rule.onNodeWithContentDescription("Back").performClick()

    private fun openEntry(file: File) {
        val label = "Saved " + DateFormat.getDateTimeInstance().format(Date(file.lastModified()))
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(label))
        rule.onNodeWithText(label).performClick()
    }

    @Test fun reviewHistoryOfflineWithoutChangingEvidenceOrScannerState() {
        val folder = vm.getApplication<Application>().filesDir.resolve("identification")
        folder.deleteRecursively()
        folder.mkdirs()
        // The latest pointer is a copy, never a second attempt.
        folder.resolve("latest-report.json").writeText("{}")
        rule.onNodeWithText("Identification history").performScrollTo().performClick()
        waitFor("No identification attempts saved yet.")
        back()

        val result = runBlocking { IdentificationExperiment.rehearse() }
        val report = JSONObject().put("plan", IdentificationExperiment.PLAN_ID)
            .put("experiment", JSONObject(result.privateReport())).toString()
        fun save(body: String, time: Long): File = folder.resolve("${UUID.randomUUID()}.json").apply {
            writeText(body)
            check(setLastModified(time))
        }
        val older = save("damaged private text", 1_700_000_000_000)
        val withVersion = report.replace("ELM327 simulated", "ELM327 v1.5")
        val recent = save(withVersion, 1_700_086_400_000)
        val guard = vm.experimentReuseRequired.value
        rule.onNodeWithText("Identification history").performScrollTo().performClick()
        waitFor("2 saved attempts · newest first")
        rule.onAllNodes(hasText("DEMO", substring = true)).assertCountEquals(0)
        rule.onAllNodes(hasText("ELM327", substring = true)).assertCountEquals(0)
        openEntry(older)
        waitFor("This report is unreadable or uses an unsupported format.")
        rule.onNodeWithText("damaged private text").assertDoesNotExist()
        back()
        openEntry(recent)
        waitFor("Synthetic rehearsal · v6")
        rule.onNodeWithText("Reported scanner version · ELM327 v1.5").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("DEMO1234567").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("DEMO1234568").performScrollTo().assertIsDisplayed()
        val payload = "62 F1 87 44 45 4D 4F 31 32 33 34 35 36 37"
        rule.onNodeWithText(payload).assertDoesNotExist()
        rule.onNodeWithText("Show route A bytes").performScrollTo().performClick()
        rule.onNodeWithText(payload).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Hide route A bytes").performScrollTo().performClick()
        rule.onNodeWithText(payload).assertDoesNotExist()
        rule.onNode(hasSetTextAction()).performScrollTo().performTextInput("demo 123-4567")
        rule.onNodeWithText("Route A · Match").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Route B · Different").performScrollTo().assertIsDisplayed()
        back()
        openEntry(recent)
        waitFor("Synthetic rehearsal · v6")
        rule.onNodeWithText("Route A · Match").assertDoesNotExist()
        assertEquals(guard, vm.experimentReuseRequired.value)
        assertEquals(0, scanner.opens)
        assertEquals(withVersion, recent.readText())
        assertEquals(3, folder.listFiles()!!.size)
    }

    @Test fun boundedListingSkipsUnrelatedFilesAndReadsOnlyTheSelectedAttempt() = runBlocking {
        val folder = vm.getApplication<Application>().filesDir.resolve("identification")
        folder.deleteRecursively()
        folder.mkdirs()
        repeat(51) { index ->
            folder.resolve("${UUID.randomUUID()}.json").apply {
                writeText("{}")
                check(setLastModified(1_700_000_000_000L + index * 1000L))
            }
        }
        folder.resolve("unused.json").writeText("{}")
        val listing = requireNotNull(vm.identificationArchive.list())
        assertEquals(50, listing.entries.size)
        assertEquals(1_700_000_050_000L, listing.entries.first().savedAt)
        assertEquals(1_700_000_001_000L, listing.entries.last().savedAt)
        folder.deleteRecursively()
        assertNull(listing.entries.first().inspect())
    }
}
