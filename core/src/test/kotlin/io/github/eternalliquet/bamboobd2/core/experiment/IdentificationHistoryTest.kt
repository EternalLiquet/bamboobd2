package io.github.eternalliquet.bamboobd2.core.experiment

import io.github.eternalliquet.bamboobd2.core.protocol.ReplayChunk
import io.github.eternalliquet.bamboobd2.core.protocol.ReplayStep
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class IdentificationHistoryTest {
    private fun ExperimentResult.report() = """{"plan":"${recording.id}","experiment":""" + privateReport() + "}"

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
