package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.RawFiles
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.time.Duration.Companion.days

/**
 * When a recording went to the bin, written beside its files there as `deleted.json`. Not a raw
 * file: it describes the bin, which the app alone reads.
 *
 * @param recording the recording's id, its first segment's
 */
@Serializable
internal data class DeletedNote(
    val type: String = TYPE,
    val recording: String,
    @SerialName("deleted_wall_ms") val deletedWallMs: Long,
) {
    companion object {
        const val TYPE = "deleted"
    }
}

/**
 * A recording in the bin: the files in [directory], read as [RecordingIndex] reads the raw
 * directory, and when it went there on the device's wall clock.
 */
data class DeletedRecording(val directory: File, val deletedWallMs: Long, val contents: RecordingList) {
    /** The recording's id, its first segment's, which names its directory. */
    val id: String get() = directory.name
}

/**
 * Deleting recordings into a bin that keeps them for [keepMs] (decisions `0020`, `0022`). A
 * recording goes to `<bin>/<id>/` whole, every file of each of its segments moved there unchanged,
 * so its bytes and checksums stay as they were; restoring moves them back. Deleting it permanently
 * deletes what [dropoutCounts] keeps of its segments too. [endedByApp] gives why the app ended each
 * segment whose `end` record it could not write (see [RecordingIndex.read]). [binned] is told the
 * segments of each recording moved to the bin whole.
 */
