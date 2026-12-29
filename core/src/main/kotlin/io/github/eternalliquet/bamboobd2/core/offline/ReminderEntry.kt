package io.github.eternalliquet.bamboobd2.core.offline

import kotlinx.serialization.Serializable

/** Literal display categories. Unqualified "Service" does not identify a main-inspection field. */
@Serializable
enum class ReminderKind(val label: String) {
    OIL("Oil change"), INTERMEDIATE("Interm. service"), SERVICE("Service"),
}

@Serializable
enum class DistanceUnit(val label: String) { MILES("mi"), KILOMETRES("km") }

@Serializable
enum class DueIndicator(val label: String) { UNKNOWN("Not shown"), DUE("Due"), OVERDUE("Overdue") }

/** A manual transcription. The slot groups user entries and never selects a connected vehicle. */
@Serializable
data class ReminderEntry(
    val recordedAt: Long,
    val slot: Int,
    val kind: ReminderKind,
    val distance: Int? = null,
    val unit: DistanceUnit? = null,
    val days: Int? = null,
    val dueMonth: String? = null,
    val indicator: DueIndicator = DueIndicator.UNKNOWN,
) {
    /** Input bounds are transcription limits, not manufacturer maintenance schedules. */
    fun problem(): String? = when {
        recordedAt <= 0L -> "Invalid entry time."
        slot !in 1..3 -> "Choose a vehicle slot."
        distance == null && unit != null -> "Enter a distance or clear the unit."
        distance != null && unit == null -> "Choose miles or kilometres."
        distance != null && distance !in -999999..999999 -> "Use up to six digits for distance."
        days != null && days !in -9999..9999 -> "Use up to four digits for days."
        dueMonth != null && !month.matches(dueMonth) -> "Enter a valid month as YYYY-MM (1900 to 2199)."
        distance == null && days == null && dueMonth == null && indicator == DueIndicator.UNKNOWN ->
            "Record a distance, days, due month or displayed status."
        else -> null
    }

    /** Preserve the display precision. Neither a change nor the sign of a value implies any operation. */
    fun comparisonTo(older: ReminderEntry): List<String> {
        if (older.slot != slot || older.kind != kind || older.recordedAt >= recordedAt ||
            older.problem() != null || problem() != null) return emptyList()
        return buildList {
            if (distance != null || older.distance != null) add(when {
                distance == null || older.distance == null -> "Distance missing in one entry"
                unit != older.unit -> "Distance units differ"
                else -> "Distance " + change(distance - older.distance, requireNotNull(unit).label)
            })
            if (days != null || older.days != null) add(when {
                days == null || older.days == null -> "Time missing in one entry"
                else -> "Time " + change(days - older.days, if (kotlin.math.abs(days - older.days) == 1) "day" else "days")
            })
            if (dueMonth != null || older.dueMonth != null) add(when {
                dueMonth == null || older.dueMonth == null -> "Due month missing in one entry"
                dueMonth == older.dueMonth -> "Due month unchanged"
                else -> "Due month ${older.dueMonth} → $dueMonth"
            })
            if (indicator != DueIndicator.UNKNOWN || older.indicator != DueIndicator.UNKNOWN) {
                add(if (indicator == older.indicator) "Status unchanged"
                    else "Status ${older.indicator.label} → ${indicator.label}")
            }
        }
    }

    private fun change(delta: Int, unit: String) = when {
        delta < 0 -> "−${-delta} $unit"
        delta > 0 -> "+$delta $unit"
        else -> "unchanged"
    }

    private companion object {
        val month = Regex("(?:19|20|21)[0-9]{2}-(?:0[1-9]|1[0-2])")
    }
}
