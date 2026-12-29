package io.github.eternalliquet.bamboobd2.core.experiment

import io.github.eternalliquet.bamboobd2.core.capture.CaptureRecorder
import io.github.eternalliquet.bamboobd2.core.protocol.*
import kotlin.time.TimeSource
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class ExperimentOutcome { RUNNING, OBSERVED, STOPPED, CANCELLED }

@Serializable
data class ExperimentResult(
    val outcome: ExperimentOutcome,
    val explanation: String,
    val recording: ReplayScript,
    val cleanupConfirmed: Boolean,
    val preflightChunks: List<ReplayChunk> = emptyList(),
    val requestAtMillis: List<Long> = emptyList(),
    val summary: String = "",
) {
    val requiresAdapterPowerCycle: Boolean get() = recording.steps.isNotEmpty() && !cleanupConfirmed

    /** Private evidence only: raw bytes may contain identifiers and must be reviewed before sharing. */
    fun privateReport(): String = Json { prettyPrint = true; encodeDefaults = true }
        .encodeToString(serializer(), this)
}

/** Fixed experiment. Explicit LIVE entry point is separate from rehearsal and never accepts imported commands. */
object IdentificationExperiment {
    const val PLAN_ID = "two-endpoint-f187-adapter-flow-control-v6"
    const val RAW_REQUEST = "0322F18700000000"
    private val setup = listOf("ATPC", "ATD", "ATM0", "ATI", "ATE0", "ATL0", "ATS1", "ATH1", "ATD0",
        "ATR1", "ATAT0", "ATST7D", "ATTP6", "ATCAF0", "ATCFC0", "ATCEA", "ATAL")
    // ELM327DSL pp14, 18, 62–63: CFC operates independently of CAF. Mode 1
    // needs both the outgoing header and data set before enabling responses.
    private val routeA = listOf("ATSH729", "ATCRA793", "ATFCSH729", "ATFCSD30020A", "ATFCSM1", "ATCFC1", "ATBI")
    private val routeB = listOf("ATCFC0", "ATPC", "ATCAF0", "ATCEA", "ATAL",
        "ATSH714", "ATCRA77E", "ATFCSH714", "ATFCSD30020A", "ATFCSM1", "ATCFC1", "ATBI")
    val commands: List<String> get() = setup + routeA + RAW_REQUEST + routeB + RAW_REQUEST
    private const val UNKNOWN = "Diagnostic family, module identity and Porsche applicability remain unknown. No service fields or reset verified."

    fun preview(): String = buildString {
        appendLine("$PLAN_ID — fixed identification experiment; a live run requires an explicit operator action.")
        appendLine("Assumption: normal ISO-TP, 11-bit CAN, 500 kbit/s. A 729 -> 793 is an unverified reported endpoint, module identity unknown; B 714 -> 77E is a low-confidence Golf/VAG-analogy cluster hypothesis, not verified for Cayenne.")
        commands.forEachIndexed { index, command ->
            if (index == setup.size + routeA.size + 1) appendLine("Wait at least 1 second after A's terminal prompt.")
            appendLine("${index + 1}. $command\\r")
        }
        appendLine("At most two F187 requests from the app. No manual continuation, retry, fallback or cleanup writes.")
        appendLine("The adapter can send flow control for every accepted first frame before the app validates it. Mode 1 uses 729 or 714 respectively, data 30 02 0A (two frames, 10 ms separation), adapter padding. The app cannot count or cap these transmissions.")
        appendLine("2s exchange / pending up to 5s from request / 60s total; 64 KiB transcript and 256 received lines.")
        appendLine("Accept multipart data only as a matching 14-byte F187 reply with CF21 then CF22 before the same prompt. Incomplete transfer or rejected setup stops the attempt. Actual adapter support is unknown.")
        appendLine("Live execution drains startup bytes for up to 2s; a prompt or 250ms quiet period permits the existing ATPC handshake. Partial or malformed input stops before writing. ATPC must return OK and a prompt before further setup. The caller must exclusively own and close the connection, without reconnect.")
        appendLine("ATD restores configurable defaults; ATBI bypasses protocol validation. Reads may cause warnings, wake modules or drain power. Host limits do not bound physical controller retries.")
        appendLine(UNKNOWN)
    }

    @Serializable
    private data class PreviousReport(val plan: String, val experiment: ExperimentResult)

