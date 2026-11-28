package com.benwrk.jabjotjai.recordings

import android.content.Context
import java.io.File

/**
 * Where the app keeps recordings, in its private storage: raw files in `files/raw/`
 * (`docs/raw-format.md`, "Where files live"), and deleted recordings in the bin, `files/bin/`
 * (decisions `0020`, `0022`), which neither a backup nor a device-to-device transfer takes (decision
 * `0019`).
 */
object RecordingStorage {
    private const val RAW_DIRECTORY = "raw"
    private const val BIN_DIRECTORY = "bin"

    fun rawDirectory(context: Context): File = File(context.filesDir, RAW_DIRECTORY)

    fun bin(context: Context): RecordingBin = RecordingBin(rawDirectory(context), File(context.filesDir, BIN_DIRECTORY))
}
