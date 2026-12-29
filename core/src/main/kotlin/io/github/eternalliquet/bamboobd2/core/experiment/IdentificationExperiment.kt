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

/** Only these fixed selections can be started. Imported recordings never supply a route. */
enum class IdentificationPlan(val id: String, internal val version: Int) {
    BOTH(IdentificationExperiment.PLAN_ID, 6),
    B_ONLY("single-endpoint-b-f187-adapter-flow-control-v7", 7),
    /** B's part number, then four service-record reads only if it is a cluster number. Host flow control. */
    CLUSTER_READ("cluster-service-records-host-flow-control-v8", 8);

    internal val routes: List<IdentificationRoute> get() = when (this) {
        BOTH -> listOf(IdentificationRoute.A, IdentificationRoute.B)
        B_ONLY, CLUSTER_READ -> listOf(IdentificationRoute.B)
    }
}

internal enum class IdentificationRoute(val header: String, val responder: String) {
    A("729", "793"),
    B("714", "77E"),
}

/** Fixed experiment. Explicit LIVE entry point is separate from rehearsal and never accepts imported commands. */
object IdentificationExperiment {
    const val PLAN_ID = "two-endpoint-f187-adapter-flow-control-v6"
    const val RAW_REQUEST = "0322F18700000000"
    private val setup = listOf("ATPC", "ATD", "ATM0", "ATI", "ATE0", "ATL0", "ATS1", "ATH1", "ATD0",
        "ATR1", "ATAT0", "ATST7D", "ATTP6", "ATCAF0", "ATCFC0", "ATCEA", "ATAL")
    private val changeRoute = listOf("ATCFC0", "ATPC", "ATCAF0", "ATCEA", "ATAL")

    // ELM327DSL pp14, 18, 62–63: CFC operates independently of CAF. Mode 1
    // needs both the outgoing header and data set before enabling responses.
    private fun setupFor(index: Int, route: IdentificationRoute): List<String> =
        (if (index == 0) setup else changeRoute) + listOf(
            "ATSH${route.header}", "ATCRA${route.responder}", "ATFCSH${route.header}", "ATFCSD30020A", "ATFCSM1", "ATCFC1", "ATBI",
        )

    // The scanner holds each reply until ATST expires. 7D (500 ms) delayed v5's flow control to about 517 ms after the
    // first frame, and the transfer never continued. 19 is 100 ms. No ATFC*: the scanner must stay silent by itself.
    internal val clusterSetup: List<String> = setup.map { if (it == "ATST7D") "ATST19" else it } +
        listOf("ATSH${IdentificationRoute.B.header}", "ATCRA${IdentificationRoute.B.responder}", "ATBI")

    val commands: List<String> get() = commandsFor(IdentificationPlan.BOTH)

    /** For CLUSTER_READ, flow control and keep-listening frames depend on the replies and are not listed. */
    fun commandsFor(plan: IdentificationPlan): List<String> =
        if (plan == IdentificationPlan.CLUSTER_READ) clusterSetup + ClusterReadSession.IDENTIFIERS.map(ClusterReadSession::request)
        else plan.routes.flatMapIndexed { index, route -> setupFor(index, route) + RAW_REQUEST }

    private const val UNKNOWN = "Diagnostic family, module identity and Porsche applicability remain unknown. No service fields or reset verified."

    private fun clusterPreview(): String = buildString {
        val plan = IdentificationPlan.CLUSTER_READ
        appendLine("${plan.id}. A live run requires an explicit operator action.")
        appendLine("Reads only, on B 714 -> 77E. Normal ISO-TP, 11-bit CAN and 500 kbit/s are assumed.")
        appendLine("F187 is the reported part number. 0351 to 0354 are service records published for the Panamera 970 cluster. The Cayenne may not have them, or may use them differently.")
        commandsFor(plan).forEachIndexed { index, command -> appendLine("${index + 1}. $command\\r") }
        appendLine("The four service records are requested only after a complete part number starting with ${ClusterReadSession.CLUSTER_PREFIX}.")
        appendLine("The app sends flow control itself: ${ClusterReadSession.FLOW_CONTROL}, at most once per read, only after a valid first frame. The scanner's automatic flow control stays off.")
        appendLine("If the control unit reports \"pending\", the app sends ${ClusterReadSession.KEEP_LISTENING} (Tester Present, no reply requested) to keep the scanner listening: at most ${ClusterReadSession.MAX_POLLS} in the run and none once 5 s have passed since that read.")
        appendLine("No session change, security access, write, reset, retry or identifier search. A read rejected with 11 or 31 is recorded and the next one follows. Any other rejection, NO DATA or incomplete transfer stops the run.")
        appendLine("2s per exchange / 60s total; ${ClusterReadSession.MAX_LENGTH} bytes per record; 64 KiB transcript and 256 received lines.")
        appendLine("ATD restores configurable defaults; ATBI bypasses protocol validation. Reads may cause warnings, wake modules or drain power. Host limits do not bound physical controller retries.")
        appendLine(UNKNOWN)
    }

