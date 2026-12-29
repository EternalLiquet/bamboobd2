package io.github.eternalliquet.bamboobd2.core.experiment

import io.github.eternalliquet.bamboobd2.core.protocol.*
import kotlin.time.TimeSource
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

/** Every reply here is constructed. Passing says nothing about a vehicle or the owner's scanner. */
@OptIn(ExperimentalCoroutinesApi::class)
class ClusterReadTest {
    private val plan = IdentificationPlan.CLUSTER_READ
    private val fc = "30000A0000000000"
    private fun read(id: String) = "0322${id}00000000"
    private val setup = listOf("ATPC", "ATD", "ATM0", "ATI", "ATE0", "ATL0", "ATS1", "ATH1", "ATD0", "ATR1", "ATAT0",
        "ATST19", "ATTP6", "ATCAF0", "ATCFC0", "ATCEA", "ATAL", "ATSH714", "ATCRA77E", "ATBI")

    private val first = "77E 10 0E 62 F1 87 37 50 35\r>"
    private val rest = "77E 21 39 32 30 39 30 31 42\r77E 22 42 00 00 00 00 00 00\r>"
    private val pendingReply = "77E 03 7F 22 78 00 00 00 00\r>"
    private fun short(id: String) = "77E 07 62 ${id.take(2)} ${id.drop(2)} 01 02 03 04\r>"
    private val good = mapOf(
        read("F187") to listOf(first), fc to listOf(rest),
        read("0351") to listOf(short("0351")), read("0352") to listOf(short("0352")),
        read("0353") to listOf(short("0353")), read("0354") to listOf(short("0354")),
    )

    private val permitted = setOf(read("F187"), read("0351"), read("0352"), read("0353"), read("0354"), fc)
    private fun ClusterScript.frames() = writes.filterNot { it.startsWith("AT") }.also { sent ->
        assertTrue("$sent", permitted.containsAll(sent))
        assertEquals("a read was repeated", sent.count { it.startsWith("0322") }, sent.filter { it.startsWith("0322") }.distinct().size)
    }
    private suspend fun run(script: ClusterScript, time: TimeSource, onUpdate: (ExperimentResult) -> Unit = {}) =
        IdentificationExperiment.run(script, time, plan, onUpdate)
    private fun ExperimentResult.report() = """{"plan":"${recording.id}","experiment":""" + privateReport() + "}"

    @Test fun readsTheNumberThenFourRecordsWithHostFlowControlOnly() = runTest {
        val script = ClusterScript(good, testScheduler.timeSource)
        val result = run(script, testScheduler.timeSource)
        assertEquals(result.explanation, ExperimentOutcome.OBSERVED, result.outcome)
        assertEquals(setup + listOf(read("F187"), fc, read("0351"), read("0352"), read("0353"), read("0354")), script.writes)
        assertFalse(script.writes.any { it.startsWith("ATFC") || it == "ATCFC1" })
        assertTrue(result.explanation.contains("7P5920901BB"))
        assertTrue(result.explanation.contains("0353: 01 02 03 04."))
        assertFalse("identifier text stays out of the summary", result.summary.contains("7P5"))
        assertTrue(result.summary.contains("0354 7/7 bytes"))
        assertTrue(result.recording.source.contains("host-managed"))
        assertTrue(result.requiresAdapterPowerCycle)
        for (frame in permitted) assertTrue(RequestPolicy.evaluate(frame) is PolicyDecision.Rejected)
    }

    @Test fun previewShowsEveryFrameAndNoStateChangingRequest() {
        val preview = IdentificationExperiment.preview(plan)
        for (command in setup + permitted) assertTrue(command, preview.contains(command))
        assertTrue(preview.contains("Panamera 970"))
        assertFalse(preview.contains("793"))
        // Single frames for session control, security access, writes, routines or clearing codes.
        assertFalse(Regex("""\b0[1-7](?:10|11|14|27|28|2E|2F|31|3B|85)[0-9A-F]*\b""").containsMatchIn(preview))
    }

