package io.github.eternalliquet.bamboobd2.core.experiment

import io.github.eternalliquet.bamboobd2.core.protocol.ReplayStep
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** No connection identity is carried over from a previous attempt. */
data class IdentificationReview(
    val planId: String,
    val planVersion: Int,
    val synthetic: Boolean,
    val outcome: String,
    val routes: List<RouteEvidence>,
    val note: String?,
    val scannerVersion: String? = null,
)

data class RouteEvidence(
    val route: String,
    val responder: String,
    val setup: String,
    val result: String,
    val payload: List<Int>? = null,
    /** Host attempt to last received chunk, not ECU latency. */
    val elapsedMillis: Long? = null,
    val partNumber: String? = null,
    /** Full reply length for this read. Null until a cluster record announces one. */
    val expectedBytes: Int? = 14,
) {
    val byteCount: Int? get() = payload?.size

    // Never put identifier text in a summary row or an interpolated debug message.
    override fun toString() = "RouteEvidence($route, $responder, $setup, $result)"

    /** Strict equality after removing common printed separators, never fuzzy or prefix matching. */
    fun matchesReference(input: String): Boolean? {
        fun normalize(value: String): String? {
            if (!value.matches(Regex("[a-zA-Z0-9 .-]{1,40}"))) return null
            return value.filter { it.isLetterOrDigit() }.uppercase().takeIf { it.length in 5..11 }
        }
        val observed = normalize(partNumber ?: return null) ?: return null
        return observed == (normalize(input) ?: return null)
    }
}

/**
 * Re-evaluates only the bytes of an existing private report. No transport, replay or dispatch.
 * Do not trust user-facing explanations or embedded strings as evidence of a complete transfer.
 */
object IdentificationHistory {
    private const val V5 = "two-endpoint-f187-manual-flow-control-v5"
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Envelope(
        val plan: String,
        val experiment: ExperimentResult? = null,
        val outcome: String? = null,
        val vehicleRequestsAttempted: Int? = null,
    )