    fun preview(plan: IdentificationPlan = IdentificationPlan.BOTH): String = if (plan == IdentificationPlan.CLUSTER_READ) clusterPreview() else buildString {
        appendLine("${plan.id}. A live run requires an explicit operator action.")
        appendLine("This experiment assumes normal ISO-TP, 11-bit CAN and 500 kbit/s.")
        if (plan == IdentificationPlan.BOTH) {
            appendLine("A 729 -> 793 is a reported route with module identity unknown.")
        }
        appendLine("B 714 -> 77E is a low-confidence cluster hypothesis based on a Porsche 981 and a Golf. The Cayenne may route it to a different module.")
        val sequence = commandsFor(plan)
        sequence.forEachIndexed { index, command ->
            if (index > 0 && sequence[index - 1] == RAW_REQUEST) appendLine("Wait at least 1 second after A's terminal prompt.")
            appendLine("${index + 1}. $command\\r")
        }
        appendLine(when (plan) {
            IdentificationPlan.BOTH -> "At most two F187 requests from the app."
            else -> "At most one F187 request from the app."
        })
        appendLine("No manual continuation, retry, fallback or cleanup writes.")
        val headers = plan.routes.joinToString(" or ") { it.header }
        appendLine("The adapter can send flow control for every accepted first frame before the app validates it. Mode 1 uses $headers, data 30 02 0A (two frames, 10 ms separation), adapter padding. The app cannot count or cap these transmissions.")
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
        plan: IdentificationPlan = IdentificationPlan.BOTH,
        onUpdate: (ExperimentResult) -> Unit = {},
    ): ExperimentResult {
        require(transport.kind == TransportKind.FAKE) { "Rehearsal accepts FAKE only; use the explicit live entry point for an operator-triggered run" }
        return execute(transport, timeSource, false, plan, onUpdate)
    }

    /** Caller owns this exclusive connection and must close it on every exit, including cancellation. */
    suspend fun runLive(
        transport: AdapterTransport,
        timeSource: TimeSource = TimeSource.Monotonic,
        plan: IdentificationPlan = IdentificationPlan.BOTH,
        onUpdate: (ExperimentResult) -> Unit = {},
    ): ExperimentResult {
        require(transport.kind == TransportKind.LIVE) { "Live experiment requires a LIVE transport; imported REPLAY and FAKE cannot activate it" }
        return execute(transport, timeSource, true, plan, onUpdate)
    }

