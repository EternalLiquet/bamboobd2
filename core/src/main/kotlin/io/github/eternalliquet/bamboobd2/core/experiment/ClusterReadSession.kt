package io.github.eternalliquet.bamboobd2.core.experiment

import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationExperiment.ExperimentStop

/** One identifier's reply. [payload] starts at the service byte and may be partial. */
internal class ClusterRecord(val id: Int) {
    val payload = mutableListOf<Int>()
    /** Announced length, once a frame has arrived. */
    var expected: Int? = null
    var rejection: Int? = null
    val complete: Boolean get() = expected != null && payload.size == expected
    val label: String get() = id.toString(16).uppercase().padStart(4, '0')
    val data: List<Int> get() = payload.drop(3)
    val text: String? get() = data.takeIf { complete && it.isNotEmpty() && it.all { b -> b in 32..126 } }
        ?.map { it.toChar() }?.joinToString("")?.trim()
}

/**
 * Fixed reads on 714 -> 77E with the app sending flow control itself. The live run and the saved-report
 * review both drive this class, so a report is accepted only if its commands follow from its replies.
 *
 * It can produce exactly seven frames: five ReadDataByIdentifier requests, one flow-control frame, and
 * Tester Present without a reply (used only to keep the scanner listening after "response pending").
 * There is no session change, security access, write or routine, and no retry of a read.
 */
internal class ClusterReadSession {
    val records = IDENTIFIERS.map(::ClusterRecord)
    private var index = 0
    private val record get() = records[index]
    private var requestAt = 0L
    private var lastSentAt = 0L
    private var polls = 0
    private var pending = false
    private var continuing = false
    private var sequence = 1
    private var frames = 0
    private var noData = false
    private var echoed = false

    /** The only frame that may be sent now, or null when every read has ended. */
    var next: String? = request(IDENTIFIERS.first())
        private set

    fun sent(atMillis: Long) {
        if (next == request(record.id)) requestAt = atMillis
        lastSentAt = atMillis
        frames = 0
        noData = false
        echoed = false
    }

    fun acceptLine(line: String) {
        if (line.isEmpty()) return
        if (!echoed && frames == 0 && !noData && line.replace(" ", "").uppercase() == next) { echoed = true; return }
        if (noData) stop("Unexpected scanner text after NO DATA")
        if (line == "NO DATA") {
            if (frames > 0) stop("NO DATA after a reply in the same exchange")
            noData = true
            return
        }
        val frame = IdentificationExperiment.rawFrame(line, IdentificationRoute.B.responder)
        frames++
        if (continuing) acceptConsecutive(frame) else acceptInitial(frame)
    }

    private fun acceptInitial(frame: List<Int>) {
        if (record.expected != null || record.rejection != null) stop("Unexpected additional response")
        when (frame.first() ushr 4) {
            0 -> {
                val length = frame.first() and 15
                if (length !in 1..7 || frame.size < length + 1) stop("Malformed single-frame length")
                val payload = frame.drop(1).take(length)
                if (next == KEEP_LISTENING && (payload[0] == 0x7e || payload.take(2) == listOf(0x7f, 0x3e))) return
                if (payload.size == 3 && payload.take(2) == listOf(0x7f, 0x22)) {
                    if (payload[2] == 0x78) pending = true else record.rejection = payload[2]
                    return
                }
                requireEcho(payload)
                record.expected = length
                record.payload += payload
            }
            1 -> {
                if (frame.size != 8) stop("Truncated first frame")
                val length = ((frame[0] and 15) shl 8) + frame[1]
                if (length !in 8..MAX_LENGTH) stop("Announced length $length is outside 8..$MAX_LENGTH bytes")
                requireEcho(frame.drop(2))
                record.expected = length
                record.payload += frame.drop(2)
            }
            else -> stop("Unsolicited consecutive or flow-control frame")
        }
    }

    private fun acceptConsecutive(frame: List<Int>) {
        if (record.complete) stop("Unexpected additional response")
        if (frame.first() != 0x20 + (sequence and 15)) stop("Wrong consecutive-frame sequence")
        val needed = minOf(7, record.expected!! - record.payload.size)
        if (frame.size < needed + 1) stop("Truncated consecutive frame")
        record.payload += frame.drop(1).take(needed)
        sequence++
    }

