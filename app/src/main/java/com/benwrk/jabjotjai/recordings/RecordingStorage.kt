package com.benwrk.jabjotjai.recordings

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.io.IOException

/**
 * Where the app keeps recordings, in its private storage: raw files in `files/raw/`
 * (`docs/raw-format.md`, "Where files live"), and deleted recordings in the bin, `files/bin/`
 * (decisions `0020`, `0022`), which neither a backup nor a device-to-device transfer takes (decision
 * `0019`); and in its cache, `cache/dropouts/`, what each segment lost to dropouts, which can be
 * worked out again from the raw files.
 */
object RecordingStorage {
    private const val RAW_DIRECTORY = "raw"
    private const val BIN_DIRECTORY = "bin"
    private const val DROPOUTS_DIRECTORY = "dropouts"

    /**
     * The one thread, of those for reading and writing files, that reads the list of recordings and moves
     * them, to the bin and back, for Main and for the capture service alike, one thing at a time, so that
     * a list is never read while a recording is half moved.
     */
    val moves: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    fun rawDirectory(context: Context): File = File(context.filesDir, RAW_DIRECTORY)

    fun binDirectory(context: Context): File = File(context.filesDir, BIN_DIRECTORY)

    fun bin(context: Context): RecordingBin = RecordingBin(
        rawDirectory(context),
        binDirectory(context),
        dropoutCounts(context),
        endedByApp = { UnwrittenEnds.held(context) },
        binned = { segments -> StartUpCounts.forget(context, segments) },
    )

    /** What each segment lost to dropouts, kept in the app's cache once counted (see [DropoutCounts]). */
    fun dropoutCounts(context: Context): DropoutCounts = DropoutCounts(File(context.cacheDir, DROPOUTS_DIRECTORY))
}

/**
 * The files in [directory] that [accept] takes, or none if [directory] does not exist, as before the
 * first recording. `File.listFiles` returns null "if this abstract pathname does not denote a
 * directory, or if an I/O error occurs" (SDK 37 source, `java/io/File.java`, read 2026-12-05), so a
 * directory that is there but cannot be listed throws here rather than reading as empty: nothing
 * that moves or deletes recordings may take a failed listing for a folder with nothing in it.
 *
 * @throws IOException if [directory] exists but cannot be listed
 */
internal fun filesIn(directory: File, accept: (File) -> Boolean = { true }): List<File> =
    directory.listFiles { file -> accept(file) }?.toList()
        ?: if (directory.exists()) throw IOException("cannot list the files in $directory") else emptyList()