    /** Display an interpretation beside the original private v5 export. Never replay or alter it. */
    fun previousReportNote(report: String): String? {
        val oldPlan = "two-endpoint-f187-manual-flow-control-v5"
        if (report.length > 2_000_000 || oldPlan !in report) return null
        val previous = try {
            Json { ignoreUnknownKeys = true }.decodeFromString(PreviousReport.serializer(), report)
        } catch (_: IllegalArgumentException) { return null }
        val result = previous.experiment
        if (previous.plan != oldPlan || result.recording.id != oldPlan || result.outcome != ExperimentOutcome.STOPPED) return null
        val steps = result.recording.steps.takeLast(2)
        if (steps.map { it.request } != listOf(RAW_REQUEST, "30020A0000000000")) return null
        fun ReplayStep.reply() = chunks.joinToString("") { it.text }.trim()
        if (!Regex("""(?:793|77E)100E62F187[0-9A-F]{6}\s*>""").matches(steps[0].reply().replace(" ", "").uppercase()) ||
            !Regex("""NO DATA\s*>""").matches(steps[1].reply())) return null
        return "Previous attempt: the app attempted manual continuation. The scanner returned NO DATA. Only 6/14 bytes were received."
    }

    /** FAKE has no physical connection; caller must provide a fresh, idle synthetic stream. */
    suspend fun run(
        transport: AdapterTransport,
        timeSource: TimeSource = TimeSource.Monotonic,
        onUpdate: (ExperimentResult) -> Unit = {},
    ): ExperimentResult {
        require(transport.kind == TransportKind.FAKE) { "Rehearsal accepts FAKE only; use the explicit live entry point for an operator-triggered run" }
        return execute(transport, timeSource, false, onUpdate)
    }

    /** Caller owns this exclusive connection and must close it on every exit, including cancellation. */
    suspend fun runLive(
        transport: AdapterTransport,
        timeSource: TimeSource = TimeSource.Monotonic,
        onUpdate: (ExperimentResult) -> Unit = {},
    ): ExperimentResult {
        require(transport.kind == TransportKind.LIVE) { "Live experiment requires a LIVE transport; imported REPLAY and FAKE cannot activate it" }
        return execute(transport, timeSource, true, onUpdate)
    }

