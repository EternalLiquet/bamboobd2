package io.github.eternalliquet.bamboobd2.core.storage

import io.github.eternalliquet.bamboobd2.core.offline.ReminderEntry
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A damaged, newer or over-capacity journal is read-only. Never evict earlier evidence. */
class ServiceJournalFile(private val file: File) {
    @Serializable
    private data class Journal(val version: Int, val entries: List<ReminderEntry>)

    fun list(): List<ReminderEntry>? = synchronized(lock) {
        val path = file.toPath()
        try {
            if (Files.notExists(path, NOFOLLOW_LINKS)) return emptyList()
            if (!Files.isRegularFile(path, NOFOLLOW_LINKS)) return null
            val size = Files.size(path)
            if (size !in 1L..MAX_BYTES) return null
            val bytes = ByteArray(size.toInt())
            DataInputStream(Files.newInputStream(path)).use { stream ->
                stream.readFully(bytes)
                if (stream.read() != -1) return null
            }
            val encoded = bytes.decodeToString(throwOnInvalidSequence = true)
            val journal = Json.decodeFromString(Journal.serializer(), encoded)
            val rows = journal.entries
            if (journal.version != VERSION || rows.size > MAX_ENTRIES || rows.any { it.problem() != null } ||
                rows.distinctBy { it.recordedAt }.size != rows.size) return null
            // Only this writer creates v1. Never normalize duplicate keys or malformed separators
            // into a new file, even if a decoder accepts them. Compare before changing row order.
            if (Json.encodeToString(Journal.serializer(), journal) != encoded) return null
            rows.sortedByDescending { it.recordedAt }
        } catch (_: IOException) { null }
          catch (_: IllegalArgumentException) { null }
          catch (_: SecurityException) { null }
    }

    fun add(entry: ReminderEntry): Boolean = synchronized(lock) {
        if (entry.problem() != null) return false
        val rows = list() ?: return false
        if (rows.size >= MAX_ENTRIES || rows.any { it.recordedAt == entry.recordedAt }) return false
        save(rows + entry)
    }

    fun remove(entry: ReminderEntry): Boolean = synchronized(lock) {
        val rows = list() ?: return false
        entry in rows && save(rows - entry)
    }

    private fun save(rows: List<ReminderEntry>): Boolean {
        val bytes = Json.encodeToString(Journal.serializer(), Journal(VERSION, rows)).encodeToByteArray()
        val parent = file.parentFile ?: return false
        if (bytes.size > MAX_BYTES) return false
        return try {
            val temp = File.createTempFile("reminders-", ".tmp", parent)
            try {
                FileOutputStream(temp).use { out -> out.write(bytes); out.fd.sync() }
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                true
            } finally {
                temp.delete()
            }
        } catch (_: IOException) { false }
          catch (_: SecurityException) { false }
    }

    companion object {
        const val MAX_ENTRIES = 200
        private const val MAX_BYTES = 131072L
        private const val VERSION = 1
        private val lock = Any()
    }
}
