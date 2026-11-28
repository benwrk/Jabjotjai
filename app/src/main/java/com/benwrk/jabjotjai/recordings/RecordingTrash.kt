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
 * When a recording went to the trash, written beside its files there as `trashed.json`. Not a
 * raw file: it describes the trash, which the app alone reads.
 */
@Serializable
internal data class TrashNote(
    val type: String = TYPE,
    val session: String,
    @SerialName("trashed_wall_ms") val trashedWallMs: Long,
) {
    companion object {
        const val TYPE = "trashed"
    }
}

/**
 * A recording in the trash: the files in [directory], read as [RecordingIndex] reads the raw
 * directory, and when it went there on the phone's wall clock.
 */
data class TrashedRecording(val directory: File, val trashedWallMs: Long, val contents: RecordingList) {
    /** The session of the recording's first file, which names its directory. */
    val session: String get() = directory.name
}

/**
 * Deleting recordings through a trash that keeps them for [keepMs] (decision `0020`). A recording
 * goes to `<trash>/<session>/` whole, every file of each of its sessions moved there unchanged, so
 * its bytes and checksums stay as they were; restoring moves them back.
 */
class RecordingTrash(
    private val rawDirectory: File,
    private val trashDirectory: File,
    private val keepMs: Long = KEEP.inWholeMilliseconds,
    private val nowWallMs: () -> Long = System::currentTimeMillis,
) {

    /**
     * Moves every file of [recording] to the trash, oldest first, so that a move cut short leaves
     * the rest listed as a recording whose start is missing, and restoring joins them again.
     *
     * @throws IOException if a file cannot be moved; those already moved stay in the trash
     */
    fun trash(recording: Recording): TrashedRecording {
        val directory = directoryFor(recording)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("cannot make $directory")
        val note = File(directory, NOTE)
        // A recording deleted again after a delete was cut short keeps the time it first went.
        if (!note.isFile) note.writeText(json.encodeToString(TrashNote.serializer(), TrashNote(session = recording.session, trashedWallMs = nowWallMs())) + "\n")
        for (session in recording.files.map { it.session }) {
            for (file in filesOf(rawDirectory, session)) move(file, File(directory, file.name))
        }
        return read(directory)
    }

    /** What the trash holds, the most recently deleted first. */
    fun list(): List<TrashedRecording> =
        trashDirectory.listFiles { file -> file.isDirectory }.orEmpty().map(::read).sortedByDescending { it.trashedWallMs }

    /** When [trashed] is deleted for good: [keepMs] after it went to the trash. */
    fun goesForGoodAtWallMs(trashed: TrashedRecording): Long = trashed.trashedWallMs + keepMs

    /**
     * Moves [trashed]'s files back where they were. Nothing is written over: if any of them is
     * already in the raw directory, nothing is moved.
     *
     * @throws IOException if a file is already there or cannot be moved back
     */
    fun restore(trashed: TrashedRecording) {
        val files = trashed.directory.listFiles { file -> file.isFile && file.name != NOTE }.orEmpty().sortedBy { it.name }
        files.map { File(rawDirectory, it.name) }.firstOrNull { it.exists() }?.let { throw IOException("${it.name} is already among the recordings") }
        if (!rawDirectory.isDirectory && !rawDirectory.mkdirs()) throw IOException("cannot make $rawDirectory")
        for (file in files) move(file, File(rawDirectory, file.name))
        deleteDirectory(trashed.directory)
    }

    /** Deletes [trashed] for good. @throws IOException if a file cannot be deleted */
    fun deleteForGood(trashed: TrashedRecording) = deleteDirectory(trashed.directory)

    /** Deletes for good every recording that went to the trash [keepMs] or more ago; returns how many. */
    fun purge(): Int {
        val now = nowWallMs()
        val expired = list().filter { goesForGoodAtWallMs(it) <= now }
        expired.forEach(::deleteForGood)
        return expired.size
    }

    /**
     * Where [recording] goes: with the files it continues, if a delete cut short left those in the
     * trash, so the recording is whole there again; otherwise a directory of its own.
     */
    private fun directoryFor(recording: Recording): File {
        val continues = recording.files.first().header.continues
        val withItsStart = continues?.let { session ->
            trashDirectory.listFiles { file -> file.isDirectory }.orEmpty().firstOrNull { File(it, session + RawFiles.SUFFIX).isFile }
        }
        return withItsStart ?: File(trashDirectory, recording.session)
    }

    private fun read(directory: File): TrashedRecording {
        val note = File(directory, NOTE)
        // Without a readable note, which a delete cut short before writing it could leave, the
        // directory's own time stands in. A SerializationException is an IllegalArgumentException.
        val trashedWallMs = try {
            json.decodeFromString(TrashNote.serializer(), note.readText().trim()).trashedWallMs
        } catch (e: IOException) {
            directory.lastModified()
        } catch (e: IllegalArgumentException) {
            directory.lastModified()
        }
        return TrashedRecording(directory, trashedWallMs, RecordingIndex.read(directory))
    }

    private fun move(from: File, to: File) {
        if (to.exists()) throw IOException("${to.name} is already in ${to.parentFile}")
        // Within one file system a move is a rename: the file's bytes are not copied or rewritten.
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    private fun deleteDirectory(directory: File) {
        for (file in directory.listFiles().orEmpty()) {
            if (!file.delete()) throw IOException("cannot delete $file")
        }
        if (directory.exists() && !directory.delete()) throw IOException("cannot delete $directory")
    }

    companion object {
        /** How long a deleted recording is kept (decision `0020`). */
        val KEEP = 30.days

        const val NOTE = "trashed.json"

        private val json = Json { encodeDefaults = true }

        /** The files of [session] in [directory]: its raw file and anything beside it named after it, such as its ending note. */
        fun filesOf(directory: File, session: String): List<File> =
            directory.listFiles { file -> file.isFile && file.name.startsWith("$session.") }.orEmpty().sortedBy { it.name }
    }
}
