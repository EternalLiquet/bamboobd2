package io.github.eternalliquet.bamboobd2.app.saved

import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationHistory
import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationReview
import java.io.DataInputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val attemptName = Regex("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.json")
private const val MAX_REPORT_BYTES = 2_000_000L
private const val MAX_DIRECTORY_ENTRIES = 4096
private const val MAX_ATTEMPTS = 50

/** The index holds only private file handles and timestamps. Never scan the latest-report copy. */
internal class IdentificationArchive(private val directory: File) {
    class Listing(val entries: List<Attempt>, val limited: Boolean)

    class Attempt(private val path: Path, val savedAt: Long) {
        suspend fun inspect(): IdentificationReview? = withContext(Dispatchers.IO) {
            try {
                if (!Files.isDirectory(path.parent, NOFOLLOW_LINKS) || !Files.isRegularFile(path, NOFOLLOW_LINKS)) {
                    return@withContext null
                }
                val size = Files.size(path)
                if (size !in 1..MAX_REPORT_BYTES) return@withContext null
                // Only read the checked length, even if the file changes while we open it.
                val bytes = ByteArray(size.toInt())
                DataInputStream(Files.newInputStream(path)).use { stream ->
                    stream.readFully(bytes)
                    if (stream.read() != -1) return@withContext null
                }
                IdentificationHistory.analyze(bytes.decodeToString(throwOnInvalidSequence = true))
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun list(): Listing? = withContext(Dispatchers.IO) {
        try {
            val folder = directory.toPath()
            if (Files.notExists(folder, NOFOLLOW_LINKS)) return@withContext Listing(emptyList(), false)
            if (!Files.isDirectory(folder, NOFOLLOW_LINKS)) return@withContext null
            val attempts = mutableListOf<Attempt>()
            var limited = false
            Files.newDirectoryStream(folder).use { paths ->
                for ((index, path) in paths.withIndex()) {
                    if (index >= MAX_DIRECTORY_ENTRIES) {
                        limited = true
                        break
                    }
                    if (attemptName.matches(path.fileName.toString()) && Files.isRegularFile(path, NOFOLLOW_LINKS)) {
                        attempts += Attempt(path, path.toFile().lastModified())
                    }
                }
            }
            Listing(attempts.sortedByDescending { it.savedAt }.take(MAX_ATTEMPTS), limited || attempts.size > MAX_ATTEMPTS)
        } catch (_: Exception) {
            null
        }
    }
}