class RecordingBin(
    private val rawDirectory: File,
    private val binDirectory: File,
    private val dropoutCounts: DropoutCounts,
    private val keepMs: Long = KEEP.inWholeMilliseconds,
    private val endedByApp: () -> Map<String, String> = { emptyMap() },
    private val binned: (segments: List<String>) -> Unit = {},
    private val nowWallMs: () -> Long = System::currentTimeMillis,
) {

    /**
     * Moves every file of [recording] to the bin, oldest segment first, so that a move cut short
     * leaves the rest listed as a recording whose beginning is missing, and restoring joins them
     * again. It counts as deleted at [deletedWallMs]: now, or for the Undo of a restore, when it
     * first went to the bin, so its 30 days run on as before. Moved in beside segments of its own already
     * in the bin, as a delete cut short leaves them, the whole recording counts from the later of the two
     * times, so that no segment is deleted permanently sooner than [keepMs] after it went there.
     *
     * @throws IOException if a directory cannot be listed, or a file cannot be moved; those already
     *   moved stay in the bin
     */
    fun delete(recording: Recording, deletedWallMs: Long = nowWallMs()): DeletedRecording {
        val directory = directoryFor(recording)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("cannot make $directory")
        val note = File(directory, NOTE)
        val earlier = readNote(note)
        if (earlier == null || earlier.deletedWallMs < deletedWallMs) {
            // Named by the recording's first segment, which is the earlier note's where there is one.
            val written = DeletedNote(recording = earlier?.recording ?: recording.id, deletedWallMs = deletedWallMs)
            note.writeText(json.encodeToString(DeletedNote.serializer(), written) + "\n")
        }
        val segments = recording.segments.map { it.id }
        for (segment in segments) {
            for (file in filesOf(rawDirectory, segment)) move(file, File(directory, file.name))
        }
        binned(segments)
        return read(directory)
    }

    /** What the bin holds, the most recently deleted first. @throws IOException if the bin cannot be listed */
    fun list(): List<DeletedRecording> =
        filesIn(binDirectory) { it.isDirectory }.map(::read).sortedByDescending { it.deletedWallMs }

    /** When [deleted] is deleted permanently: [keepMs] after it went to the bin. */
    fun keptUntilWallMs(deleted: DeletedRecording): Long = deleted.deletedWallMs + keepMs

    /**
     * Moves [deleted]'s files back where they were. Nothing is written over: if any of them is
     * already in the raw directory, nothing is moved. Afterwards the directory is listed again, and
     * only if nothing but its note is left are the note and then the directory deleted. A file the
     * listing missed stays in the bin rather than being deleted with the directory, and keeps the
     * note, so its 30 days run on from when the recording went to the bin, not from the directory's
     * own time, which stands in for a directory without its note (see [read]).
     *
     * @throws IOException if its directory cannot be listed, a file is already there or cannot be
     *   moved back, or anything is left in the bin
     */
    fun restore(deleted: DeletedRecording) {
        val directory = deleted.directory
        val files = filesIn(directory) { it.isFile && it.name != NOTE }.sortedBy { it.name }
        files.map { File(rawDirectory, it.name) }.firstOrNull { it.exists() }?.let { throw IOException("${it.name} is already among the recordings") }
        if (!rawDirectory.isDirectory && !rawDirectory.mkdirs()) throw IOException("cannot make $rawDirectory")
        for (file in files) move(file, File(rawDirectory, file.name))
        filesIn(directory) { it.name != NOTE }.takeIf { it.isNotEmpty() }?.let { left ->
            throw IOException("${left.joinToString { it.name }} still in $directory after the recording was restored, so it was kept")
        }
        val note = File(directory, NOTE)
        if (note.exists() && !note.delete()) throw IOException("cannot delete $note")
        if (directory.exists() && !directory.delete()) throw IOException("$directory still holds files after the recording was restored, so it was kept")
    }

    /** Deletes [deleted] permanently. @throws IOException if a file cannot be deleted */
    fun deletePermanently(deleted: DeletedRecording) = deleteDirectory(deleted.directory)

    /** Deletes permanently every recording that went to the bin [keepMs] or more ago; returns how many. */
    fun purge(): Int {
        val now = nowWallMs()
        // Never by a time that could not be read: without its note, a directory's time stands in,
        // and `File.lastModified` gives 0 "if an I/O error occurs" (SDK 37 source, read 2026-12-01),
        // which would count as 56 years in the bin.
        val expired = list().filter { it.deletedWallMs > 0 && keptUntilWallMs(it) <= now }
        expired.forEach(::deletePermanently)
        return expired.size
    }

    /**
     * Where [recording] goes: with the segments it continues, if a delete cut short left those in
     * the bin, so the recording is whole there again; otherwise a directory of its own.
     */
    private fun directoryFor(recording: Recording): File {
        val continues = recording.segments.first().header.continues
        val withItsBeginning = continues?.let { segment ->
            filesIn(binDirectory) { it.isDirectory }.firstOrNull { File(it, segment + RawFiles.SUFFIX).isFile }
        }
        return withItsBeginning ?: File(binDirectory, recording.id)
    }

    private fun read(directory: File): DeletedRecording {
        // Without a readable note, which a delete cut short before writing it could leave, the
        // directory's own time stands in.
        val deletedWallMs = readNote(File(directory, NOTE))?.deletedWallMs ?: directory.lastModified()
        return DeletedRecording(directory, deletedWallMs, RecordingIndex.read(directory, endedByApp()))
    }

    /** What [note] says, or null if it is not there or cannot be read. A SerializationException is an IllegalArgumentException. */
    private fun readNote(note: File): DeletedNote? = try {
        if (note.isFile) json.decodeFromString(DeletedNote.serializer(), note.readText().trim()) else null
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun move(from: File, to: File) {
        if (to.exists()) throw IOException("${to.name} is already in ${to.parentFile}")
        // Within one file system a move is a rename: the file's bytes are not copied or rewritten.
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    /**
     * Deletes [directory] and every file in it, and each segment's kept count with its raw file, which
     * would otherwise stay in the app's cache with nothing to count.
     */
    private fun deleteDirectory(directory: File) {
        for (file in filesIn(directory)) {
            if (!file.delete()) throw IOException("cannot delete $file")
            if (RawFiles.isRawFile(file)) dropoutCounts.forget(file)
        }
        if (directory.exists() && !directory.delete()) throw IOException("cannot delete $directory")
    }

    companion object {
        /** How long a deleted recording is kept (decision `0020`). */
        val KEEP = 30.days

        const val NOTE = "deleted.json"

        private val json = Json { encodeDefaults = true }

        /**
         * The files of [segment] in [directory]: its raw file and anything beside it named after
         * it, such as its ending note.
         *
         * @throws IOException if [directory] exists but cannot be listed
         */
        fun filesOf(directory: File, segment: String): List<File> =
            filesIn(directory) { it.isFile && it.name.startsWith("$segment.") }.sortedBy { it.name }
    }
}