    private fun requireEcho(payload: List<Int>) {
        if (payload.size < 4 || payload.take(3) != listOf(0x62, record.id ushr 8, record.id and 255))
            stop("Mismatched service or identifier, or a reply without data")
    }

    /** Call once the prompt has arrived. Chooses the next frame or stops the whole run. */
    fun settle() {
        val r = record
        r.rejection?.let { code ->
            if (index == 0) stop("The part-number read was rejected (${hex(code)}). Service records not requested.")
            // Only "not supported" and "out of range" say something about this identifier alone.
            if (code != 0x11 && code != 0x31) stop(
                "Read rejected with ${hex(code)}. A different session, security access or other conditions may be needed. This plan never tries them.")
            return advance()
        }
        if (r.complete) {
            if (index == 0 && !isClusterNumber(r.text))
                stop("The reported part number is not a $CLUSTER_PREFIX instrument-cluster number. Service records not requested.")
            return advance()
        }
        if (continuing) stop("Incomplete transfer after flow control: ${r.payload.size}/${r.expected} bytes")
        if (r.expected != null) {
            continuing = true
            next = FLOW_CONTROL
            return
        }
        if (!pending) stop(if (noData) "NO DATA. Route, timing and support remain inconclusive." else "Empty reply")
        // Compare send times only, so a saved report reproduces the same decision.
        if (polls >= MAX_POLLS || lastSentAt - requestAt >= PENDING_LIMIT_MILLIS)
            stop("The control unit kept reporting \"pending\". No final reply.")
        polls++
        next = KEEP_LISTENING
    }

    private fun advance() {
        index++
        pending = false
        continuing = false
        sequence = 1
        next = if (index < records.size) request(record.id) else null
        if (next == null) index = records.lastIndex
    }

    private fun stop(reason: String): Nothing = throw ExperimentStop("${record.label}: $reason No retry.", progress())

    /** Counts only. Never include identifier text or record bytes here. */
    fun progress(): String = records.filter { it.expected != null || it.rejection != null }
        .joinToString(" ") { r ->
            r.rejection?.let { "${r.label} rejected (${hex(it)})." } ?: "${r.label} ${r.payload.size}/${r.expected} bytes."
        }.ifEmpty { "No reply bytes received." }

    /** Private evidence: contains the reported part number and raw record bytes. */
    fun evidence(): List<String> = records.mapNotNull { r ->
        val rejection = r.rejection
        when {
            rejection != null -> "${r.label}: rejected with ${hex(rejection)}."
            !r.complete -> null
            else -> "${r.label}: ${r.data.joinToString(" ", transform = ::hex)}" +
                if (r.id == IDENTIFIERS.first()) " (${r.text ?: "not printable"})." else "."
        }
    }

    companion object {
        /**
         * F187 is the UDS spare part number. 0351..0354 are published only for the Panamera 970 cluster (OWIS ed27a98,
         * docs/SERVICE_FUNCTIONS_970.md line 30). On the 92A they are a hypothesis these reads are meant to test.
         */
        val IDENTIFIERS = listOf(0xF187, 0x0351, 0x0352, 0x0353, 0x0354)
        const val CLUSTER_PREFIX = "7P5920"
        /** Continue, no block limit, 10 ms separation, zero padding. */
        const val FLOW_CONTROL = "30000A0000000000"
        /** Tester Present with the reply suppressed. */
        const val KEEP_LISTENING = "023E800000000000"
        const val MAX_LENGTH = 128
        const val MAX_POLLS = 20
        const val EXCHANGE_MILLIS = 2000L
        const val PENDING_LIMIT_MILLIS = 5000L

        fun request(id: Int): String = "0322" + id.toString(16).uppercase().padStart(4, '0') + "00000000"
        private fun hex(value: Int) = value.toString(16).uppercase().padStart(2, '0')
        private fun isClusterNumber(text: String?): Boolean =
            text?.filter { it.isLetterOrDigit() }?.uppercase()?.startsWith(CLUSTER_PREFIX) == true
    }
}
