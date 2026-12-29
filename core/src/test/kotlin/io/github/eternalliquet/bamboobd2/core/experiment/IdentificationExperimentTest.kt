package io.github.eternalliquet.bamboobd2.core.experiment

import io.github.eternalliquet.bamboobd2.core.protocol.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IdentificationExperimentTest {
    @Test fun identificationStopsBeforeAnyVehicleReadWhenAtiDoesNotIdentifyTheScanner() = runTest {
        val bad = listOf("", "OK", "LV RESET", "ERR94", "ACT ALERT", "?", "ATI", "ELM327", "ELM327 v1.5 LV RESET",
            "ELM327 v1.5\rOK", "ELM327 v1.5\rELM327 v1.5", "private text", "ELM327 simulated")
        for (plan in IdentificationPlan.entries.filter { it.liveAllowed }) for (line in bad) {
            val script = ExperimentScript(identification = line, split = true, echo = true)
            val result = IdentificationExperiment.runLive(ExperimentLiveSentinel(script, listOf(">")), testScheduler.timeSource, plan)
            assertEquals("$line in $plan", ExperimentOutcome.STOPPED, result.outcome)
            assertEquals(listOf("ATPC", "ATD", "ATM0", "ATI"), script.writes)
            assertTrue(result.requiresAdapterPowerCycle)
            assertFalse(result.summary.contains("private text"))
        }
    }

    @Test fun versionReplyMayBeEchoedAndSplitAcrossChunks() = runTest {
        for (label in listOf("ELM327 v1.5", "ELM327 v1.4b", "elm327 V2.3", "ELM327  v1.5")) {
            val script = ExperimentScript(identification = label, split = true, echo = true)
            val result = IdentificationExperiment.runLive(ExperimentLiveSentinel(script, listOf(">")), testScheduler.timeSource)
            assertEquals(label, ExperimentOutcome.OBSERVED, result.outcome)
            assertEquals(IdentificationExperiment.commands, script.writes)
        }
    }

    @Test fun twoFixedRawReadsAndNoOtherVehicleTraffic() = runTest {
        val t = ExperimentScript()
        val r = IdentificationExperiment.run(t, testScheduler.timeSource)
        assertEquals(ExperimentOutcome.OBSERVED, r.outcome)
        assertEquals(listOf("0322F18700000000", "0322F18700000000"), t.writes.filter { !it.startsWith("AT") })
        assertEquals(listOf("ATPC", "ATD", "ATM0", "ATI", "ATE0", "ATL0", "ATS1", "ATH1", "ATD0",
            "ATR1", "ATAT0", "ATST7D", "ATTP6", "ATCAF0", "ATCFC0", "ATCEA", "ATAL",
            "ATSH729", "ATCRA793", "ATFCSH729", "ATFCSD30020A", "ATFCSM1", "ATCFC1", "ATBI", "0322F18700000000",
            "ATCFC0", "ATPC", "ATCAF0", "ATCEA", "ATAL", "ATSH714", "ATCRA77E", "ATFCSH714",
            "ATFCSD30020A", "ATFCSM1", "ATCFC1", "ATBI", "0322F18700000000"), t.writes)
        assertEquals(IdentificationExperiment.commands, t.writes)
        for (command in listOf("ATFCSH729", "ATFCSD30020A", "ATFCSM1", "ATCFC1", "30020A0000000000"))
            assertTrue(RequestPolicy.evaluate(command) is PolicyDecision.Rejected)
        assertEquals(1000L, testScheduler.currentTime)
        assertEquals("SYNTHETIC", r.recording.provenance)
        assertTrue(r.explanation.contains("unknown", true))
        assertTrue(RequestPolicy.evaluate("0322F18700000000") is PolicyDecision.Rejected)
    }
    @Test fun revisedPreviewKeepsBothModuleIdentitiesUnverified() {
        val preview = IdentificationExperiment.preview()
        assertTrue(preview.contains("714 -> 77E"))
        assertTrue(preview.contains("module identity unknown"))
        assertTrue(preview.contains("Golf"))
        assertFalse(preview.contains("reported PCM"))
        assertFalse(preview.contains("717"))
        assertFalse(preview.contains("781"))
        assertTrue(preview.contains("before the app"))
        assertTrue(preview.contains("ATFCSH729"))
        assertTrue(preview.contains("ATFCSH714"))
        assertEquals("two-endpoint-f187-adapter-flow-control-v6", IdentificationExperiment.PLAN_ID)
    }

    private val first = "793 10 0E 62 F1 87 54 45 53\r"
    private val rest = "793 21 54 31 32 33 34 35 36\r793 22 37 00 00 00 00 00 00\r>"

    private val bOnlyWrites = listOf(
        "ATPC", "ATD", "ATM0", "ATI", "ATE0", "ATL0", "ATS1", "ATH1", "ATD0",
        "ATR1", "ATAT0", "ATST7D", "ATTP6", "ATCAF0", "ATCFC0", "ATCEA", "ATAL",
        "ATSH714", "ATCRA77E", "ATFCSH714", "ATFCSD30020A", "ATFCSM1", "ATCFC1", "ATBI",
        "0322F18700000000",
    )
    private val firstB = first.replace("793", "77E")
    private val restB = rest.replace("793", "77E")

    @Test fun bOnlyPreviewRehearsalAndLiveEntryUseTheSameSingleReadWithoutARouteChange() = runTest {
        val plan = IdentificationPlan.B_ONLY
        assertEquals("single-endpoint-b-f187-adapter-flow-control-v7", plan.id)
        assertEquals(bOnlyWrites, IdentificationExperiment.commandsFor(plan))
        for (command in listOf("ATSH714", "ATCRA77E", "ATFCSH714", "0322F18700000000"))
            assertTrue(RequestPolicy.evaluate(command) is PolicyDecision.Rejected)
        val preview = IdentificationExperiment.preview(plan)
        assertTrue(preview.contains(plan.id))
        assertTrue(preview.contains("714 -> 77E"))
        assertTrue(preview.contains("At most one F187 request"))
        assertFalse(listOf("729", "793", "Wait at least").any { it in preview })
        assertEquals(bOnlyWrites.mapIndexed { index, command -> "${index + 1}. $command\\r" },
            preview.lines().filter { it.endsWith("\\r") })

        val rehearsal = IdentificationExperiment.rehearse(plan)
        assertEquals(ExperimentOutcome.OBSERVED, rehearsal.outcome)
        assertEquals("SYNTHETIC", rehearsal.recording.provenance)
        assertEquals(plan.id, rehearsal.recording.id)
        assertEquals(bOnlyWrites, rehearsal.recording.steps.map { it.request })
        val script = ExperimentScript(firstB + restB, split = true, echo = true)
        val transport = ExperimentLiveSentinel(script, listOf(">"))
        val result = IdentificationExperiment.runLive(transport, testScheduler.timeSource, plan = plan) {
            assertEquals(plan.id, it.recording.id)
        }
        assertEquals(ExperimentOutcome.OBSERVED, result.outcome)
        assertEquals("RAW_CAPTURE", result.recording.provenance)
        assertTrue(result.explanation.contains("B (714 -> 77E)"))
        assertTrue(result.explanation.contains("TEST1234567"))
        assertEquals(bOnlyWrites, script.writes)
        assertTrue(result.requiresAdapterPowerCycle)
        assertEquals(0L, testScheduler.currentTime)
    }

    @Test fun bOnlyStopsAtFailedSetupOrAnInvalidReplyAndNeverRetries() = runTest {
        val plan = IdentificationPlan.B_ONLY
        for (reject in listOf("ATPC", "ATCRA77E", "ATFCSH714", "ATCFC1", "ATBI")) {
            val script = ExperimentScript(reject = reject)
            val result = IdentificationExperiment.run(script, testScheduler.timeSource, plan)
            assertEquals(ExperimentOutcome.STOPPED, result.outcome)
            assertEquals(bOnlyWrites.takeWhile { it != reject } + reject, script.writes)
        }
        for (reply in listOf(first + rest, firstB + rest, firstB + ">", firstB + "NO DATA\r>",
            firstB + "77E 22 38\r>", "77E 03 7F 22 33\r>", "\r".repeat(257), "x".repeat(65_537))) {
            val script = ExperimentScript(reply)
            val result = IdentificationExperiment.run(script, testScheduler.timeSource, plan)
            assertEquals(ExperimentOutcome.STOPPED, result.outcome)
            assertEquals(bOnlyWrites, script.writes)
            if (reply.startsWith(firstB)) assertTrue(result.summary.contains("6/14"))
        }
    }

    @Test fun bOnlyRetainsDeadlinesAndCancellationWithoutFollowUp() = runTest {
        val plan = IdentificationPlan.B_ONLY
        for ((reply, deadline) in listOf(firstB to 2000L, "77E 03 7F 22 78\r" to 5000L)) {
            val start = testScheduler.currentTime
            val script = ExperimentScript(reply, stallAfter = true)
            val result = IdentificationExperiment.run(script, testScheduler.timeSource, plan)
            assertEquals(ExperimentOutcome.STOPPED, result.outcome)
            assertEquals(deadline, testScheduler.currentTime - start)
            assertEquals(bOnlyWrites, script.writes)
        }
        val script = ExperimentScript(firstB, stallAfter = true)
        val transport = ExperimentLiveSentinel(script, listOf(">"))
        var last: ExperimentResult? = null
        val job = launch { IdentificationExperiment.runLive(transport, testScheduler.timeSource, plan) { last = it } }
        testScheduler.runCurrent()
        job.cancelAndJoin()
        assertEquals(ExperimentOutcome.CANCELLED, last!!.outcome)
        assertEquals(plan.id, last!!.recording.id)
        assertTrue(last!!.requiresAdapterPowerCycle)
        assertEquals(bOnlyWrites, script.writes)
    }

    @Test fun completeReplyInOneExchangeEvenAfterPendingOrSplitBetweenBytes() = runTest {
        for (prefix in listOf("", "793 03 7F 22 78 00 00 00 00\r")) {
            val t = ExperimentScript(prefix + first + rest, split = prefix.isNotEmpty())
            val r = IdentificationExperiment.run(t, testScheduler.timeSource)
            assertEquals(ExperimentOutcome.OBSERVED, r.outcome)
            assertTrue(r.explanation.contains("TEST1234567"))
            assertEquals(listOf("0322F18700000000", "0322F18700000000"), t.writes.filterNot { it.startsWith("AT") })
            assertTrue(r.recording.source.contains("adapter-managed"))
        }
    }

    @Test fun shortPositiveReplyNeverCompletesTheFixedPartNumberRead() = runTest {
        val script = ExperimentScript("793 04 62 F1 87 41 00 00 00\r>")
        val result = IdentificationExperiment.run(script, testScheduler.timeSource)
        assertEquals(ExperimentOutcome.STOPPED, result.outcome)
        assertEquals("The scanner returned a shorter reply than expected (4/14 bytes).", result.summary)
        assertFalse(result.explanation.contains("Complete F187"))
        assertEquals(1, script.writes.count { it == IdentificationExperiment.RAW_REQUEST })
    }

    @Test fun unsupportedFlowControlStopsBeforeTheAffectedRead() = runTest {
        for (reject in listOf("ATFCSH729", "ATFCSD30020A", "ATFCSM1", "ATCFC1", "ATFCSH714")) {
            val t = ExperimentScript(reject = reject)
            val r = IdentificationExperiment.run(t, testScheduler.timeSource)
            assertEquals(ExperimentOutcome.STOPPED, r.outcome)
            assertEquals(reject, t.writes.last())
            assertTrue(r.explanation.contains(reject))
            assertEquals(if (reject == "ATFCSH714") 1 else 0, t.writes.count { !it.startsWith("AT") })
        }
    }

    @Test fun delayedPromptAndNoDataBothPreservePartialEvidenceWithoutHostContinuation() = runTest {
        for (end in listOf(">", "NO DATA\r>")) {
            val t = ExperimentScript(first, delayedEnd = end)
            val r = IdentificationExperiment.run(t, testScheduler.timeSource)
            assertEquals(ExperimentOutcome.STOPPED, r.outcome)
            assertEquals(listOf("0322F18700000000"), t.writes.filterNot { it.startsWith("AT") })
            assertEquals(listOf(0L, 520L), r.recording.steps.last().chunks.map { it.atMillis })
            assertTrue(r.summary.contains("6/14"))
            if (end != ">") assertTrue(r.explanation.contains("NO DATA"))
            assertFalse(r.explanation.contains("Malformed"))
            assertFalse(r.explanation.contains("awaiting"))
        }
    }

    @Test fun oldManualAttemptIsInterpretedOfflineOnlyAndOnlyWhenUnambiguous() {
        val old = "two-endpoint-f187-manual-flow-control-v5"
        val steps = listOf(
            ReplayStep("0322F18700000000", listOf(ReplayChunk(65, first), ReplayChunk(585, "\r>"))),
            ReplayStep("30020A0000000000", listOf(ReplayChunk(570, "NO DATA\r\r>"))),
        )
        val script = ReplayScript(old, "constructed", "SYNTHETIC", "constructed", "software test", steps = steps)
        val r = ExperimentResult(ExperimentOutcome.STOPPED, "awaiting terminal prompt", script, false,
            requestAtMillis = listOf(0, 587))
        val report = """{"plan":"$old","experiment":""" + r.privateReport() + "}"
        val correction = requireNotNull(IdentificationExperiment.previousReportNote(report))
        val review = requireNotNull(IdentificationHistory.analyze(report))
        assertEquals(5, review.planVersion)
        assertEquals(old, review.planId)
        assertTrue(review.synthetic)
        assertEquals(correction, review.note)
        assertTrue(review.routes.isEmpty())
        assertTrue(correction.contains("6/14"))
        assertTrue(correction.contains("NO DATA"))
        assertTrue(correction.contains("attempted"))
        assertFalse(correction.contains("awaiting"))
        for (other in listOf("{}", report.replace(old, IdentificationExperiment.PLAN_ID),
            report.replace("NO DATA", "CAN ERROR"), report.replace("30020A0000000000", "unknown"),
            report.replace("10 0E", "10 0F"), report.replace("793 ", "792 ")))
            assertNull(IdentificationExperiment.previousReportNote(other))
    }

    @Test fun malformedOrIncompleteFlowReplyStopsWithoutSecondEndpointOrRetry() = runTest {
        for (reply in listOf(
            "793 22 37 00 00 00 00 00 00\r>",
            "792 21 54 31 32 33 34 35 36\r>",
            "793 21 54 31 32\r>",
            "793 21 54 31 32 33 34 35 36\r>",
            "793 21 54 31 32 33 34 35 36\r793 21 37 00 00 00 00 00 00\r>",
            "793 21 54 31 32 33 34 35 36\r793 22 37 00 00 00 00 00 00\r793 23 00\r>",
            first + rest, "NO DATA\r>", ">")) {
            val t = ExperimentScript(first + reply)
            val r = IdentificationExperiment.run(t, testScheduler.timeSource)
            assertEquals(reply, ExperimentOutcome.STOPPED, r.outcome)
            assertEquals(listOf("0322F18700000000"), t.writes.filter { !it.startsWith("AT") })
            assertFalse(t.writes.contains("ATSH714"))
        }
    }
    @Test fun firstFrameWithoutPromptOrWrongLengthStopsBeforeB() = runTest {
        for (reply in listOf("793 10 0E 62 F1 87 54 45 53\r", "793 10 0F 62 F1 87 54 45 53\r>",
            "793 10 0E 62 F1 89 54 45 53\r>")) {
            val t = ExperimentScript(reply, stallAfter = true)
            assertEquals(ExperimentOutcome.STOPPED, IdentificationExperiment.run(t, testScheduler.timeSource).outcome)
            assertEquals(listOf("0322F18700000000"), t.writes.filter { !it.startsWith("AT") })
        }
    }
    @Test fun flowControlTimeoutNeverRetriesAndCancellationNeverSendsAnotherFrame() = runTest {
        val t = ExperimentScript(first + "\r", stallAfter = true)
        val before = testScheduler.currentTime
        assertEquals(ExperimentOutcome.STOPPED, IdentificationExperiment.run(t, testScheduler.timeSource).outcome)
        assertEquals(2000L, testScheduler.currentTime - before)
        assertEquals(listOf("0322F18700000000"), t.writes.filter { !it.startsWith("AT") })
        val cancel = ExperimentScript("793 10 0E 62 F1 87 54 45 53\r", stallAfter = true)
        val job = launch { IdentificationExperiment.run(cancel, testScheduler.timeSource) }
        testScheduler.runCurrent()
        job.cancelAndJoin()
        assertEquals(listOf("0322F18700000000"), cancel.writes.filter { !it.startsWith("AT") })
    }
    @Test fun noDataAndSupportedNegativesAndPendingPromptPermitB() = runTest {
        for (reply in listOf("NO DATA\r>", "793 03 7F 22 11 00 00 00 00\r>", "793 03 7F 22 31 00 00 00 00\r>", "793 03 7F 22 78 00 00 00 00\r>")) {
            val t = ExperimentScript(reply)
            assertEquals(ExperimentOutcome.OBSERVED, IdentificationExperiment.run(t, testScheduler.timeSource).outcome)
            assertEquals(2, t.writes.count { !it.startsWith("AT") })
        }
    }
    @Test fun malformedMismatchedDenialAndConsecutiveFrameAbortBeforeB() = runTest {
        for (reply in listOf("793 04 62 F1 89 41 00 00 00\r>", "792 04 62 F1 87 41 00 00 00\r>", "793 03 7F 22 33 00 00 00 00\r>", "793 03 7F 22 22 00 00 00 00\r>", "793 21 41 42 43 44 45 46 47\r>", "793 10 07 62 F1 87 41 42 43\r>", "SEARCHING...\r>", "CAN ERROR\r>", "793 09 62 F1 87 41 00 00 00\r>")) {
            val t = ExperimentScript(reply)
            assertEquals(reply, ExperimentOutcome.STOPPED, IdentificationExperiment.run(t, testScheduler.timeSource).outcome)
            assertFalse(t.writes.contains("ATSH714"))
            assertEquals("0322F18700000000", t.writes.last())
        }
    }
    @Test fun splitLinesAndEchoAreHandled() = runTest {
        val t = ExperimentScript(split = true, echo = true)
        assertEquals(ExperimentOutcome.OBSERVED, IdentificationExperiment.run(t, testScheduler.timeSource).outcome)
    }
    @Test fun unsupportedSetupStopsWithoutCleanup() = runTest {
        val t = ExperimentScript(setupReply = "?\r>")
        assertEquals(ExperimentOutcome.STOPPED, IdentificationExperiment.run(t, testScheduler.timeSource).outcome)
        assertEquals(listOf("ATPC"), t.writes)
    }
    @Test fun partialWriteIsNeverRetried() = runTest {
        val t = ExperimentScript(failWrite = true)
        val r = IdentificationExperiment.run(t, testScheduler.timeSource)
        assertEquals(ExperimentOutcome.STOPPED, r.outcome)
        assertEquals(listOf("ATPC"), t.writes)
        assertEquals(listOf("ATPC"), r.recording.steps.map { it.request })
    }
    @Test fun emptyChunksAndCapsAbort() = runTest {
        for (reply in listOf("", "x".repeat(65537), "\r".repeat(257))) {
            val t = ExperimentScript(setupReply = reply)
            assertEquals(ExperimentOutcome.STOPPED, IdentificationExperiment.run(t, testScheduler.timeSource).outcome)
            assertEquals(listOf("ATPC"), t.writes)
        }
    }
    @Test fun missingPromptStopsAtTwoSecondsAndPendingCannotRestartFiveSeconds() = runTest {
        for ((reply, deadline) in listOf(first + rest.dropLast(1) to 2000L, "793 03 7F 22 78 00 00 00 00\r" to 5000L)) {
            val start = testScheduler.currentTime
            val t = ExperimentScript(reply, stallAfter = true)
            assertEquals(ExperimentOutcome.STOPPED, IdentificationExperiment.run(t, testScheduler.timeSource).outcome)
            assertEquals(deadline, testScheduler.currentTime - start)
            assertFalse(t.writes.contains("ATSH714"))
        }
    }
    @Test fun repeatedPendingDoesNotRestartDeadlineAndFinalCanComplete() = runTest {
        val start = testScheduler.currentTime
        val repeating = ExperimentScript("793 03 7F 22 78 00 00 00 00\r", repeatPending = true)
        val result = IdentificationExperiment.run(repeating, testScheduler.timeSource)
        assertEquals(ExperimentOutcome.STOPPED, result.outcome)
        assertTrue(result.explanation.contains("Pending/incomplete"))
        assertEquals(5000L, testScheduler.currentTime - start)
        assertEquals(1, repeating.writes.count { !it.startsWith("AT") })
        val final = ExperimentScript("793 03 7F 22 78 00 00 00 00\r" + first + rest)
        assertEquals(ExperimentOutcome.OBSERVED, IdentificationExperiment.run(final, testScheduler.timeSource).outcome)
    }
    @Test fun cancellationInSettlingGapNeverConfiguresB() = runTest {
        val t = ExperimentScript()
        var result: ExperimentResult? = null
        val job = launch { IdentificationExperiment.run(t, testScheduler.timeSource) { result = it } }
        testScheduler.runCurrent()
        assertEquals(1, t.writes.count { !it.startsWith("AT") })
        job.cancelAndJoin()
        assertEquals(ExperimentOutcome.CANCELLED, result!!.outcome)
        assertFalse(t.writes.contains("ATSH714"))
    }
    @Test fun totalDeadlineIncludesSetupAndSettling() = runTest {
        val t = ExperimentScript(latencyMs = 1999L)
        assertEquals(ExperimentOutcome.STOPPED, IdentificationExperiment.run(t, testScheduler.timeSource).outcome)
        assertEquals(60000L, testScheduler.currentTime)
    }
    @Test fun liveAndReplayRefusedBeforeAnyWrite() = runTest {
        for (plan in IdentificationPlan.entries) for (t in listOf(ExperimentLiveSentinel(), ExperimentReplaySentinel())) {
            try { IdentificationExperiment.run(t, plan = plan); fail("must reject") } catch (_: IllegalArgumentException) { }
            assertEquals(0, if (t is ExperimentLiveSentinel) t.writes else (t as ExperimentReplaySentinel).writes)
        }
    }
    @Test fun silentNewConnectionStartsWithAtpcAndCompletesFixedReads() = runTest {
        val script = ExperimentScript()
        val result = IdentificationExperiment.runLive(ExperimentLiveSentinel(script, stall = true), testScheduler.timeSource)
        assertEquals(ExperimentOutcome.OBSERVED, result.outcome)
        assertEquals("ATPC", script.writes.first())
        assertEquals(2, script.writes.count { it == "0322F18700000000" })
    }
    @Test fun liveRetainsOptionalStartupPromptBeforeExactFixedSequence() = runTest {
        val script = ExperimentScript()
        val transport = ExperimentLiveSentinel(script, listOf("ELM327 v1.4\r\n", ">"))
        val result = IdentificationExperiment.runLive(transport, testScheduler.timeSource)
        assertEquals(ExperimentOutcome.OBSERVED, result.outcome)
        assertEquals(IdentificationExperiment.commands, script.writes)
        assertEquals("RAW_CAPTURE", result.recording.provenance)
        assertEquals("capture", result.recording.sourceTier)
        assertEquals(listOf("ELM327 v1.4\r\n", ">"), result.preflightChunks.map { it.text })
        assertEquals(result.recording.steps.size, result.requestAtMillis.size)
        assertEquals(1000L, result.requestAtMillis.last())
        assertTrue(result.privateReport().contains("RAW_CAPTURE"))
        assertTrue(result.privateReport().contains("preflightChunks"))
        assertFalse(result.explanation.contains("Synthetic"))
    }
    @Test fun simulatedServiceRecordsCannotEvenStartPreflight() = runTest {
        val transport = ExperimentLiveSentinel() // fails immediately on any read
        try {
            IdentificationExperiment.runLive(transport, testScheduler.timeSource, IdentificationPlan.CLUSTER_READ)
            fail("Offline plan accepted")
        } catch (_: IllegalArgumentException) {
            assertEquals(0, transport.writes)
        }
    }

    @Test fun liveEntryUsesOnlyTheFixedPartReadAndOneBoundedContinuationOnB() = runTest {
        val first = "77E 10 0E 62 F1 87 37 50 35\r>"
        val continuation = "77E 21 39 32 30 39 30 31 42\r77E 22 42 00 00 00 00 00 00\r>"
        val plan = IdentificationPlan.B_HOST
        val fc = "30020A0000000000"
        val preview = IdentificationExperiment.preview(plan)
        assertTrue(preview.contains(fc) && preview.contains("ATST19"))
        for (response in listOf(first, first.replace("0E", "0F"), first.replace("77E","793"),
            first.replace("87","89"), first.dropLast(1), first + "junk", "77E 03 7F 22 78\r>", "77E 05 62 F1 87 37 50\r>")) {
            val script = ExperimentScript(firstReply = response, secondReply = continuation)
            val run = IdentificationExperiment.runLive(ExperimentLiveSentinel(script, listOf(">")), testScheduler.timeSource, plan)
            val ok = response == first
            assertEquals(if (ok) ExperimentOutcome.OBSERVED else ExperimentOutcome.STOPPED, run.outcome)
            assertEquals(listOf("ATPC", "ATD", "ATM0", "ATI", "ATE0", "ATL0", "ATS1", "ATH1", "ATD0", "ATR1",
                "ATAT0", "ATST19", "ATTP6", "ATCAF0", "ATCFC0", "ATCEA", "ATAL", "ATSH714", "ATCRA77E", "ATBI",
                "0322F18700000000") + if (ok) listOf(fc) else emptyList(), script.writes)
            assertTrue(run.requiresAdapterPowerCycle)
            val review = requireNotNull(IdentificationHistory.analyze(
                "{\"plan\":\"" + plan.id + "\",\"experiment\":" + run.privateReport() + "}"
            ))
            assertEquals(9, review.planVersion)
            assertEquals(if (ok) "7P5920901BB" else null, review.routes.single().partNumber)
            assertFalse(run.summary.contains("7P5"))
        }
    }

    @Test fun liveStartupDisconnectIsReportedBeforeAnyWrite() = runTest {
        val transport = ExperimentLiveSentinel(ExperimentScript())
        val result = IdentificationExperiment.runLive(transport, testScheduler.timeSource)
        assertEquals(ExperimentOutcome.STOPPED, result.outcome)
        assertEquals("The scanner disconnected.", result.summary)
        assertEquals(0, transport.writes)
        assertTrue(result.recording.steps.isEmpty())
    }

    @Test fun historyPreservesSelectedPlanWhenPreflightExceedsLineLimit() = runTest {
        val noise = listOf("\r".repeat(256), "\r")
        for (plan in IdentificationPlan.entries.filter { it.liveAllowed }) {
            val transport = ExperimentLiveSentinel(ExperimentScript(), noise, stall = true)
            val result = IdentificationExperiment.runLive(transport, testScheduler.timeSource, plan)
            assertEquals(ExperimentOutcome.STOPPED, result.outcome)
            assertEquals(0, transport.writes)
            assertEquals(noise, result.preflightChunks.map { it.text })
            fun review(r: ExperimentResult) = IdentificationHistory.analyze(
                """{"plan":"${plan.id}","experiment":""" + r.privateReport() + "}"
            )
            val history = requireNotNull(review(result))
            assertEquals(plan.id, history.planId)
            assertEquals(if (plan == IdentificationPlan.BOTH) listOf("A", "B") else listOf("B"),
                history.routes.map { it.route })
            assertTrue(history.routes.all { it.result == "Not attempted" && it.byteCount == null })
            assertTrue(history.note.orEmpty().contains("line limit"))
            assertNull(review(result.copy(outcome = ExperimentOutcome.OBSERVED)))
            assertNull(review(result.copy(requestAtMillis = listOf(0L))))
            val later = IdentificationExperiment.rehearse(plan)
            assertNull(review(later.copy(preflightChunks = result.preflightChunks, outcome = ExperimentOutcome.STOPPED)))
        }
    }

    @Test fun liveUnsettledStartupNeverWritesAndRetainsEvidence() = runTest {
        for (plan in IdentificationPlan.entries.filter { it.liveAllowed }) {
            for (initial in listOf(listOf("OK>"), listOf(">junk"), listOf("unfinished"))) {
                val transport = ExperimentLiveSentinel(ExperimentScript(), initial, stall = true)
                val result = IdentificationExperiment.runLive(transport, testScheduler.timeSource, plan) {
                    assertEquals(plan.id, it.recording.id)
                }
                assertEquals(ExperimentOutcome.STOPPED, result.outcome)
                assertEquals(0, transport.writes)
                assertTrue(result.recording.steps.isEmpty())
                assertFalse(result.requiresAdapterPowerCycle)
                assertEquals(initial, result.preflightChunks.map { it.text })
            }
        }
    }
    @Test fun liveRefusesFakeAndReplayAndCancelsPassiveWaitWithoutWrite() = runTest {
        for (plan in IdentificationPlan.entries) for (transport in listOf(ExperimentScript(), ExperimentReplaySentinel())) {
            try { IdentificationExperiment.runLive(transport, plan = plan); fail("must reject non-live") }
            catch (_: IllegalArgumentException) { }
        }
        val transport = ExperimentLiveSentinel(ExperimentScript(), stall = true)
        var last: ExperimentResult? = null
        val job = launch { IdentificationExperiment.runLive(transport, testScheduler.timeSource) { last = it } }
        testScheduler.runCurrent()
        job.cancelAndJoin()
        assertEquals(ExperimentOutcome.CANCELLED, last!!.outcome)
        assertEquals("RAW_CAPTURE", last!!.recording.provenance)
        assertEquals(0, transport.writes)
    }
    @Test fun cancellationPublishesPartialWithoutMoreWrites() = runTest {
        var last: ExperimentResult? = null
        val t = ExperimentStall()
        val job = launch { IdentificationExperiment.run(t, testScheduler.timeSource) { last = it } }
        testScheduler.runCurrent()
        job.cancelAndJoin()
        assertEquals(ExperimentOutcome.CANCELLED, last!!.outcome)
        assertEquals(listOf("ATPC"), last!!.recording.steps.map { it.request })
        assertEquals(1, t.writes)
    }
    @Test fun callerTimeoutIsCancelledAndSetupDeadlineIsBounded() = runTest {
        var last: ExperimentResult? = null
        withTimeoutOrNull(10) { IdentificationExperiment.run(ExperimentStall(), testScheduler.timeSource) { last = it } }
        assertEquals(ExperimentOutcome.CANCELLED, last!!.outcome)
        val start = testScheduler.currentTime
        val timeout = IdentificationExperiment.run(ExperimentStall(), testScheduler.timeSource)
        assertEquals(ExperimentOutcome.STOPPED, timeout.outcome)
        assertEquals("The scanner timed out.", timeout.summary)
        assertEquals(2000L, testScheduler.currentTime - start)
    }
}

