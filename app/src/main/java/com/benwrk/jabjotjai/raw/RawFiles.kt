package com.benwrk.jabjotjai.raw

import java.io.File

/** The names of the files in a raw directory (`docs/raw-format.md`, "Where files live"). */
object RawFiles {

    /** A raw file is `<session>.jsonl`. */
    const val SUFFIX = ".jsonl"

    /** The ending note beside [rawFile], `<session>.ending.json`, written for a capture the app did not end. */
    fun endingNote(rawFile: File): File = File(rawFile.parentFile, rawFile.name.removeSuffix(SUFFIX) + ".ending.json")
}