    @Test fun simulationStopsOnAMismatchedPartNumber() = runTest {
        // 7P5919204H is a dashboard clock.
        val clock = "77E 21 39 31 39 32 30 34 48\r77E 22 20 00 00 00 00 00 00\r>"
        val script = ClusterScript(good + (fc to listOf(clock)), testScheduler.timeSource)
        val result = run(script, testScheduler.timeSource)
        assertEquals(ExperimentOutcome.STOPPED, result.outcome)
        assertEquals(listOf(read("F187"), fc), script.frames())
        assertTrue(result.explanation.contains("not a 7P5920"))
    }

    /** Model: the scanner holds the first frame for ATST, and the module abandons the transfer after 400 ms. */
    @Test fun aShorterScannerWaitDeliversFlowControlInTime() = runTest {
        for ((wait, delivered) in listOf(100L to true, 500L to false)) {
            val script = ClusterScript(good, testScheduler.timeSource, holdMillis = wait, flowControlLimitMillis = 400)
            val result = run(script, testScheduler.timeSource)
            assertEquals("$wait ms", if (delivered) ExperimentOutcome.OBSERVED else ExperimentOutcome.STOPPED, result.outcome)
            if (!delivered) {
                assertEquals(listOf(read("F187"), fc), script.frames())
                assertTrue(result.summary.contains("6/14"))
            }
        }
    }

    @Test fun hostHistoryRequiresAValidTimelineAndReportsOnlyAttemptedContinuation() = runTest {
        val plan = IdentificationPlan.B_HOST
        val hostFc = "30020A0000000000"
        val script = ClusterScript(good + (hostFc to listOf(rest)), testScheduler.timeSource, holdMillis = 100)
        val run = IdentificationExperiment.run(script, testScheduler.timeSource, plan)
        val review = requireNotNull(IdentificationHistory.analyze(run.report()))
        assertEquals(ExperimentOutcome.OBSERVED, run.outcome)
        assertEquals(200L, review.routes.single().elapsedMillis)
        assertTrue(review.note.orEmpty().startsWith("One flow-control attempt"))
        val tooEarly = run.requestAtMillis.toMutableList()
        tooEarly[tooEarly.lastIndex] = 99L
        assertNull(IdentificationHistory.analyze(run.copy(requestAtMillis = tooEarly).report()))
        val prefix = run.copy(recording = run.recording.copy(steps = run.recording.steps.dropLast(1)),
            requestAtMillis = run.requestAtMillis.dropLast(1))
        val partial = requireNotNull(IdentificationHistory.analyze(prefix.report()))
        assertEquals("Incomplete recording", partial.outcome)
        assertTrue(partial.note.orEmpty().startsWith("No flow-control attempt"))
        assertNull(partial.routes.single().partNumber)
        assertEquals(6, partial.routes.single().byteCount)
        val edited = run.copy(recording = run.recording.copy(steps = run.recording.steps + run.recording.steps.last()),
            requestAtMillis = run.requestAtMillis + 200L)
        assertNull(IdentificationHistory.analyze(edited.report()))
    }

    @Test fun hostContinuationDistinguishesNoDataFromAnEmptyPromptWithoutRetrying() = runTest {
        val hostFc = "30020A0000000000"
        for ((reply, reason) in listOf("NO DATA\r>" to "NO DATA", ">" to "empty prompt",
            "77E 21 39 32 30 39 30 31 42\r>" to "before all remaining frames")) {
            val script = ClusterScript(good + (hostFc to listOf(reply)), testScheduler.timeSource)
            val run = IdentificationExperiment.run(script, testScheduler.timeSource, IdentificationPlan.B_HOST)
            assertEquals(ExperimentOutcome.STOPPED, run.outcome)
            assertEquals(setup + listOf(read("F187"), hostFc), script.writes)
            val count = if (reply.startsWith("77E")) 13 else 6
            assertTrue(run.summary.contains("$count/14 bytes"))
            assertTrue(run.summary.contains(reason))
            val route = requireNotNull(IdentificationHistory.analyze(run.report())).routes.single()
            assertTrue(route.result.contains(reason))
            assertEquals(count, route.byteCount)
            assertNull(route.partNumber)
        }
    }

