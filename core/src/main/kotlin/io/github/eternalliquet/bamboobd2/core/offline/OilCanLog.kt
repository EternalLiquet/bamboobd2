package io.github.eternalliquet.bamboobd2.core.offline

import io.github.eternalliquet.bamboobd2.core.protocol.ElmResponseParser
import io.github.eternalliquet.bamboobd2.core.protocol.ParsedResponse
import io.github.eternalliquet.bamboobd2.core.protocol.ProtocolForm
import io.github.eternalliquet.bamboobd2.core.protocol.ResponseFormat

/** Preselected classic CAN route in an existing candump compact log. No socket or replay path. */
internal object OilCanLog {
    private val row = Regex("""\(([0-9]{1,12})\.([0-9]{6})\) +([A-Za-z0-9_.-]{1,15}) +([0-7][0-9A-F]{2})#((?:[0-9A-F]{2}){0,8})""")
    private val format = ResponseFormat(headers = true, form = ProtocolForm.CAN_11BIT)

    private class Frame(val line: Int, val id: String, val data: String) {
        val bytes = data.chunked(2).map { it.toInt(16) }
        val type get() = bytes.first() shr 4
        fun expect(ok: Boolean) {
            require(ok) { "Unexpected CAN frame at line $line" }
        }
    }

    private fun decode(frames: List<Frame>): List<Int> {
        val text = frames.joinToString("\r") { it.id + it.data }
        val result = ElmResponseParser.parseRecorded(text, "", format)
        val message = (result as? ParsedResponse.Messages)?.messages?.singleOrNull()
        return requireNotNull(message) { "Incomplete or invalid CAN message at line ${frames.first().line}" }.bytes
    }

    fun read(
        lines: List<String>, start: Int, tx: String, rx: String,
        accept: (List<Int>, List<Int>, Int, Int) -> Unit,
    ) {
        var time = -1L
        var bus: String? = null
        val frames = lines.asSequence().mapIndexedNotNull { index, text ->
            val number = start + index + 1
            val parts = requireNotNull(row.matchEntire(text)) { "Invalid candump record at line $number" }.groupValues
            val micros = parts[1].toLong() * 1_000_000L + parts[2].toLong()
            require(micros >= time && (bus == null || bus == parts[3])) { "Clock or interface change at line $number" }
            time = micros
            bus = parts[3]
            if (parts[4] != tx && parts[4] != rx) return@mapIndexedNotNull null
            require(parts[5].isNotEmpty()) { "Empty target frame at line $number" }
            Frame(number, parts[4], parts[5])
        }.iterator()

        fun next(id: String): Frame {
            require(frames.hasNext()) { "Incomplete CAN exchange at end of excerpt" }
            return frames.next().also { it.expect(it.id == id) }
        }
        while (frames.hasNext()) {
            val begin = next(tx)
            begin.expect(begin.type == 0)
            val request = decode(listOf(begin))
            val first = next(rx)
            first.expect(first.type == 0 || first.type == 1)
            val reply = mutableListOf(first)
            if (first.type == 1) {
                first.expect(first.bytes.size == 8)
                val length = (first.bytes[0] and 15) * 256 + first.bytes[1]
                first.expect(length in 8..256)
                var remaining = length - 6
                var block = 0
                while (remaining > 0) {
                    if (block == 0) {
                        val control = next(tx)
                        val bytes = control.bytes
                        control.expect(bytes.size >= 3 && bytes[0] == 0x30 &&
                            (bytes[2] in 0..0x7F || bytes[2] in 0xF1..0xF9))
                        block = if (bytes[1] == 0) Int.MAX_VALUE else bytes[1]
                    }
                    val frame = next(rx)
                    frame.expect(frame.type == 2 && frame.bytes.size >= 2)
                    reply += frame
                    remaining -= frame.bytes.size - 1
                    block--
                }
            }
            // The shared framing parser enforces sequence numbers, DLC, completeness and padding bounds.
            accept(request, decode(reply), first.line, reply.last().line)
        }
    }
}