    private suspend fun execute(
        transport: AdapterTransport,
        timeSource: TimeSource,
        live: Boolean,
        plan: IdentificationPlan,
        onUpdate: (ExperimentResult) -> Unit,
    ): ExperimentResult {
        val started = timeSource.markNow()
        val routes = plan.routes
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
        val flowControl = if (plan == IdentificationPlan.CLUSTER_READ)
            " with host-managed flow control. Host attempt and receive times only. ECU timing is unobserved. "
        else " with adapter-managed flow control (mode 1). Host attempt and receive times only. " +
            "Adapter transmissions and ECU timing are unobserved. "
        fun publish(outcome: ExperimentOutcome, reason: String, message: String = ""): ExperimentResult = ExperimentResult(
            outcome, (observations + listOfNotNull(currentEvidence) + reason + UNKNOWN).distinct().joinToString(" "),
            recorder.script(plan.id, (if (live) "Bluetooth Classic identification attempt" else "Constructed software rehearsal") +
                flowControl + "Outcome: $outcome. $reason")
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

        /** One write and its reply lines up to the prompt. The only place that touches the transport after startup. */
        suspend fun transact(
            command: String, kind: Request.Kind, deadline: () -> Long, onAttempt: (Long) -> Unit = {}, acceptLine: (String) -> Unit,
        ) {
            currentCoroutineContext().ensureActive()
            val writeBytes = command.length + 1
            if (writeBytes > 65536 - retainedBytes) throw ExperimentStop("64 KiB transcript cap exceeded before write")
            retainedBytes += writeBytes
            requestAtMillis += started.elapsedNow().inWholeMilliseconds
            onAttempt(requestAtMillis.last())
            recorder.onWrite(command)
            publish(ExperimentOutcome.RUNNING, "Attempting $command; delivery not established.")
            val start = timeSource.markNow()
            // The write is inside the same two-second deadline as the initial response.
            withTimeout(2000L) { transport.write(Request(command, kind)) }
            val line = StringBuilder()
            fun consumeLine() {
                acceptLine(line.toString().trim())
                line.clear()
            }
            while (true) {
                currentCoroutineContext().ensureActive()
                val remaining = deadline() - start.elapsedNow().inWholeMilliseconds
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
                if (prompt) return
            }
        }

        suspend fun exchange(command: String, responder: String? = null): String {
            val vehicle = responder != null
            currentEvidence = null
            if (vehicle && (++attemptedFrames > routes.size || command != RAW_REQUEST)) throw ExperimentStop("Unexpected vehicle request")
            val reply = Reply(command, responder)
            transact(command, if (vehicle) Request.Kind.VEHICLE else Request.Kind.ADAPTER, { reply.deadline }) { text ->
                reply.acceptLine(text)
                partialSize = reply.assembly.size
                reply.status?.let { currentEvidence = "Responder $responder: ${it.description}" }
            }
            val final = reply.finish(synthetic = !live)
            if (!vehicle) return final.description
            routeSummaries += "Read $attemptedFrames: ${final.summary}"
            currentEvidence = null
            partialSize = 0
            return final.description
        }

        suspend fun readCluster() {
            for (command in clusterSetup) exchange(command)
            val session = ClusterReadSession()
            try {
                while (true) {
                    val command = session.next ?: break
                    transact(command, Request.Kind.VEHICLE, { ClusterReadSession.EXCHANGE_MILLIS }, session::sent, session::acceptLine)
                    session.settle()
                }
            } finally {
                // Keep whatever arrived, however the run ends.
                observations += session.evidence()
                currentEvidence = session.progress()
            }
            routeSummaries += session.progress()
        }

        try {
            withTimeout(60000L) {
                if (live) drainStartup()
                if (plan == IdentificationPlan.CLUSTER_READ) readCluster()
                else for ((index, route) in routes.withIndex()) {
                    if (index > 0) delay(1000L)
                    for (command in setupFor(index, route)) exchange(command)
                    val reply = exchange(RAW_REQUEST, route.responder)
                    observations += "${route.name} (${route.header} -> ${route.responder}): $reply"
                }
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

        fun finish(synthetic: Boolean): FrameResult {
            if (responder == null) {
                val version = validateAdapter(command, adapterLines, synthetic)
                return FrameResult("Adapter accepted $command", scannerVersion = version)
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
        val scannerVersion: String? = null,
    )

    /** Raw CAN lines only: explicit 11-bit ID, no DLC digit, PCI included. */
    internal fun rawFrame(line: String, responder: String): List<Int> {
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

    private fun validateAdapter(command: String, lines: List<String>, synthetic: Boolean): String? {
        val value = lines.singleOrNull() ?: throw ExperimentStop("Unexpected adapter response at $command")
        if (command == "ATI") {
            if (synthetic && value == "ELM327 simulated") return null
            return elmVersion(value)
                ?: throw ExperimentStop("Unrecognized identification reply at ATI", "Scanner version unrecognized. Setup stopped.")
        }
        if (value != "OK") throw ExperimentStop("Adapter precondition failed at $command", "The scanner rejected the required setup.")
        return null
    }

    suspend fun rehearse(
        plan: IdentificationPlan = IdentificationPlan.BOTH,
        onUpdate: (ExperimentResult) -> Unit = {},
    ): ExperimentResult = run(IdentificationRehearsalTransport(plan), plan = plan, onUpdate = onUpdate)

    internal class ExperimentStop(
        message: String,
        val summary: String = "The scanner returned an unexpected reply.",
        val receivedPayload: List<Int>? = null,
    ) : Exception(message)
}

/** Constructed responses, no device access. Route state is needed because both payloads are identical. */
internal class IdentificationRehearsalTransport(private val plan: IdentificationPlan = IdentificationPlan.BOTH) : AdapterTransport {
    override val kind = TransportKind.FAKE
    private var responder = "793"
    private val pending = ArrayDeque<ByteArray>()
    override suspend fun write(request: Request) {
        if (request.text == "ATCRA77E") responder = "77E"
        val reply = when {
            request.text == "ATI" -> "ELM327 simulated\r>"
            request.kind == Request.Kind.ADAPTER -> "OK\r>"
            plan == IdentificationPlan.CLUSTER_READ -> clusterReply(request.text)
            responder == "793" -> "793 10 0E 62 F1 87 44 45 4D\r793 21 4F 31 32 33 34 35 36\r793 22 37 00 00 00 00 00 00\r>"
            else -> "77E 10 0E 62 F1 87 44 45 4D\r77E 21 4F 31 32 33 34 35 36\r77E 22 38 00 00 00 00 00 00\r>"
        }
        pending.add(reply.toByteArray(Charsets.US_ASCII))
    }
    override suspend fun read(): ByteArray? = pending.removeFirstOrNull()

    /** Invented bytes. They do not suggest what a real record contains. */
    private fun clusterReply(request: String): String = when (request) {
        ClusterReadSession.request(0xF187) -> "77E 10 0E 62 F1 87 37 50 35\r>"
        ClusterReadSession.FLOW_CONTROL -> "77E 21 39 32 30 44 45 4D 4F\r77E 22 31 00 00 00 00 00 00\r>"
        ClusterReadSession.request(0x0354) -> "77E 03 7F 22 31 00 00 00 00\r>"
        else -> "77E 07 62 ${request.substring(4, 6)} ${request.substring(6, 8)} 01 02 03 04\r>"
    }
}
