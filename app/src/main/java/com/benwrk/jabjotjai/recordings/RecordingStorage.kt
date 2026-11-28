package com.benwrk.jabjotjai.recordings

import android.content.Context
import java.io.File

/**
 * Where the app keeps recordings, in its private storage: raw files in `files/raw/`
 * (`docs/raw-format.md`, "Where files live"), and deleted recordings in `files/trash/` (decision
 * `0020`), which neither a backup nor a phone-to-phone transfer takes (decision `0019`).
 */
object RecordingStorage {
    private const val RAW_DIRECTORY = "raw"
    private const val TRASH_DIRECTORY = "trash"

    fun rawDirectory(context: Context): File = File(context.filesDir, RAW_DIRECTORY)

    fun trash(context: Context): RecordingTrash = RecordingTrash(rawDirectory(context), File(context.filesDir, TRASH_DIRECTORY))
}
