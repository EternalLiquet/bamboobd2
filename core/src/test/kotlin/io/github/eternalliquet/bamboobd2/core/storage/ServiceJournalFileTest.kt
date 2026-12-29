package io.github.eternalliquet.bamboobd2.core.storage

import io.github.eternalliquet.bamboobd2.core.offline.ReminderEntry
import io.github.eternalliquet.bamboobd2.core.offline.ReminderKind
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ServiceJournalFileTest {
    @get:Rule val temp = TemporaryFolder()
    private val a = ReminderEntry(1, 3, ReminderKind.OIL, days = 0)

    @Test fun stableOrderAndRemovalWithNoImplicitReplacement() {
        val file = temp.root.resolve("service.json")
        val store = ServiceJournalFile(file)
        assertEquals(emptyList<ReminderEntry>(), store.list())
        val b = a.copy(recordedAt = 2, kind = ReminderKind.SERVICE)
        assertTrue(store.add(b))
        assertTrue(store.add(a))
        assertFalse(store.add(a.copy(days = 5)))
        assertFalse(store.add(b.copy(recordedAt = 3, days = null)))
        val reopened = ServiceJournalFile(file)
        assertEquals(listOf(b, a), reopened.list())
        assertFalse(reopened.remove(a.copy(days = 5)))
        assertTrue(reopened.remove(a))
        assertEquals(listOf(b), store.list())
        assertFalse(store.remove(a))
        assertTrue(store.remove(b))
        assertEquals(emptyList<ReminderEntry>(), reopened.list())
    }

    @Test fun noMutationWhenExistingJournalIsDamagedOrFromAnUnknownVersion() {
        val file = temp.root.resolve("service.json")
        val store = ServiceJournalFile(file)
        assertTrue(store.add(a))
        val json = file.readText()
        for (bad in listOf("", "invalid", "x".repeat(131073), json.replace("\"version\":1", "\"version\":2"),
            json.replaceFirst(",", " "),
            json.replace("\"days\":0", "\"days\":4,\"days\":0"),
            json.replace("\"slot\":3", "\"slot\":0"))) {
            file.writeText(bad)
            assertNull(store.list())
            assertFalse(store.add(a.copy(recordedAt = 8)))
            assertFalse(store.remove(a))
            assertEquals(bad, file.readText())
        }
    }

    @Test fun fullJournalRetainsOldestEntry() {
        val file = temp.root.resolve("service.json")
        val store = ServiceJournalFile(file)
        assertTrue(store.add(a))
        val json = file.readText()
        val entry = json.substringAfter("[").substringBeforeLast("]")
        val all = (1..ServiceJournalFile.MAX_ENTRIES).joinToString(",") { entry.replace("\"recordedAt\":1", "\"recordedAt\":$it") }
        file.writeText(json.replace(entry, all))
        val original = file.readText()
        assertEquals(ServiceJournalFile.MAX_ENTRIES, store.list()?.size)
        assertFalse(store.add(a.copy(recordedAt = 999)))
        assertEquals(original, file.readText())
        assertTrue(store.remove(a))
        assertTrue(store.add(a.copy(recordedAt = 999)))
    }
}