    fun analyze(report: String): IdentificationReview? {
        if (report.length !in 1..2_000_000) return null
        val data = try {
            json.decodeFromString(Envelope.serializer(), report)
        } catch (_: IllegalArgumentException) {
            return null
        }
        val plan = IdentificationPlan.entries.singleOrNull { it.id == data.plan }
        val version = plan?.version ?: if (data.plan == V5) 5 else return null
        val run = data.experiment ?: return if (data.outcome == "NOT_STARTED" && data.vehicleRequestsAttempted == 0) {
            val routes = plan?.routes ?: IdentificationPlan.BOTH.routes // v5 also listed both routes.
            IdentificationReview(data.plan, version, false, "No vehicle requests attempted", routes.map { route ->
                RouteEvidence(route.name, route.responder, "No setup recorded", "Not attempted")
            }, null)
        } else null
        val script = run.recording
        if (script.id != data.plan || !script.connected) return null
        val synthetic = when (script.provenance to script.sourceTier) {
            "SYNTHETIC" to "constructed" -> true
            "RAW_CAPTURE" to "capture" -> false
            else -> return null
        }
        val outcome = when (run.outcome) {
            ExperimentOutcome.RUNNING -> "Unfinished recording"
            ExperimentOutcome.CANCELLED -> "Attempt cancelled"
            ExperimentOutcome.STOPPED -> "Attempt stopped"
            ExperimentOutcome.OBSERVED -> "Attempt finished"
        }
        val steps = script.steps
        if (steps.size > 64 || run.preflightChunks.size + steps.sumOf { it.chunks.size } > 65_536 ||
            run.preflightChunks.sumOf { it.text.length } + steps.sumOf { it.request.length + 1 + it.chunks.sumOf { chunk -> chunk.text.length } } > 65_536) return null
        if (plan == null) { // Legacy v5 manual continuation is never executable.
            val note = IdentificationExperiment.previousReportNote(report)
            return IdentificationReview(data.plan, version, synthetic, outcome, emptyList(), note
                ?: "Legacy manual continuation. This report cannot establish automatic scanner support.")
        }
        // Host-managed frames depend on the replies. Only the setup is fixed in advance.
        val commands = if (plan.hostManaged) IdentificationExperiment.clusterSetup else IdentificationExperiment.commandsFor(plan)
        val checked = if (plan.hostManaged) steps.take(commands.size) else steps
        if (checked.map { it.request } != commands.take(checked.size) || steps.any { it.disconnectAfterMillis != null }) return null
        val times = run.requestAtMillis
        if (times.size != steps.size || times.any { it !in 0L..60_000L } || times.zipWithNext().any { it.first > it.second }) return null
        if (plan.hostManaged) {
            // Request times are relative to startup. Chunk times are relative to the recording
            // of that write. Both round down to milliseconds, so adjacent attempts can tie.
            val firstAttempt = times.firstOrNull() ?: 60_000L
            var previous = 0L
            for (chunk in run.preflightChunks) {
                if (chunk.atMillis !in previous..firstAttempt || chunk.text.isEmpty()) return null
                previous = chunk.atMillis
            }
            for ((i, step) in steps.withIndex()) {
                val available = (times.getOrNull(i + 1) ?: 60_000L) - times[i]
                if (step.chunks.any { it.atMillis !in 0L..available }) return null
            }
        }

        val lines = IdentificationExperiment.LineBudget()
        try {
            run.preflightChunks.forEach { chunk -> chunk.text.forEach { lines.isBoundary(it) } }
        } catch (_: IdentificationExperiment.ExperimentStop) {
            // Startup retains a chunk before checking its lines. A stop here permits no later writes.
            if (run.outcome != ExperimentOutcome.STOPPED || steps.isNotEmpty()) return null
            return IdentificationReview(data.plan, version, synthetic, outcome, plan.routes.map { route ->
                RouteEvidence(route.name, route.responder, "Setup not attempted", "Not attempted")
            }, "Startup exceeded the line limit before any command was attempted.")
        }
        if (plan.hostManaged) {
            val review = reviewHost(plan, steps, times, lines, synthetic) ?: return null
            val flow = when (val count = steps.count { it.request == ClusterReadSession.continuation(plan) }) {
                0 -> "No flow-control attempt recorded."
                1 -> "One flow-control attempt recorded."
                else -> "$count flow-control attempts recorded."
            }
            val note = if (plan == IdentificationPlan.CLUSTER_READ)
                "The record numbers come from a related Porsche. Their meaning on this Cayenne is unverified."
            else "A part-number reply alone cannot confirm module identity or service support."
            val status = if (run.outcome == ExperimentOutcome.OBSERVED && !review.finished) "Incomplete recording" else outcome
            return IdentificationReview(data.plan, version, synthetic, status, review.routes, "$flow $note", review.scannerVersion)
        }
        val evidence = mutableListOf<RouteEvidence>()
        var scannerVersion: String? = null
        var index = 0
        var stopped = false
        for (route in plan.routes) {
            var setup = "Setup not attempted"
            if (!stopped && index < steps.size) {
                while (commands[index] != IdentificationExperiment.RAW_REQUEST) {
                    val command = commands[index]
                    val step = steps.getOrNull(index) ?: break
                    val ack = inspect(step, null, lines, synthetic) ?: return null
                    index++
                    if (!ack.settled) {
                        setup = "Setup stopped at $command. Required reply missing or rejected."
                        stopped = true
                        break
                    }
                    if (command == "ATI") scannerVersion = ack.scannerVersion
                    setup = "Setup stopped after $command"
                }
                if (!stopped && commands[index] == IdentificationExperiment.RAW_REQUEST) {
                    setup = "Scanner setup acknowledged"
                }
            }
            if (stopped || index == steps.size) {
                evidence += RouteEvidence(route.name, route.responder, setup, "Not attempted")
                continue
            }
            val read = steps[index++]
            val reply = inspect(read, route.responder, lines, synthetic) ?: return null
            stopped = !reply.settled
            val complete = reply.payload.takeIf { reply.settled && it.size == 14 }
            val part = complete?.drop(3)?.takeIf { bytes -> bytes.all { it in 32..126 } }
                ?.map { it.toChar() }?.joinToString("")?.trim()?.takeIf { it.isNotEmpty() }
            val message = when {
                part != null -> "Complete part-number reply. Module unconfirmed."
                complete != null -> "Complete transfer. No readable part-number text."
                else -> reply.message
            }
            evidence += RouteEvidence(route.name, route.responder, setup, message, reply.payload, read.chunks.lastOrNull()?.atMillis, part)
        }
        if (index != steps.size) return null // Commands after a terminal failure are outside this plan.
        return IdentificationReview(data.plan, version, synthetic, outcome, evidence,
            "Setup replies show what the scanner accepted. Only the received bytes show how much arrived. Neither identifies the module or verifies a service function.",
            scannerVersion)
    }

    private class HostReview(val routes: List<RouteEvidence>, val scannerVersion: String?, val finished: Boolean = false)

