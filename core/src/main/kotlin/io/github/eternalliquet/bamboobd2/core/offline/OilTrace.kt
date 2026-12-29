package io.github.eternalliquet.bamboobd2.core.offline

internal data class LastService(val km: Int, val year: Int, val month: Int, val day: Int) {
    val date get() = year * 10000 + month * 100 + day
}

internal class OilSample(
    val oil: LastService,
    val intermediate: LastService?,
    val main: LastService?,
    val reads: Map<String, Read>,
) {
    class Read(val line: Int, val dataOffset: Int, val bytes: List<Int>)
}

/** A read-only excerpt of OWIS trace v1. The configured route is not bus evidence. */
internal class OilTrace private constructor(val route: String, val samples: List<OilSample>) {
    companion object {
        fun parse(input: String): OilTrace = Parser(input).parse()
    }

    private class Parser(input: String) {
        private val alias = Regex("[a-zA-Z0-9_-]{1,16}")
        private val digest = Regex("[A-Fa-f0-9]{64}")
        private val canId = Regex("[0-7][0-9A-F]{2}")
        private val octet = Regex("[0-9A-F]{2}")
        private val calendar = Regex("20[0-9]{2}-[0-9]{2}-[0-9]{2}")
        private val lines: List<String>
        private var line = 0

        init {
            require(input.length <= ManufacturerRecording.MAX_JSON_CHARS) { "Oil trace too large" }
            lines = input.trimEnd('\r', '\n').lineSequence().take(1073).toList()
            require(lines.size <= 1072 && lines.all { it.length in 1..769 }) { "Check excerpt size and empty lines" }
        }

        private fun expect(ok: Boolean, reason: String) {
            require(ok) { "Oil trace line $line. $reason" }
        }

        private fun next(): String {
            expect(line < lines.size, "Incomplete sample or exchange")
            return lines[line++]
        }

        private fun record(category: String): LastService? {
            val fields = next().split(' ')
            if (fields == listOf(category, "unknown")) return null
            expect(fields.size == 3 && fields[0] == category && calendar.matches(fields[2]),
                "Expected $category, km and ISO date")
            val km = fields[1].toIntOrNull()
            val (year, month, day) = fields[2].split('-').map { it.toInt() }
            val days = when (month) {
                2 -> if (year % 4 == 0) 29 else 28
                4, 6, 9, 11 -> 30
                in 1..12 -> 31
                else -> 0
            }
            expect(km != null && km in 1..9_999_999 && day in 1..days, "Invalid km or calendar date")
            return LastService(requireNotNull(km), year, month, day)
        }

        private fun bytes(direction: String): List<Int> {
            val row = next().split(' ')
            expect(row.first() == direction && row.size in 2..257 && row.drop(1).all(octet::matches),
                "Expected $direction and space-separated uppercase hex bytes")
            return row.drop(1).map { it.toInt(16) }
        }

        private fun reads(): Map<String, OilSample.Read> {
            val reads = mutableMapOf<String, OilSample.Read>()
            while (line < lines.size && !lines[line].startsWith("sample ")) {
                val request = bytes("T")
                // Use the shared union of modeled identifier widths, without inferring a protocol.
                val offset = positiveDataOffset(DiagnosticProtocol.KWP, request)
                expect(offset != null && (request[0] == 0x21 || request[0] == 0x22 && request[1] != 0xF1),
                    "Expected a single read identifier outside the F1xx identification range")
                val key = lines[line - 1].substring(2).replace(" ", "").let { it.take(2) + "/" + it.drop(2) }
                expect(key !in reads && reads.size < 64, "Duplicate read or more than 64 exchanges")
                val response = bytes("R")
                expect(response.size > request.size && response[0] == request[0] + 0x40 &&
                    response.subList(1, request.size) == request.drop(1), "Missing data or mismatched positive response")
                reads[key] = OilSample.Read(line, requireNotNull(offset), response)
            }
            expect(reads.isNotEmpty(), "No read pairs")
            return reads
        }

        fun parse(): OilTrace {
            val sources = mutableSetOf<String>()
            val samples = mutableListOf<OilSample>()
            var identity = emptyList<String>()
            var route = ""
            while (line < lines.size) {
                val header = next().split(' ')
                expect(samples.size < 8 && header.size == 4 && header[0] == "sample" &&
                    alias.matches(header[1]) && alias.matches(header[2]) && digest.matches(header[3]),
                    "Expected sample, two short aliases and original SHA-256 (at most 8 samples)")
                val aliases = header.subList(1, 3)
                expect(identity.isEmpty() || aliases == identity, "Different vehicle or cluster")
                identity = aliases
                expect(sources.add(header.last().lowercase()), "Repeated source")
                val oil = requireNotNull(record("oil")) { "Missing last oil service" }
                val intermediate = record("intermediate")
                val main = record("main")
                expect(next() == "# OWIS trace v1", "Missing OWIS v1 header")
                val path = next().split(' ')
                expect(path.size == 4 && path[0] == "@" && canId.matches(path[1]) && canId.matches(path[2]) &&
                    path[1] != path[2] && path[3] == "0", "Expected one configured standard CAN route")
                val pair = path[1] + "/" + path[2]
                expect(route.isEmpty() || route == pair, "Different configured route")
                route = pair
                val reads = reads()
                expect(samples.none { prior -> prior.reads.keys == reads.keys &&
                    reads.all { (key, read) -> read.bytes == prior.reads[key]?.bytes } }, "Repeated excerpt")
                samples += OilSample(oil, intermediate, main, reads)
            }
            return OilTrace(route, samples)
        }
    }
}