    private suspend fun execute(
        transport: AdapterTransport,
        timeSource: TimeSource,
        live: Boolean,
        onUpdate: (ExperimentResult) -> Unit,
    ): ExperimentResult {
        val started = timeSource.markNow()
        val preflightChunks = mutableListOf<ReplayChunk>()
        val requestAtMillis = mutableListOf<Long>()
        val recorder = CaptureRecorder(timeSource)
        val observations = mutableListOf<String>()
        var retainedBytes = 0
        val lines = LineBudget()
        var attemptedFrames = 0
        var currentEvidence: String? = null
        val routeSummaries = mutableListOf<String>()
        var partialSize = 0
        fun publish(outcome: ExperimentOutcome, reason: String, message: String = ""): ExperimentResult = ExperimentResult(
            outcome, (observations + listOfNotNull(currentEvidence) + reason + UNKNOWN).distinct().joinToString(" "),
            recorder.script(PLAN_ID, (if (live) "Bluetooth Classic identification attempt" else "Constructed software rehearsal") +
                " with adapter-managed flow control (mode 1). Host attempt and receive times only. " +
                "Adapter transmissions and ECU timing are unobserved. Outcome: $outcome. $reason")
                .copy(provenance = if (live) "RAW_CAPTURE" else "SYNTHETIC", sourceTier = if (live) "capture" else "constructed"),
            false, // No cleanup writes. Retain the power-cycle requirement.
            preflightChunks.toList(), requestAtMillis.toList(),
            (routeSummaries + message + if (partialSize in 1..13) "Only $partialSize/14 bytes were received." else "")
                .filter { it.isNotEmpty() }.joinToString(" "),
        ).also(onUpdate)

        fun retainRead(chunk: ByteArray, preflight: Boolean = false) {
            if (chunk.isEmpty()) throw ExperimentStop("Empty adapter chunk")
            if (chunk.size > 65536 - retainedBytes) throw ExperimentStop("64 KiB transcript cap exceeded; oversized chunk omitted")
            retainedBytes += chunk.size
            if (preflight) preflightChunks += ReplayChunk(started.elapsedNow().inWholeMilliseconds, chunk.toString(Charsets.ISO_8859_1))
            else recorder.onRead(chunk)
        }

        suspend fun drainStartup() {
            publish(ExperimentOutcome.RUNNING, "Checking startup stream before ATPC; no bytes sent.")
            withTimeout(2000L) {
                var textInLine = false
                while (true) {
                    val chunk = withTimeoutOrNull(250L) {
                        transport.read() ?: throw ExperimentStop("Disconnected before startup handshake; no bytes sent.", "The scanner disconnected.")
                    } ?: run {
                        if (textInLine) throw ExperimentStop("Partial startup line; no bytes sent.")
                        return@withTimeout
                    }
                    retainRead(chunk, preflight = true)
                    var prompt = false
                    for (byte in chunk) {
                        val c = (byte.toInt() and 255).toChar()
                        if (lines.isBoundary(c)) {
                            textInLine = false
                        } else {
                            if (c == '>') {
                                if (prompt || textInLine) throw ExperimentStop("Unsettled initial stream; no bytes sent.")
                                prompt = true
                            } else {
                                if (c.code !in 32..126 || (prompt && c != ' '))
                                    throw ExperimentStop("Unsettled initial stream; no bytes sent.")
                                if (c != ' ') textInLine = true
                            }
                        }
                    }
                    publish(ExperimentOutcome.RUNNING, "Observed passive adapter bytes; no bytes sent.")
                    if (prompt) return@withTimeout
                }
            }
        }

        suspend fun exchange(command: String, responder: String? = null): String {
            currentCoroutineContext().ensureActive()
            val vehicle = responder != null
            currentEvidence = null
            if (vehicle && (++attemptedFrames > 2 || command != RAW_REQUEST)) throw ExperimentStop("Unexpected vehicle request")
            val writeBytes = command.length + 1
            if (writeBytes > 65536 - retainedBytes) throw ExperimentStop("64 KiB transcript cap exceeded before write")
            retainedBytes += writeBytes
            requestAtMillis += started.elapsedNow().inWholeMilliseconds
            recorder.onWrite(command)
            publish(ExperimentOutcome.RUNNING, "Attempting $command; delivery not established.")
            val start = timeSource.markNow()
            // The write is inside the same two-second deadline as the initial response.
            withTimeout(2000L) { transport.write(Request(command, if (vehicle) Request.Kind.VEHICLE else Request.Kind.ADAPTER)) }
            val reply = Reply(command, responder)
            val line = StringBuilder()
            fun consumeLine() {
                reply.acceptLine(line.toString().trim())
                line.clear()
                partialSize = reply.assembly.size
                reply.status?.let { currentEvidence = "Responder $responder: ${it.description}" }
            }
            while (true) {
                currentCoroutineContext().ensureActive()
                val remaining = reply.deadline - start.elapsedNow().inWholeMilliseconds
                if (remaining <= 0) throw ExperimentStop("Deadline without terminal prompt at $command", "The scanner timed out.")
                val chunk = withTimeout(remaining) { transport.read() }
                    ?: throw ExperimentStop("Disconnected before terminal prompt at $command", "The scanner disconnected.")
                retainRead(chunk)
                publish(ExperimentOutcome.RUNNING, "Received bytes for $command.")
                var prompt = false
                for (byte in chunk) {
                    val c = (byte.toInt() and 255).toChar()
                    if (prompt) {
                        if (c != ' ' && c != '\r' && c != '\n') throw ExperimentStop("Extra bytes after terminal prompt")
                        continue
                    }
                    if (lines.isBoundary(c)) {
                        consumeLine()
                    } else {
                        if (c == '>') { consumeLine(); prompt = true }
                        else {
                            if (c.code !in 32..126) throw ExperimentStop("Non-ASCII or control byte in adapter response")
                            line.append(c)
                        }
                    }
                }
                if (prompt) {
                    val final = reply.finish()
                    if (!vehicle) return final.description
                    routeSummaries += "Read $attemptedFrames: ${final.summary}"
                    currentEvidence = null
                    partialSize = 0
                    return final.description
                }
            }
        }

        try {
            withTimeout(60000L) {
                if (live) drainStartup()
                for (command in setup + routeA) exchange(command)
                observations += "A (729 -> 793): ${exchange(RAW_REQUEST, "793")}"
                delay(1000L)
                for (command in routeB) exchange(command)
                observations += "B (714 -> 77E): ${exchange(RAW_REQUEST, "77E")}"
                currentEvidence = null
            }
        } catch (e: TimeoutCancellationException) {
            if (!currentCoroutineContext().isActive) {
                publish(ExperimentOutcome.CANCELLED, "Caller timeout/cancellation. Partial transcript retained.", "Read cancelled.")
                throw e
            }
            return publish(ExperimentOutcome.STOPPED, if (live && requestAtMillis.isEmpty())
                "Startup stream did not settle within 2 seconds; no bytes sent."
                else "Deadline reached without settled prompt. No further writes.", "The scanner timed out.")
        } catch (e: CancellationException) {
            publish(ExperimentOutcome.CANCELLED, "Cancelled. Partial transcript retained.", "Read cancelled.")
            throw e
        } catch (e: ExperimentStop) {
            return publish(ExperimentOutcome.STOPPED, e.message ?: "Stopped", e.summary)
        } catch (e: TransportClosedException) {
            return publish(ExperimentOutcome.STOPPED, "Transport closed. Write delivery uncertain. No retry or cleanup.",
                "The scanner disconnected.")
        }
        return publish(ExperimentOutcome.OBSERVED, if (live) "Attempt ended at settled prompts; replies do not establish module identity or maintenance definitions. No cleanup writes."
            else "Synthetic attempt ended at settled prompts; no vehicle validation. No cleanup writes.")
    }

