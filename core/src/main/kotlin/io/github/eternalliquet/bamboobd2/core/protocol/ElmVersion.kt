package io.github.eternalliquet.bamboobd2.core.protocol

private val banner = Regex("""ELM327 +v([0-9]{1,2}\.[0-9]{1,2}[a-z]?)""", RegexOption.IGNORE_CASE)

/** A self-reported version never establishes firmware or flow-control support. */
internal fun elmVersion(text: String): String? {
    if (text.length > 128) return null
    val match = banner.matchEntire(text) ?: return null
    return "ELM327 v" + match.groupValues[1]
}