    @Test fun noPollingAfterPendingAndNoRetryEvenOnSilence() = runTest {
        val script = ClusterScript(good + (read("F187") to listOf(pendingReply)), testScheduler.timeSource)
        val pending = run(script, testScheduler.timeSource)
        assertEquals(ExperimentOutcome.STOPPED, pending.outcome)
        assertTrue(pending.summary.contains("pending"))
        assertEquals(listOf(read("F187")), script.frames())
        val same = ClusterScript(good + (read("F187") to listOf(pendingReply.dropLast(1) + first)), testScheduler.timeSource)
        assertEquals(ExperimentOutcome.OBSERVED, run(same, testScheduler.timeSource).outcome)
        assertEquals(6, same.frames().size)
    }

    @Test fun bytesWithoutAValidPromptCannotEstablishAPartOrRecord() = runTest {
        for (suffix in listOf("", ">junk", "77E 23 00\r>")) {
            val script = ClusterScript(good + (fc to listOf(rest.dropLast(1) + suffix)), testScheduler.timeSource)
            val result = run(script, testScheduler.timeSource)
            assertEquals(ExperimentOutcome.STOPPED, result.outcome)
            val part = requireNotNull(IdentificationHistory.analyze(result.report())).routes.first()
            assertEquals(14, part.byteCount)
            assertNull(part.partNumber)
            assertNull(part.matchesReference("7P5920901BB"))
            assertFalse(part.result.startsWith("Complete"))
            assertFalse(result.explanation.contains("7P5920901BB"))
            assertEquals(listOf(read("F187"), fc), script.frames())
        }
        val badRecord = short("0351").dropLast(1)
        val result = run(ClusterScript(good + (read("0351") to listOf(badRecord)), testScheduler.timeSource), testScheduler.timeSource)
        val routes = requireNotNull(IdentificationHistory.analyze(result.report())).routes
        assertEquals("7P5920901BB", routes.first().partNumber)
        assertFalse(routes[1].result.startsWith("Complete"))
        assertEquals("Not requested.", routes[2].result)
    }

    @Test fun aPrefixAloneNeverSelectsRecords() = runTest {
        for (bad in listOf(rest.replace("39 30 31", "20 20 20"), rest.replace("39 30 31", "39 21 31"))) {
            val script = ClusterScript(good + (fc to listOf(bad)), testScheduler.timeSource)
            assertEquals(ExperimentOutcome.STOPPED, run(script, testScheduler.timeSource).outcome)
            assertEquals(listOf(read("F187"), fc), script.frames())
        }
    }

    @Test fun outOfRangeRecordsAreSkippedButOtherRejectionsEndTheRun() = runTest {
        run {
            val code = "31"
            val script = ClusterScript(good + (read("0351") to listOf("77E 03 7F 22 $code\r>")), testScheduler.timeSource)
            val result = run(script, testScheduler.timeSource)
            assertEquals(ExperimentOutcome.OBSERVED, result.outcome)
            assertEquals(6, script.frames().size)
            assertTrue(result.explanation.contains("0351: rejected with $code."))
        }
        for (code in listOf("11", "22", "33", "7E", "7F", "13")) {
            val script = ClusterScript(good + (read("0351") to listOf("77E 03 7F 22 $code\r>")), testScheduler.timeSource)
            assertEquals(ExperimentOutcome.STOPPED, run(script, testScheduler.timeSource).outcome)
            assertEquals(read("0351"), script.frames().last())
        }
        val rejectedNumber = ClusterScript(good + (read("F187") to listOf("77E 03 7F 22 31\r>")), testScheduler.timeSource)
        assertEquals(ExperimentOutcome.STOPPED, run(rejectedNumber, testScheduler.timeSource).outcome)
        assertEquals(listOf(read("F187")), rejectedNumber.frames())
    }