    /** One cumulative limit across preflight and all replies, even if CRLF straddles chunks. */
    internal class LineBudget {
        private var count = 0
        private var previousCr = false
        fun isBoundary(c: Char): Boolean {
            val boundary = c == '\r' || c == '\n'
            if (boundary && !(c == '\n' && previousCr) && ++count > 256)
                throw ExperimentStop("256 received-line cap exceeded", "The reply exceeded the line limit.")
            previousCr = c == '\r'
            return boundary
        }
    }

    /** The live reader and private archive validate each reply with the same state machine. */
    internal class Reply(private val command: String, private val responder: String?) {
        var deadline = 2000L
            private set
        private val adapterLines = mutableListOf<String>()
        var status: FrameResult? = null
            private set
        private var terminalData = false
        private var sawEcho = false
        private var nextSequence = 1
        val assembly = mutableListOf<Int>()
        fun acceptLine(text: String) {
            if (text.isEmpty()) return
            val compact = text.replace(" ", "").uppercase()
            if (compact == command && !sawEcho && status == null && adapterLines.isEmpty()) { sawEcho = true; return }
            if (responder == null) { adapterLines += text; return }
            if (terminalData) throw ExperimentStop("Unexpected additional response at $command")
            if (text == "NO DATA") {
                if (assembly.isNotEmpty()) throw ExperimentStop(
                    "NO DATA during adapter-managed continuation. No further bytes received.",
                    "The scanner returned no more data.")
                status = FrameResult("NO DATA. Route, timing and support remain inconclusive.", "No data returned.")
                terminalData = true
            } else if (assembly.isNotEmpty()) {
                val bytes = rawFrame(text, responder)
                if (bytes.first() != 0x20 + nextSequence || nextSequence > 2)
                    throw ExperimentStop("Wrong consecutive-frame sequence; no retry")
                val needed = minOf(7, 14 - assembly.size)
                if (bytes.size < needed + 1) throw ExperimentStop("Truncated consecutive frame")
                assembly += bytes.drop(1).take(needed)
                nextSequence++
                terminalData = assembly.size == 14
                status = if (terminalData) FrameResult(identityDescription(assembly))
                    else FrameResult("Incomplete F187 transfer: ${assembly.size}/14 payload bytes retained.")
            } else {
                val result = inspectFrame(text, responder)
                result.firstPayload?.let { assembly.addAll(it) }
                status = result
                if (result.pending) deadline = 5000L
                terminalData = !result.pending && result.firstPayload == null
            }
        }

        fun finish(): FrameResult {
            if (responder == null) {
                validateAdapter(command, adapterLines)
                return FrameResult("Adapter accepted $command")
            }
            if (assembly.isNotEmpty() && assembly.size != 14)
                throw ExperimentStop("Prompt before complete F187 transfer. No retry.",
                    "The scanner ended the reply early.")
            return status ?: throw ExperimentStop("Empty vehicle response", "The scanner returned no reply.")
        }
    }

    internal data class FrameResult(
        val description: String,
        val summary: String = "Part-number reply received. Module unverified.",
        val pending: Boolean = false,
        val firstPayload: List<Int>? = null,
    )

    /** Raw CAN lines only: explicit 11-bit ID, no DLC digit, PCI included. */
    private fun rawFrame(line: String, responder: String): List<Int> {
        val compact = line.replace(" ", "").uppercase()
        if (!Regex("[0-9A-F]{5,19}").matches(compact) || (compact.length - 3) % 2 != 0)
            throw ExperimentStop("Malformed raw CAN line or unexpected adapter text")
        if (compact.take(3) != responder) throw ExperimentStop("Unexpected responder")
        return compact.drop(3).chunked(2).map { it.toInt(16) }
    }

