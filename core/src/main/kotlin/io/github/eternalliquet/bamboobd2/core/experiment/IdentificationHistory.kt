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
        val commands = IdentificationExperiment.commandsFor(plan)
        if (steps.map { it.request } != commands.take(steps.size) || steps.any { it.disconnectAfterMillis != null }) return null
        val times = run.requestAtMillis
        if (times.size != steps.size || times.any { it !in 0L..60_000L } || times.zipWithNext().any { it.first > it.second }) return null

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
        val line = StringBuilder()
        var prompt = false
        var lastMillis = 0L
        fun invalid(message: String) = Observation(false, message, reply.assembly.toList())
        fun acceptLine() {
            reply.acceptLine(line.toString().trim())
            line.clear()
        }
        try {
            for (chunk in step.chunks) {
                if (chunk.atMillis !in lastMillis..reply.deadline || chunk.text.isEmpty()) return null
                lastMillis = chunk.atMillis
                for (c in chunk.text) {
                    when {
                        prompt -> if (c !in " \r\n") return invalid("Unexpected data after the prompt.")
                        lines.isBoundary(c) -> acceptLine()
                        c == '>' -> { acceptLine(); prompt = true }
                        c.code in 32..126 -> line.append(c)
                        else -> return invalid("Invalid scanner reply.")
                    }
                }
            }
            if (!prompt) {
                // A negative or NO DATA line remains evidence even when the prompt never arrived.
                val observed = reply.status?.summary?.takeIf { reply.assembly.isEmpty() }
                return invalid(listOfNotNull(observed, "No final scanner prompt recorded.").joinToString(" "))
            }
            val final = reply.finish(synthetic)
            return Observation(true, final.summary, reply.assembly.toList(), final.scannerVersion)
        } catch (e: IdentificationExperiment.ExperimentStop) {
            return Observation(false, e.summary, e.receivedPayload ?: reply.assembly.toList())
        }
    }
}