    @Test fun badRepliesStopWithoutAnotherFrame() = runTest {
        val number = listOf("NO DATA\r>", ">", "CAN ERROR\r>", "793 10 0E 62 F1 87 37 50 35\r>", "77E 10 0E 62 F1 89 37 50 35\r>",
            "77E 10 0E 62 F1 87\r>", "77E 10 07 62 F1 87 37 50 35\r>", "77E 1F FF 62 F1 87 37 50 35\r>", "77E 03 62 F1 87\r>",
            "77E 21 39 32 30 39 30 31 42\r>", first.dropLast(1) + first, first.dropLast(1) + "NO DATA\r>", "x".repeat(65_537), "\r".repeat(257) + ">")
        for (reply in number) {
            val script = ClusterScript(good + (read("F187") to listOf(reply)), testScheduler.timeSource)
            assertEquals(reply.take(40), ExperimentOutcome.STOPPED, run(script, testScheduler.timeSource).outcome)
            assertEquals(listOf(read("F187")), script.frames())
        }
        val continuation = listOf("NO DATA\r>", ">", "77E 22 42\r>", "77E 21 39 32 30 39 30 31 42\r>", "77E 21 39 32\r>",
            rest.dropLast(1) + "77E 23 00\r>", "77E 21 39 32 30 39 30 31 42\r77E 21 42 00 00 00 00 00 00\r>")
        for (reply in continuation) {
            val script = ClusterScript(good + (fc to listOf(reply)), testScheduler.timeSource)
            assertEquals(reply, ExperimentOutcome.STOPPED, run(script, testScheduler.timeSource).outcome)
            assertEquals(listOf(read("F187"), fc), script.frames())
        }
        val rejectedSetup = ClusterScript(good + ("ATCRA77E" to listOf("?\r>")), testScheduler.timeSource)
        assertEquals(ExperimentOutcome.STOPPED, run(rejectedSetup, testScheduler.timeSource).outcome)
        assertTrue(rejectedSetup.frames().isEmpty())
    }

    @Test fun longRecordsReassembleAcrossTheSequenceWrap() = runTest {
        val data = (1..125).toList() // 128 payload bytes: 18 consecutive frames, so the sequence passes 2F to 20.
        val payload = listOf(0x62, 0x03, 0x51) + data
        fun line(bytes: List<Int>) = "77E " + bytes.joinToString(" ") { it.toString(16).uppercase().padStart(2, '0') } + "\r"
        val more = payload.drop(6).chunked(7).mapIndexed { i, part -> line(listOf(0x20 + ((i + 1) and 15)) + part + List(7 - part.size) { 0 }) }
        val script = ClusterScript(good + (read("0351") to listOf(line(listOf(0x10, 0x80) + payload.take(6)) + ">")) +
            (fc to listOf(rest, more.joinToString("") + ">")), testScheduler.timeSource)
        val result = run(script, testScheduler.timeSource)
        assertEquals(result.explanation, ExperimentOutcome.OBSERVED, result.outcome)
        val review = requireNotNull(IdentificationHistory.analyze(result.report()))
        assertEquals(payload, review.routes[1].payload)
        assertEquals(128, review.routes[1].expectedBytes)
    }

    @Test fun cancellationSendsNothingMore() = runTest {
        val script = ClusterScript(good + (fc to listOf("")), testScheduler.timeSource, stallOnEmpty = true)
        var last: ExperimentResult? = null
        val job = launch { run(script, testScheduler.timeSource) { last = it } }
        testScheduler.runCurrent()
        job.cancelAndJoin()
        assertEquals(ExperimentOutcome.CANCELLED, last!!.outcome)
        assertEquals(listOf(read("F187"), fc), script.frames())
        assertTrue(last!!.explanation.contains("F187 6/14 bytes"))
    }

