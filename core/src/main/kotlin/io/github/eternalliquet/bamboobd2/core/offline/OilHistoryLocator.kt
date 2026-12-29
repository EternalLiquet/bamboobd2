package io.github.eternalliquet.bamboobd2.core.offline

/** Searches existing, assembled read replies. No result is a service definition or an executable request. */
internal object OilHistoryLocator {
    private class Fit(val key: String, val offset: Int, val width: Int, val format: String, val lines: List<String>) {
        fun separate(other: Fit) = key != other.key || offset + width <= other.offset || other.offset + other.width <= offset
        fun describe() = "$key | offset $offset | $format | response lines ${lines.joinToString(",")}"
    }

    fun render(input: String): String {
        val trace = OilTrace.parse(input)
        val samples = trace.samples
        val mileage = mutableListOf<Fit>()
        val dates = mutableListOf<Fit>()
        val encodings = samples.map { encodings(it.oil) }
        for ((key, first) in samples.first().reads.toSortedMap()) {
            val replies = samples.mapNotNull { it.reads[key] }
            if (replies.size != samples.size || replies.any { it.bytes.size != first.bytes.size }) continue
            val lines = replies.map { it.lines }
            for ((label, bytes) in encodings.first()) {
                val target = if (label.endsWith(" km")) mileage else dates
                val patterns = encodings.mapNotNull { it[label] }
                if (patterns.size != replies.size) continue
                for (start in first.dataOffset..first.bytes.size - bytes.size) {
                    if (replies.indices.all { i ->
                            patterns[i].indices.all { j -> replies[i].bytes[start + j] == patterns[i][j] }
                        }) {
                        require(target.size < 256) { "Too many competing matches. Narrow the existing evidence." }
                        target += Fit(key, start, bytes.size, label, lines)
                    }
                }
            }
        }
        val count = mileage.sumOf { km -> dates.count(km::separate) }
        return buildString {
            val noun = if (samples.size == 1) "sample" else "samples"
            appendLine("Oil history search | ${samples.size} $noun | configured ${trace.route}")
            appendLine("Reported history: ${changes(samples)}")
            appendLine("Non-overlapping mileage/date combinations: $count")
            if (count == 0) {
                appendLine(when {
                    mileage.isEmpty() && dates.isEmpty() -> "No mileage or date fits."
                    mileage.isEmpty() -> "No mileage fit."
                    dates.isEmpty() -> "No date fit."
                    else -> "All fits overlap. No independent pair."
                })
            }
            for (fit in mileage) {
                val label = if (dates.any(fit::separate)) "km" else "unpaired km"
                appendLine("$label | ${fit.describe()}")
            }
            for (fit in dates) {
                val label = if (mileage.any(fit::separate)) "date" else "unpaired date"
                appendLine("$label | ${fit.describe()}")
            }
            appendLine("Hypotheses only. No verified module, field definition or reset.")
        }
    }

    private fun changes(samples: List<OilSample>): String {
        if (samples.size == 1) return "Single observation. Change unknown."
        val oils = samples.map { it.oil }
        val advanced = oils.first() != oils.last() && oils.zipWithNext().all { (a, b) ->
            a == b || b.date > a.date && b.km > a.km
        }
        val change = if (advanced) "oil date and km advanced." else "No consistent oil advance."
        fun status(records: List<LastService?>): String {
            val changed = records.filterNotNull().distinct().size > 1
            return when {
                changed && null in records -> "changed, incomplete coverage"
                changed -> "changed"
                null in records -> "incomplete coverage"
                else -> "unchanged"
            }
        }
        val intermediate = status(samples.map { it.intermediate })
        val main = status(samples.map { it.main })
        if (intermediate == "unchanged" && main == "unchanged") return "$change Both inspection records stayed unchanged."
        return "$change Intermediate $intermediate. Main $main."
    }

    /** Finite search hypotheses, not a claim about a particular vehicle or tool's encoding. */
    private fun encodings(service: LastService): Map<String, List<Int>> = buildMap {
        for (scale in listOf(1, 10, 100)) {
            if (service.km % scale != 0) continue
            val n = service.km / scale
            for (width in 2..4) {
                if (n.toLong() >= (1L shl (8 * width)) - 1) continue
                val little = List(width) { (n ushr (it * 8)) and 255 }
                put("$width bytes BE x$scale km", little.reversed())
                put("$width bytes LE x$scale km", little)
            }
        }
        val ymd = listOf(service.year - 2000, service.month, service.day)
        put("YMD binary (2000)", ymd)
        put("DMY binary (2000)", ymd.reversed())
        val decimal = ymd.map { it / 10 * 16 + it % 10 }
        put("YMD BCD (2000)", decimal)
        put("DMY BCD (2000)", decimal.reversed())
        val full = listOf(service.year shr 8, service.year and 255, service.month, service.day)
        put("YMD binary (16-bit year BE)", full)
        put("DMY binary (16-bit year LE)", full.reversed())
    }
}
