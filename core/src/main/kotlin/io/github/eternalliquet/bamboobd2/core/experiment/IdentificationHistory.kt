package io.github.eternalliquet.bamboobd2.core.experiment

import io.github.eternalliquet.bamboobd2.core.protocol.ReplayStep
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** No connection identity is carried over from a previous attempt. */
data class IdentificationReview(
    val planVersion: Int,
    val synthetic: Boolean,
    val outcome: String,
    val routes: List<RouteEvidence>,
    val note: String?,
)

data class RouteEvidence(
    val route: String,
    val responder: String,
    val setup: String,
    val result: String,
    val byteCount: Int? = null,
    /** Host attempt to last received chunk, not ECU latency. */
    val elapsedMillis: Long? = null,
    val partNumber: String? = null,
) {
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
        val version = when (data.plan) {
            IdentificationExperiment.PLAN_ID -> 6
            V5 -> 5
            else -> return null
        }
        val routes = listOf("A" to "793", "B" to "77E")
        val run = data.experiment ?: return if (data.outcome == "NOT_STARTED" && data.vehicleRequestsAttempted == 0) {
            IdentificationReview(version, false, "No vehicle requests attempted", routes.map { (name, id) ->
                RouteEvidence(name, id, "No setup recorded", "Not attempted")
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
        if (steps.size > 64 || steps.sumOf { it.chunks.size } > 65_536 ||
            steps.sumOf { it.request.length + 1 + it.chunks.sumOf { chunk -> chunk.text.length } } > 65_536) return null
        if (version == 5) {
            val note = IdentificationExperiment.previousReportNote(report)
            return IdentificationReview(5, synthetic, outcome, emptyList(), note
                ?: "Legacy manual continuation. This report cannot establish automatic scanner support.")
        }
        val plan = IdentificationExperiment.commands
        if (steps.map { it.request } != plan.take(steps.size) || steps.any { it.disconnectAfterMillis != null }) return null
        val times = run.requestAtMillis
        if (times.size != steps.size || times.any { it !in 0L..60_000L } || times.zipWithNext().any { it.first > it.second }) return null

        val evidence = mutableListOf<RouteEvidence>()
        var index = 0
        var stopped = false
        for ((name, responder) in routes) {
            var setup = "Setup not attempted"
            if (!stopped && index < steps.size) {
                while (plan[index] != IdentificationExperiment.RAW_REQUEST) {
                    val command = plan[index]
                    val step = steps.getOrNull(index) ?: break
                    val ack = inspect(step, null) ?: return null
                    index++
                    if (!ack.settled) {
                        setup = "Setup stopped at $command. Required reply missing or rejected."
                        stopped = true
                        break
                    }
                    setup = "Setup stopped after $command"
                }
                if (!stopped && plan[index] == IdentificationExperiment.RAW_REQUEST) {
                    setup = "Scanner setup acknowledged"
                }
            }
            if (stopped || index == steps.size) {
                evidence += RouteEvidence(name, responder, setup, "Not attempted")
                continue
            }
            val read = steps[index++]
            val reply = inspect(read, responder) ?: return null
            stopped = !reply.settled
            val part = reply.payload?.drop(3)?.takeIf { bytes -> bytes.all { it in 32..126 } }
                ?.map { it.toChar() }?.joinToString("")?.trim()?.takeIf { it.isNotEmpty() }
            val message = when {
                part != null -> "Complete part-number reply. Module unconfirmed."
                reply.payload != null -> "Complete transfer. No readable part-number text."
                else -> reply.message
            }
            evidence += RouteEvidence(name, responder, setup, message, reply.count, read.chunks.lastOrNull()?.atMillis, part)
        }
        if (index != steps.size) return null // Commands after a terminal failure are outside this plan.
        return IdentificationReview(6, synthetic, outcome, evidence,
            "Setup replies show what the scanner accepted. Only the received bytes show how much arrived. Neither identifies the module or verifies a service function.")
    }

    private class Observation(
        val settled: Boolean,
        val message: String,
        val count: Int,
        val payload: List<Int>? = null,
    )

    private fun inspect(step: ReplayStep, responder: String?): Observation? {
        val reply = IdentificationExperiment.Reply(step.request, responder)
        val line = StringBuilder()
        var prompt = false
        var lastMillis = 0L
        fun invalid(message: String) = Observation(false, message, reply.assembly.size)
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
                        c == '>' -> { acceptLine(); prompt = true }
                        c == '\r' || c == '\n' -> acceptLine()
                        c.code in 32..126 -> line.append(c)
                        else -> return invalid("Invalid scanner reply.")
                    }
                }
            }
            if (!prompt) return invalid("No final scanner prompt recorded.")
            val final = reply.finish()
            return Observation(true, final.summary, reply.assembly.size, reply.assembly.takeIf { it.size == 14 })
        } catch (e: IdentificationExperiment.ExperimentStop) {
            return invalid(e.summary)
        }
    }
}