private class ExperimentScript(
    private val firstReply: String = "793 10 0E 62 F1 87 54 45 53\r793 21 54 31 32 33 34 35 36\r793 22 37 00 00 00 00 00 00\r>",
    private val secondReply: String? = null,
    private val delayedEnd: String? = null,
    private val reject: String? = null,
    private val setupReply: String = "OK\r>",
    private val split: Boolean = false,
    private val echo: Boolean = false,
    private val failWrite: Boolean = false,
    private val stallAfter: Boolean = false,
    private val repeatPending: Boolean = false,
    private val latencyMs: Long = 0,
    private val identification: String = "ELM327 v1.5",
) : AdapterTransport {
    override val kind = TransportKind.FAKE
    val writes = mutableListOf<String>()
    private val queue = ArrayDeque<ByteArray>()
    private var reads = 0
    private var sentEnd = false
    override suspend fun write(request: Request) {
        writes += request.text
        if (failWrite) throw TransportClosedException("uncertain write")
        val body = when {
            request.text == reject -> "?\r>"
            request.text == "ATI" -> "$identification\r>"
            request.kind == Request.Kind.ADAPTER -> setupReply
            reads++ == 0 -> firstReply
            secondReply != null -> secondReply
            else -> "77E 10 0E 62 F1 87 54 45 53\r77E 21 54 31 32 33 34 35 36\r77E 22 38 00 00 00 00 00 00\r>"
        }
        val text = (if (echo) request.text + "\r\n" else "") + body
        if (split && text.isNotEmpty()) text.forEach { queue.add(byteArrayOf(it.code.toByte())) }
        else queue.add(text.toByteArray())
    }
    override suspend fun read(): ByteArray? {
        delay(latencyMs)
        queue.removeFirstOrNull()?.let { return it }
        if (reads == 1 && delayedEnd != null && !sentEnd) {
            sentEnd = true
            delay(520L)
            return delayedEnd.toByteArray()
        }
        if (repeatPending) { delay(1000L); return "793 03 7F 22 78 00 00 00 00\r".toByteArray() }
        return if (stallAfter) awaitCancellation() else null
    }
}
private class ExperimentLiveSentinel(
    private val delegate: AdapterTransport? = null,
    preflight: List<String> = emptyList(),
    private val stall: Boolean = false,
) : AdapterTransport {
    override val kind = TransportKind.LIVE
    var writes = 0
    private val initial = ArrayDeque(preflight.map { it.toByteArray() })
    override suspend fun write(request: Request) { writes++; delegate?.write(request) }
    override suspend fun read(): ByteArray? {
        check(delegate != null) { "Must not read" }
        initial.removeFirstOrNull()?.let { return it }
        return if (writes == 0 && stall) awaitCancellation() else delegate.read()
    }
}
private class ExperimentStall : AdapterTransport {
    override val kind = TransportKind.FAKE
    var writes = 0
    override suspend fun write(request: Request) { writes++; awaitCancellation() }
    override suspend fun read(): ByteArray? = awaitCancellation()
}

private class ExperimentReplaySentinel : AdapterTransport {
    override val kind = TransportKind.REPLAY
    var writes = 0
    override suspend fun write(request: Request) { writes++ }
    override suspend fun read(): ByteArray? = error("Must not read")
}
