package io.github.eternalliquet.bamboobd2.core.offline

import org.junit.Assert.*
import org.junit.Test

class ReminderEntryTest {
    private val a = ReminderEntry(100, 1, ReminderKind.OIL, 200, DistanceUnit.MILES, 9, "2027-01")

    @Test fun zerosMissingValuesAndExplicitDueStatesAreDifferent() {
        val blank = ReminderEntry(1, 1, ReminderKind.INTERMEDIATE)
        assertNotNull(blank.problem())
        assertNull(blank.copy(days = 0).problem())
        assertNull(blank.copy(distance = 0, unit = DistanceUnit.KILOMETRES).problem())
        assertNull(blank.copy(indicator = DueIndicator.DUE).problem())
        assertNull(blank.copy(indicator = DueIndicator.OVERDUE).problem())
        assertNull(blank.copy(dueMonth = "2028-02").problem())
        assertEquals(DueIndicator.UNKNOWN, blank.copy(days = -1).indicator)
        assertNotNull(blank.copy(distance = 3).problem())
        assertNotNull(blank.copy(unit = DistanceUnit.MILES, days = 0).problem())
    }

    @Test fun rejectsMalformedOrUnboundedRecords() {
        for (bad in listOf(a.copy(recordedAt = 0), a.copy(slot = 0), a.copy(slot = 4), a.copy(days = 10000),
            a.copy(days = -10000), a.copy(distance = 1000000), a.copy(distance = Int.MIN_VALUE),
            a.copy(dueMonth = "2027-00"), a.copy(dueMonth = "2027-13"), a.copy(dueMonth = "2027-2"),
            a.copy(dueMonth = "2027-02\n"), a.copy(dueMonth = "2027-02-01"))) assertNotNull(bad.problem())
    }

    @Test fun comparesLikeWithLikeAndDoesNotProjectDueDatesOrResets() {
        val b = a.copy(recordedAt = 200, distance = 0, days = -1, dueMonth = "2027-02", indicator = DueIndicator.DUE)
        assertEquals(listOf("Distance −200 mi", "Time −10 days", "Due month 2027-01 → 2027-02",
            "Status Not shown → Due"), b.comparisonTo(a))
        assertEquals(listOf("Distance +200 mi", "Time +10 days", "Due month 2027-02 → 2027-01",
            "Status Due → Not shown"), a.copy(recordedAt = 300).comparisonTo(b))
        assertTrue(b.copy(unit = DistanceUnit.KILOMETRES).comparisonTo(a).first().contains("units differ"))
        assertTrue(b.copy(days = null).comparisonTo(a)[1].contains("missing"))
        assertTrue(b.copy(dueMonth = null).comparisonTo(a)[2].contains("missing"))
        assertEquals(listOf("Distance unchanged", "Time unchanged", "Due month unchanged"),
            a.copy(recordedAt = 200).comparisonTo(a))
    }

    @Test fun incompatiblePairsDoNotProduceDeltas() {
        for (other in listOf(a.copy(slot = 2), a.copy(kind = ReminderKind.SERVICE),
            a.copy(kind = ReminderKind.INTERMEDIATE), a.copy(recordedAt = 200), a.copy(recordedAt = 300),
            a.copy(unit = null))) assertTrue(a.copy(recordedAt = 200).comparisonTo(other).isEmpty())
    }
}
