package com.benwrk.jabjotjai.raw

import java.io.File

/** The names of the files in a raw directory (`docs/raw-format.md`, "Where files live"). */
object RawFiles {

    /** A raw file is `<segment>.jsonl`, one segment of a recording. */
    const val SUFFIX = ".jsonl"

    /** The ending note beside [rawFile], `<segment>.ending.json`, written for a segment the app did not end. */
    fun endingNote(rawFile: File): File = File(rawFile.parentFile, rawFile.name.removeSuffix(SUFFIX) + ".ending.json")
}
