package io.github.eternalliquet.bamboobd2.core.experiment

import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationExperiment.ExperimentStop

/** One identifier's reply. [payload] starts at the service byte and may be partial. */
internal class ClusterRecord(val id: Int) {
    val payload = mutableListOf<Int>()
    /** Announced length, once a frame has arrived. */
    var expected: Int? = null
    var rejection: Int? = null
    val complete: Boolean get() = expected != null && payload.size == expected
    var settled = false
    val label: String get() = id.toString(16).uppercase().padStart(4, '0')
    val data: List<Int> get() = payload.drop(3)
    val text: String? get() = data.takeIf { settled && complete && it.isNotEmpty() && it.all { b -> b in 32..126 } }
        ?.map { it.toChar() }?.joinToString("")?.trim()
}

/**
 * Fixed B exchange shared by execution and archive verification. The live selection ends
 * after F187. Only the offline model includes candidate Panamera service records.
 */
internal class ClusterReadSession(plan: IdentificationPlan) {
    val records = identifiers(plan).map(::ClusterRecord)
    private val flowControl = continuation(plan)
    private var index = 0
    private val record get() = records[index]
    private var pending = false
    private var continuing = false
    private var sequence = 1
    private var frames = 0
    private var noData = false
    private var continuationFailure: String? = null
    private var echoed = false

    /** The only frame that may be sent now, or null when every read has ended. */
    var next: String? = request(records.first().id)
        private set

    fun sent() {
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
                if (payload.size == 3 && payload.take(2) == listOf(0x7f, 0x22)) {
                    if (payload[2] == 0x78) pending = true else record.rejection = payload[2]
                    return
                }
                if (index == 0) stop("Expected a 14-byte multipart F187 reply")
                requireEcho(payload)
                record.expected = length
                record.payload += payload
            }
            1 -> {
                if (frame.size != 8) stop("Truncated first frame")
                val length = ((frame[0] and 15) shl 8) + frame[1]
                if (index == 0 && length != 14) stop("Expected a 14-byte F187 reply")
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
        r.settled = r.complete || r.rejection != null
        r.rejection?.let { code ->
            if (index == 0) stop("The part-number read was rejected (${hex(code)}). Service records not requested.")
            // An unsupported service (11) applies to the whole sequence.
            if (code != 0x31) stop("Read rejected with " + hex(code) + ". Stopping the sequence.")
            return advance()
        }
        if (r.complete) {
            if (index == 0 && records.size > 1 && !isClusterNumber(r.text))
                stop("The reported part number is not a $CLUSTER_PREFIX instrument-cluster number. Service records not requested.")
            return advance()
        }
        if (continuing) {
            val reason = when {
                noData -> "The scanner reported NO DATA after flow control."
                frames == 0 -> "The scanner returned an empty prompt after flow control."
                else -> "The scanner ended the transfer before all remaining frames arrived."
            }
            continuationFailure = reason
            stop(reason)
        }
        if (r.expected != null) {
            continuing = true
            next = flowControl
            return
        }
        stop(when {
            noData -> "NO DATA. Route, timing and support remain inconclusive."
            pending -> "Response pending without a final reply."
            else -> "Empty reply."
        })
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
            if (!r.settled) {
                val reason = continuationFailure ?: "Incomplete exchange."
                return@joinToString "${r.label} ${r.payload.size}/${r.expected ?: "?"} bytes. $reason"
            }
            r.rejection?.let { "${r.label} rejected (${hex(it)})." } ?: "${r.label} ${r.payload.size}/${r.expected} bytes."
        }.ifEmpty {
            when {
                noData -> "The scanner reported NO DATA."
                pending -> "Response pending. No final reply recorded."
                else -> "No valid part-number reply recorded."
            }
        }

    /** Private evidence: contains the reported part number and raw record bytes. */
    fun evidence(): List<String> = records.mapNotNull { r ->
        val rejection = r.rejection
        when {
            !r.settled -> null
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
        private val IDENTIFIERS = listOf(0xF187, 0x0351, 0x0352, 0x0353, 0x0354)
        const val CLUSTER_PREFIX = "7P5920"
        fun identifiers(plan: IdentificationPlan): List<Int> = when (plan) {
            IdentificationPlan.CLUSTER_READ -> IDENTIFIERS
            IdentificationPlan.B_HOST -> listOf(0xF187)
            else -> error("Not a host-managed plan")
        }
        fun continuation(plan: IdentificationPlan): String = when (plan) {
            IdentificationPlan.CLUSTER_READ -> "30000A0000000000" // Long simulated records only
            IdentificationPlan.B_HOST -> IdentificationExperiment.HOST_FLOW_CONTROL
            else -> error("Not a host-managed plan")
        }
        const val MAX_LENGTH = 128
        const val EXCHANGE_MILLIS = 2000L

        fun request(id: Int): String = "0322" + id.toString(16).uppercase().padStart(4, '0') + "00000000"
        private fun hex(value: Int) = value.toString(16).uppercase().padStart(2, '0')
        private fun isClusterNumber(text: String?): Boolean =
            text?.matches(Regex("7P5920[0-9]{3}[A-Z0-9]{2}")) == true
    }
}