    @Test fun savedReportIsReviewedByTheSameRulesAndCannotBeEdited() = runTest {
        val run = IdentificationExperiment.rehearse(plan)
        assertEquals(run.explanation, ExperimentOutcome.OBSERVED, run.outcome)
        val review = requireNotNull(IdentificationHistory.analyze(run.report()))
        assertEquals(8, review.planVersion)
        assertEquals(listOf("B", "B · 0351", "B · 0352", "B · 0353", "B · 0354"), review.routes.map { it.route })
        assertEquals(listOf(14, 7, 7, 7, null), review.routes.map { it.expectedBytes })
        assertEquals("7P5920000XX", review.routes.first().partNumber)
        assertTrue(review.routes.drop(1).all { it.partNumber == null })
        assertTrue(review.routes.last().result.contains("Rejected"))
        assertFalse(review.toString().contains("7P5"))

        val steps = run.recording.steps
        val at = steps.indexOfFirst { it.request == read("0351") }
        fun edited(change: List<ReplayStep>) = run.copy(recording = run.recording.copy(steps = change),
            requestAtMillis = List(change.size) { run.requestAtMillis.getOrNull(it) ?: run.requestAtMillis.last() }).report()
        for (bad in listOf(
            run.report().replace(read("0352"), "032E035200000000"),
            run.report().replace(fc, "30020A0000000000"),
            run.report().replace("ATST19", "ATST7D"),
            run.report().replace(plan.id, IdentificationPlan.B_ONLY.id),
            edited(steps.filterNot { it.request == fc }),
            edited(steps.take(at) + steps.drop(at + 1)),
            edited(steps + steps.last()),
        )) assertNull(IdentificationHistory.analyze(bad))

        // Stopping after the first frame keeps six bytes and says nothing about the records.
        val partial = requireNotNull(IdentificationHistory.analyze(edited(steps.take(at - 1)))).routes
        assertEquals(6, partial.first().byteCount)
        assertTrue(partial.drop(1).all { it.result == "Not requested." && it.byteCount == null })
        val setupOnly = requireNotNull(IdentificationHistory.analyze(edited(steps.take(5)))).routes.single()
        assertEquals("Not attempted", setupOnly.result)
    }

    @Test fun stoppedSimulationsStayReviewable() = runTest {
        for (replies in listOf(good + (read("0352") to listOf("77E 03 7F 22 33\r>")), good + (fc to listOf("NO DATA\r>")),
            good + (read("F187") to listOf(pendingReply)))) {
            val result = run(ClusterScript(replies, testScheduler.timeSource, holdMillis = 300), testScheduler.timeSource)
            assertEquals(ExperimentOutcome.STOPPED, result.outcome)
            val review = requireNotNull(IdentificationHistory.analyze(result.report()))
            assertEquals(5, review.routes.size)
        }
    }
}

/** Replies are queued per command and used in order; the last one repeats. */
private class ClusterScript(
    replies: Map<String, List<String>>,
    private val time: TimeSource,
    private val holdMillis: Long = 0,
    private val flowControlLimitMillis: Long? = null,
    private val stallOnEmpty: Boolean = false,
) : AdapterTransport {
    override val kind = TransportKind.FAKE
    val writes = mutableListOf<String>()
    private val queues = replies.mapValues { ArrayDeque(it.value) }
    private var reply: String? = null
    private var firstFrameSent = time.markNow()
    private var vehicle = false
    override suspend fun write(request: Request) {
        writes += request.text
        vehicle = request.kind == Request.Kind.VEHICLE
        val queue = queues[request.text]
        reply = when {
            queue != null -> if (queue.size > 1) queue.removeFirst() else queue.first()
            request.text == "ATI" -> "ELM327 v1.5\r>"
            vehicle -> "NO DATA\r>"
            else -> "OK\r>"
        }
        if (flowControlLimitMillis != null && request.text.startsWith("30") &&
            firstFrameSent.elapsedNow().inWholeMilliseconds > flowControlLimitMillis) reply = "NO DATA\r>"
        firstFrameSent = time.markNow()
    }
    override suspend fun read(): ByteArray? {
        val text = reply ?: return null
        reply = null
        if (text.isEmpty() && stallOnEmpty) awaitCancellation()
        if (vehicle) delay(holdMillis)
        return text.toByteArray(Charsets.US_ASCII)
    }
}
