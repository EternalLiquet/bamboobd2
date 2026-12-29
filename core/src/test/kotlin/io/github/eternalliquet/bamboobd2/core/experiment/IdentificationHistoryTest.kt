package io.github.eternalliquet.bamboobd2.core.experiment

import io.github.eternalliquet.bamboobd2.core.protocol.ReplayChunk
import io.github.eternalliquet.bamboobd2.core.protocol.ReplayStep
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class IdentificationHistoryTest {
    @Test fun invalidScannerReplyCannotValidateLaterPartNumbersInSavedReports() = runTest {
        for (plan in IdentificationPlan.entries) {
            val report = IdentificationExperiment.rehearse(plan).report()
            for (label in listOf("OK", "LV RESET", "private text", "ELM327 v1.5 ALERT")) {
                assertNull(label, IdentificationHistory.analyze(report.replace("ELM327 simulated", label)))
            }
        }
    }

    private fun ExperimentResult.report() = """{"plan":"${recording.id}","experiment":""" + privateReport() + "}"

    @Test fun displaysOnlyRecognizedSettledScannerVersionsAndKeepsStoppedAttempts() = runTest {
        val plan = IdentificationPlan.B_ONLY
        val rehearsal = IdentificationExperiment.rehearse(plan)
        val raw = rehearsal.copy(recording = rehearsal.recording.copy(provenance = "RAW_CAPTURE", sourceTier = "capture"))
        assertNull(IdentificationHistory.analyze(raw.report()))
        val recorded = raw.report().replace("ELM327 simulated", "ELM327 v1.4b")
        val valid = requireNotNull(IdentificationHistory.analyze(recorded))
        assertEquals("ELM327 v1.4b", valid.scannerVersion)
        assertEquals(14, valid.routes.single().byteCount)
        assertNull(requireNotNull(IdentificationHistory.analyze(rehearsal.report())).scannerVersion)

        for (response in listOf("LV RESET\r>", "ELM327 v1.5\r", "private text\r>")) {
            val steps = raw.recording.steps.takeWhile { it.request != "ATI" } +
                ReplayStep("ATI", listOf(ReplayChunk(1, response)))
            val stopped = raw.copy(outcome = ExperimentOutcome.STOPPED, recording = raw.recording.copy(steps = steps),
                requestAtMillis = raw.requestAtMillis.take(steps.size))
            val review = requireNotNull(IdentificationHistory.analyze(stopped.report()))
            assertNull(review.scannerVersion)
            assertTrue(review.routes.single().setup.contains("ATI"))
            assertNull(review.routes.single().byteCount)
            assertFalse(review.toString().contains("private text"))
        }
    }

    private fun ExperimentResult.withRead(reply: String): ExperimentResult {
        val steps = recording.steps.takeWhile { it.request != IdentificationExperiment.RAW_REQUEST } +
            ReplayStep(IdentificationExperiment.RAW_REQUEST, listOf(
                ReplayChunk(40, reply.take(5)), ReplayChunk(520, reply.drop(5)),
            ).filter { it.text.isNotEmpty() })
        return copy(outcome = ExperimentOutcome.STOPPED, requestAtMillis = requestAtMillis.take(steps.size),
            recording = recording.copy(steps = steps), summary = "Untrusted success message")
    }

    private val first = "793 10 0E 62 F1 87 54 45 53\r"
    private val second = "793 21 54 31 32 33 34 35 36\r"
    private val last = "793 22 37 00 00 00 00 00 00\r"

    @Test fun derivesEvidenceFromBytesAndComparesOnlyExplicitReferences() = runTest {
        val run = IdentificationExperiment.rehearse()
        val data = requireNotNull(IdentificationHistory.analyze(run.report()))
        assertTrue(data.synthetic)
        assertEquals(6, data.planVersion)
        assertEquals(IdentificationExperiment.PLAN_ID, data.planId)
        assertEquals(listOf("793", "77E"), data.routes.map { it.responder })
        assertEquals(listOf("DEMO1234567", "DEMO1234568"), data.routes.map { it.partNumber })
        val a = data.routes.first()
        assertTrue(a.setup.contains("acknowledged"))
        assertEquals(14, a.byteCount)
        assertEquals(true, a.matchesReference("demo 123-4567"))
        assertEquals(false, a.matchesReference("DEMO1234568"))
        assertNull(a.matchesReference("DEMO*1234567"))
        assertNull(a.matchesReference("DEMO1234567\n"))
        assertNull(a.matchesReference(""))
        assertFalse(data.toString().contains("DEMO1234567"))
        assertFalse(data.toString().contains("ELM327"))
    }

    @Test fun bOnlyReviewsJustTheSelectedResponderEvenWithoutARequest() = runTest {
        val plan = IdentificationPlan.B_ONLY
        val run = IdentificationExperiment.rehearse(plan)
        val data = requireNotNull(IdentificationHistory.analyze(run.report()))
        assertEquals(7, data.planVersion)
        assertEquals(plan.id, data.planId)
        assertEquals("B", data.routes.single().route)
        assertEquals("77E", data.routes.single().responder)
        assertEquals("DEMO1234568", data.routes.single().partNumber)
        assertEquals(false, data.routes.single().matchesReference("DEMO123"))

        val notStarted = """{"plan":"${plan.id}","outcome":"NOT_STARTED","vehicleRequestsAttempted":0}"""
        val preflight = run.copy(outcome = ExperimentOutcome.STOPPED, recording = run.recording.copy(steps = emptyList()),
            preflightChunks = listOf(ReplayChunk(0, "unfinished")), requestAtMillis = emptyList())
        for (report in listOf(notStarted, preflight.report())) {
            val review = requireNotNull(IdentificationHistory.analyze(report))
            assertEquals(7, review.planVersion)
            assertEquals(plan.id, review.planId)
            assertEquals("B", review.routes.single().route)
            assertEquals("77E", review.routes.single().responder)
            assertEquals("Not attempted", review.routes.single().result)
            assertNull(review.routes.single().byteCount)
        }
        assertNull(IdentificationHistory.analyze(notStarted.replace(":0", ":1")))
    }

    @Test fun bOnlyHistoryRejectsMixedPlansExtraCommandsAndFalseCompletions() = runTest {
        val plan = IdentificationPlan.B_ONLY
        val run = IdentificationExperiment.rehearse(plan)
        val both = IdentificationExperiment.rehearse()
        for (bad in listOf(
            run.report().replaceFirst(plan.id, both.recording.id),
            both.report().replaceFirst(both.recording.id, plan.id),
            run.report().replace(plan.id, both.recording.id),
            both.report().replace(both.recording.id, plan.id),
            run.report().replace("ATCRA77E", "ATCRA793"),
            run.copy(recording = run.recording.copy(steps = run.recording.steps + run.recording.steps.last()),
                requestAtMillis = run.requestAtMillis + run.requestAtMillis.last()).report(),
        )) assertNull(IdentificationHistory.analyze(bad))
        val firstB = first.replace("793", "77E")
        val secondB = second.replace("793", "77E")
        for ((reply, count) in listOf(first + second + last + ">" to 0, firstB + second + last + ">" to 6,
            firstB + ">" to 6, firstB + secondB + ">" to 13)) {
            val route = requireNotNull(IdentificationHistory.analyze(run.withRead(reply).report())).routes.single()
            assertEquals("B", route.route)
            assertEquals(count, route.byteCount)
            assertNull(route.partNumber)
        }
    }

    @Test fun preservesPartialBytesWithoutAttributingATransfer() = runTest {
        val run = IdentificationExperiment.rehearse()
        for ((reply, count) in listOf(first + "NO DATA\r>" to 6, first + second + ">" to 13,
            first + last + ">" to 6, first + second + last to 14, first + second + last + ">junk" to 14)) {
            val report = requireNotNull(IdentificationHistory.analyze(run.withRead(reply).report()))
            val a = report.routes.first()
            assertEquals(count, a.byteCount)
            assertEquals(listOf(0x62, 0xf1, 0x87, 0x54, 0x45, 0x53), a.payload?.take(6))
            assertEquals(520L, a.elapsedMillis)
            assertNull(a.partNumber)
            assertNull(a.matchesReference("TEST1234567"))
            assertFalse(a.result.contains("Untrusted"))
            assertNull(report.routes.last().byteCount)
            assertTrue(report.routes.last().result.contains("Not attempted"))
        }
    }

    @Test fun rejectsUnrelatedOrUnsettledRepliesAndSeparatesReadOutcomes() = runTest {
        val run = IdentificationExperiment.rehearse()
        val replies = listOf("NO DATA\r>", "793 03 7F 22 31\r>", "793 03 7F 22 78\r>", "793 03 7F 00 31\r>")
        val results = replies.map { requireNotNull(IdentificationHistory.analyze(run.withRead(it).report())).routes.first().result }
        assertEquals(4, results.distinct().size)
        val interrupted = listOf("NO DATA\r", "793 03 7F 22 31\r", "").map {
            requireNotNull(IdentificationHistory.analyze(run.withRead(it).report())).routes.first()
        }
        assertEquals(3, interrupted.map { it.result }.distinct().size)
        assertTrue(interrupted.all { it.result.contains("No final scanner prompt") && it.partNumber == null })
        for (bad in listOf(first.replace("793","77E") + second + last + ">", first + second + last + ">>",
            first + second + last + last + ">", "793 04 62 F1 87 41\r>", first + second + last + "\u0001>")) {
            assertNull(requireNotNull(IdentificationHistory.analyze(run.withRead(bad).report())).routes.first().partNumber)
        }
    }

    @Test fun setupFailureNamesOnlyTheFixedStepAndNeverConfirmsARead() = runTest {
        val run = IdentificationExperiment.rehearse()
        val steps = run.recording.steps.takeWhile { it.request != "ATFCSM1" } +
            ReplayStep("ATFCSM1", listOf(ReplayChunk(4, "SECRET\r>")))
        val stopped = run.copy(outcome = ExperimentOutcome.STOPPED, recording = run.recording.copy(steps = steps),
            requestAtMillis = run.requestAtMillis.take(steps.size))
        val review = requireNotNull(IdentificationHistory.analyze(stopped.report()))
        assertTrue(review.routes.first().setup.contains("ATFCSM1"))
        assertFalse(review.toString().contains("SECRET"))
        assertTrue(review.routes.all { it.byteCount == null && it.partNumber == null })
        assertNull(IdentificationHistory.analyze(stopped.report().replace("ATFCSM1", "UNRECOGNIZED")))
    }

    @Test fun archiveStopsAtTheSameLineAndByteLimitsAsTheReader() = runTest {
        val run = IdentificationExperiment.rehearse()
        val over = run.withRead("\r".repeat(257) + first + second + last + ">")
        val a = requireNotNull(IdentificationHistory.analyze(over.report())).routes.first()
        assertNull(a.partNumber)
        assertTrue(a.result.contains("limit"))
        val valid = run.withRead(first + second + last + ">")
        val tooMany = valid.copy(preflightChunks = listOf(ReplayChunk(1, "\r\n".repeat(240))))
        assertNull(IdentificationHistory.analyze(tooMany.report())?.routes?.first()?.partNumber)
        val crlf = valid.copy(preflightChunks = listOf(ReplayChunk(1, "\r\n".repeat(140))))
        assertEquals("TEST1234567", IdentificationHistory.analyze(crlf.report())?.routes?.first()?.partNumber)
        val tooLarge = valid.copy(preflightChunks = listOf(ReplayChunk(1, " ".repeat(65_536))))
        assertNull(IdentificationHistory.analyze(tooLarge.report()))
    }

    @Test fun shortPositiveKeepsItsExactCountWithoutShowingAPartNumber() = runTest {
        val report = IdentificationExperiment.rehearse().withRead("793 04 62 F1 87 41\r>").report()
        val review = requireNotNull(IdentificationHistory.analyze(report))
        val a = review.routes.first()
        assertEquals(4, a.byteCount)
        assertEquals(listOf(0x62, 0xf1, 0x87, 0x41), a.payload)
        assertTrue(a.result.contains("4/14"))
        assertNull(a.partNumber)
        assertNull(review.routes.last().byteCount)
    }

    @Test fun badInputsAndMixedProvenanceNeverBecomeRealObservations() = runTest {
        val run = IdentificationExperiment.rehearse()
        for (bad in listOf("invalid", "{}", "[".repeat(2_000_001), run.report().replace("SYNTHETIC", "RAW_CAPTURE"),
            run.report().replace("ATCRA793", "ATCRA77E"), run.report().replace("ATSH714", "ATSH729"),
            run.report().replace("ATFCSH729", "ATFCSH714"))) assertNull(IdentificationHistory.analyze(bad))
        val stopped = """{"plan":"${IdentificationExperiment.PLAN_ID}","outcome":"NOT_STARTED","vehicleRequestsAttempted":0}"""
        assertTrue(requireNotNull(IdentificationHistory.analyze(stopped)).routes.all { it.byteCount == null })
    }
}