    /** Null when the recorded commands do not follow from the recorded replies. */
    private fun reviewHost(
        plan: IdentificationPlan, steps: List<ReplayStep>, times: List<Long>,
        lines: IdentificationExperiment.LineBudget, synthetic: Boolean,
    ): HostReview? {
        val responder = IdentificationRoute.B.responder
        val setupCommands = IdentificationExperiment.clusterSetup
        var scannerVersion: String? = null
        var setup = "Setup not attempted"
        fun setupOnly(message: String) = HostReview(listOf(RouteEvidence("B", responder, message, "Not attempted")), scannerVersion)
        for ((index, step) in steps.take(setupCommands.size).withIndex()) {
            val ack = inspect(step, null, lines, synthetic) ?: return null
            if (!ack.settled) {
                if (index != steps.lastIndex) return null
                return setupOnly("Setup stopped at ${step.request}. Required reply missing or rejected.")
            }
            if (step.request == "ATI") scannerVersion = ack.scannerVersion
            setup = "Setup stopped after ${step.request}"
        }
        if (steps.size < setupCommands.size) return setupOnly(setup)
        if (steps.size == setupCommands.size) return setupOnly("Scanner setup acknowledged")

        val session = ClusterReadSession(plan)
        val elapsed = mutableMapOf<Int, Long>() // Record position to host time from its request to its last chunk.
        var requestAt = 0L
        var position = -1
        var problem: String? = null
        for (index in setupCommands.size..steps.lastIndex) {
            val step = steps[index]
            if (problem != null || step.request != session.next) return null
            if (step.request != ClusterReadSession.continuation(plan)) { position++; requestAt = times[index] }
            session.sent()
            problem = try {
                val fault = consume(step, lines, { ClusterReadSession.EXCHANGE_MILLIS }, session::acceptLine)
                if (fault == null) session.settle()
                fault
            } catch (_: Unreadable) {
                return null
            } catch (e: IdentificationExperiment.ExperimentStop) {
                e.message ?: "Reply rejected."
            }
            step.chunks.lastOrNull()?.let { elapsed[position] = times[index] - requestAt + it.atMillis }
        }
        val routes = session.records.mapIndexed { i, record ->
            val part = if (i == 0 && record.settled) record.text?.takeIf { it.isNotEmpty() } else null
            val rejection = record.rejection?.toString(16)?.uppercase()?.padStart(2, '0')
            val result = when {
                i > position -> "Not requested."
                !record.settled && rejection != null -> "Unsettled negative reply ($rejection)."
                !record.settled -> "Incomplete."
                rejection != null -> "Rejected by the control unit ($rejection)."
                part != null -> "Complete part-number reply. Module unconfirmed."
                i == 0 -> "Complete transfer. No readable part-number text."
                else -> "Complete record. Meaning unverified."
            }
            RouteEvidence(if (i == 0) "B" else "B · ${record.label}", responder, "Scanner setup acknowledged",
                listOfNotNull(result, problem?.takeIf { i == position }).joinToString(" "),
                record.payload.toList().takeIf { i <= position }, elapsed[i], part, if (i == 0) 14 else record.expected)
        }
        return HostReview(routes, scannerVersion, finished = problem == null && session.next == null)
    }

    /** The recording itself is inconsistent, as opposed to a bad reply from the scanner. */
    private class Unreadable : Exception()

    /** Feeds recorded lines in order. Returns null at a settled prompt, or why the exchange did not settle. */
    private fun consume(
        step: ReplayStep, lines: IdentificationExperiment.LineBudget, deadline: () -> Long, acceptLine: (String) -> Unit,
    ): String? {
        val line = StringBuilder()
        var prompt = false
        var lastMillis = 0L
        fun flush() {
            acceptLine(line.toString().trim())
            line.clear()
        }
        for (chunk in step.chunks) {
            if (chunk.atMillis !in lastMillis..deadline() || chunk.text.isEmpty()) throw Unreadable()
            lastMillis = chunk.atMillis
            for (c in chunk.text) {
                when {
                    prompt -> if (c !in " \r\n") return "Unexpected data after the prompt."
                    lines.isBoundary(c) -> flush()
                    c == '>' -> { flush(); prompt = true }
                    c.code in 32..126 -> line.append(c)
                    else -> return "Invalid scanner reply."
                }
            }
        }
        return if (prompt) null else NO_PROMPT
    }

    private const val NO_PROMPT = "No final scanner prompt recorded."

    private class Observation(
        val settled: Boolean,
        val message: String,
        val payload: List<Int>,
        val scannerVersion: String? = null,
    )

    private fun inspect(
        step: ReplayStep, responder: String?, lines: IdentificationExperiment.LineBudget, synthetic: Boolean,
    ): Observation? {
        val reply = IdentificationExperiment.Reply(step.request, responder)
        fun invalid(message: String) = Observation(false, message, reply.assembly.toList())
        try {
            when (val problem = consume(step, lines, { reply.deadline }, reply::acceptLine)) {
                null -> Unit
                NO_PROMPT -> {
                    // A negative or NO DATA line remains evidence even when the prompt never arrived.
                    val observed = reply.status?.summary?.takeIf { reply.assembly.isEmpty() }
                    return invalid(listOfNotNull(observed, problem).joinToString(" "))
                }
                else -> return invalid(problem)
            }
            val final = reply.finish(synthetic)
            return Observation(true, final.summary, reply.assembly.toList(), final.scannerVersion)
        } catch (_: Unreadable) {
            return null
        } catch (e: IdentificationExperiment.ExperimentStop) {
            return Observation(false, e.summary, e.receivedPayload ?: reply.assembly.toList())
        }
    }
}
