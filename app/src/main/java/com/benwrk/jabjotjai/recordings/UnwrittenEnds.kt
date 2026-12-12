package com.benwrk.jabjotjai.recordings

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.UnwrittenEnd
import java.io.File
import java.io.IOException

/**
 * Why the app ended each segment whose `end` record it could not write, as on a full device (decision
 * `0081`): written beside the segment as `<segment>.unwritten-end.json` (`docs/raw-format.md`, "Schema
 * 4.1", decision `0140`), so that it goes wherever the segment's files go and a reader of the files alone
 * finds it. Where even that cannot be written, it is held in the app's preferences, by the segment's id,
 * as every such reason was until decision `0140`, and [moveHeld] writes it beside the segment once it
 * can.
 */
object UnwrittenEnds {
    private const val PREFERENCES_FILE = "unwritten_ends"
    private const val TAG = "UnwrittenEnds"

    /**
     * The app ended [file]'s segment for [reason] at [ended], other than Stop, and its `end` record could
     * not be written: written beside it, or held where that fails too. [log] hears of each failure.
     */
    fun save(
        context: Context,
        file: File,
        reason: String,
        ended: Stamp?,
        nowWallMs: Long = System.currentTimeMillis(),
        log: (String, Exception?) -> Unit = { message, e -> Log.w(TAG, message, e) },
    ) {
        val note = UnwrittenEnd(segment = file.name.removeSuffix(RawFiles.SUFFIX), reason = reason, ended = ended, notedWallMs = nowWallMs)
        if (write(file, note, log)) return
        // Written at once: the process may be ended next. On a device too full for this too, the row
        // says what the files say, as before.
        val held = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).edit().putString(note.segment, RawCodec.encode(note)).commit()
        if (!held) log("could not keep why ${note.segment} ended", null)
    }

    /**
     * Writes every reason held into the file beside its segment, in [rawDirectory] or in a recording in
     * [binDirectory], and forgets each once written, or once its segment is nowhere, deleted permanently.
     * One whose file cannot be written yet stays held for the next time. Called as the app starts, before
     * the recordings are listed, on the one thread that moves recordings ([RecordingStorage.moves]), so a
     * segment on its way to the bin or back is never taken for one gone.
     */
    fun moveHeld(
        context: Context,
        rawDirectory: File,
        binDirectory: File,
        nowWallMs: Long = System.currentTimeMillis(),
        log: (String, Exception?) -> Unit = { message, e -> Log.w(TAG, message, e) },
    ) {
        val preferences = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE)
        val held = preferences.all.mapNotNull { (segment, value) -> (value as? String)?.let { noteOf(segment, it, nowWallMs) } }
        if (held.isEmpty()) return
        val places = try {
            listOf(rawDirectory) + filesIn(binDirectory) { it.isDirectory }
        } catch (e: IOException) {
            // Where a segment is cannot be told, so none is taken for gone: tried again next time.
            log("cannot list the bin to move the reasons held", e)
            return
        }
        for (note in held) {
            val file = places.map { File(it, note.segment + RawFiles.SUFFIX) }.firstOrNull { it.isFile }
            if (file == null || write(file, note, log)) preferences.edit(commit = true) { remove(note.segment) }
        }
    }

    /** Every reason still held, by segment id, for a reader to take where a segment has no file of it yet. */
    fun held(context: Context): Map<String, String> = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).all
        .mapNotNull { (segment, value) -> (value as? String)?.let { noteOf(segment, it, 0L)?.reason }?.let { segment to it } }
        .toMap()

    /**
     * Writes [note] beside [rawFile] unless a file is there already, which is never written over; true
     * once one is there. A part written by a write that failed is deleted: it could only be read as
     * damaged.
     */
    private fun write(rawFile: File, note: UnwrittenEnd, log: (String, Exception?) -> Unit): Boolean {
        val target = RawFiles.unwrittenEnd(rawFile)
        if (target.isFile) return true
        return try {
            target.writeText(RawCodec.encode(note) + "\n")
            true
        } catch (e: IOException) {
            log("could not write ${target.name}", e)
            target.delete()
            false
        }
    }

    /**
     * The note held for [segment] as [value], written as at [nowWallMs]: the note itself, or, kept by app
     * 0.13.0 or earlier, the reason alone, with no time of the end. Null if it is neither.
     */
    private fun noteOf(segment: String, value: String, nowWallMs: Long): UnwrittenEnd? = if (value.startsWith("{")) {
        RawCodec.decodeUnwrittenEnd(value)?.copy(notedWallMs = nowWallMs)
    } else {
        UnwrittenEnd(segment = segment, reason = value, notedWallMs = nowWallMs)
    }
}