    private fun identityDescription(payload: List<Int>): String {
        val identity = payload.drop(3)
        val hex = identity.joinToString(" ") { it.toString(16).uppercase().padStart(2, '0') }
        val text = if (identity.all { it in 32..126 }) identity.map { it.toChar() }.joinToString("") else "non-printable; see hex"
        return "Complete F187 response. Reported part-number text: $text; hex: $hex. Module attribution unverified."
    }

    private fun inspectFrame(line: String, responder: String): FrameResult {
        val bytes = rawFrame(line, responder)
        val pci = bytes.first()
        val payload: List<Int>
        var announced: Int? = null
        when (pci ushr 4) {
            0 -> {
                val length = pci and 15
                if (length !in 1..7 || bytes.size < length + 1) throw ExperimentStop("Malformed single-frame length")
                payload = bytes.drop(1).take(length)
            }
            1 -> {
                if (bytes.size != 8) throw ExperimentStop("Truncated first frame")
                announced = ((pci and 15) shl 8) + bytes[1]
                if (announced != 14) throw ExperimentStop("First-frame length outside this 14-byte experiment")
                payload = bytes.drop(2)
            }
            else -> throw ExperimentStop("Unsolicited consecutive/flow-control frame")
        }
        if (payload.take(3) == listOf(0x62, 0xf1, 0x87)) {
            if (announced == null) throw ExperimentStop(
                "Unexpected single-frame F187 reply. Received ${payload.size}/14 payload bytes. No retry.",
                "The scanner returned a shorter reply than expected (${payload.size}/14 bytes).", payload)
            return FrameResult("Incomplete F187 transfer: 6/14 payload bytes retained.", firstPayload = payload)
        }
        if (announced == null && payload.size == 3 && payload.take(2) == listOf(0x7f, 0x22)) {
            return when (payload[2]) {
                0x11, 0x31 -> FrameResult("Coherent negative ${payload[2].toString(16).uppercase()}. Read rejected under these conditions.",
                    "The request was rejected.")
                0x78 -> FrameResult("Pending/incomplete. No final result observed.", "No final reply received.", pending = true)
                else -> throw ExperimentStop("Security, conditions, session or unclassified denial. Stop whole run.",
                    "The request was rejected.")
            }
        }
        throw ExperimentStop("Mismatched service/identifier or malformed reply")
    }

    private fun validateAdapter(command: String, lines: List<String>) {
        val value = lines.singleOrNull() ?: throw ExperimentStop("Unexpected adapter response at $command")
        val valid = if (command == "ATI") value.length in 1..128 && value != "?" &&
            !Regex("ERROR|NO DATA|SEARCHING|BUS INIT|STOPPED|BUFFER|UNABLE", RegexOption.IGNORE_CASE).containsMatchIn(value)
        else value == "OK"
        if (!valid) throw ExperimentStop("Adapter precondition failed at $command", "The scanner rejected the required setup.")
    }

    suspend fun rehearse(onUpdate: (ExperimentResult) -> Unit = {}): ExperimentResult =
        run(IdentificationRehearsalTransport(), onUpdate = onUpdate)

    internal class ExperimentStop(
        message: String,
        val summary: String = "The scanner returned an unexpected reply.",
        val receivedPayload: List<Int>? = null,
    ) : Exception(message)
}

/** Constructed responses, no device access. Route state is needed because both payloads are identical. */
internal class IdentificationRehearsalTransport : AdapterTransport {
    override val kind = TransportKind.FAKE
    private var responder = "793"
    private val pending = ArrayDeque<ByteArray>()
    override suspend fun write(request: Request) {
        if (request.text == "ATCRA77E") responder = "77E"
        val reply = when {
            request.text == "ATI" -> "ELM327 simulated\r>"
            request.kind == Request.Kind.ADAPTER -> "OK\r>"
            responder == "793" -> "793 10 0E 62 F1 87 44 45 4D\r793 21 4F 31 32 33 34 35 36\r793 22 37 00 00 00 00 00 00\r>"
            else -> "77E 10 0E 62 F1 87 44 45 4D\r77E 21 4F 31 32 33 34 35 36\r77E 22 38 00 00 00 00 00 00\r>"
        }
        pending.add(reply.toByteArray(Charsets.US_ASCII))
    }
    override suspend fun read(): ByteArray? = pending.removeFirstOrNull()
}
