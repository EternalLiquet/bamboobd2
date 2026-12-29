package io.github.eternalliquet.bamboobd2.app.saved

import io.github.eternalliquet.bamboobd2.core.offline.ReminderEntry
import io.github.eternalliquet.bamboobd2.core.storage.ServiceJournalFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class ServiceJournalStore(file: File) {
    private val journal = ServiceJournalFile(file)
    suspend fun list() = withContext(Dispatchers.IO) { journal.list() }
    suspend fun add(entry: ReminderEntry) = withContext(Dispatchers.IO) { journal.add(entry) }
    suspend fun remove(entry: ReminderEntry) = withContext(Dispatchers.IO) { journal.remove(entry) }

    companion object {
        const val MAX_ENTRIES = ServiceJournalFile.MAX_ENTRIES
    }
}
