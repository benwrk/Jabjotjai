package com.benwrk.jabjotjai.raw

import java.io.File

/** The names of the files in a raw directory (`docs/raw-format.md`, "Where files live"). */
object RawFiles {

    /** A raw file is `<segment>.jsonl`, one segment of a recording. */
    const val SUFFIX = ".jsonl"

    /**
     * Whether [file] is named as a raw file, `<segment>.jsonl`. A segment's id holds no dot, so a file
     * beside a segment and named after it, `<segment>.<kind>.<ext>` as its ending note is, is never
     * taken for a segment of its own, even where it too ends in `.jsonl`.
     */
    fun isRawFile(file: File): Boolean = file.name.endsWith(SUFFIX) && '.' !in file.name.removeSuffix(SUFFIX)

    /** The ending note beside [rawFile], `<segment>.ending.json`, written for a segment the app did not end. */
    fun endingNote(rawFile: File): File = File(rawFile.parentFile, rawFile.name.removeSuffix(SUFFIX) + ".ending.json")

    /**
     * Why the app ended the segment of [rawFile], where its `end` record could not be written,
     * `<segment>.unwritten-end.json` beside it (schema 4.1).
     */
    fun unwrittenEnd(rawFile: File): File = File(rawFile.parentFile, rawFile.name.removeSuffix(SUFFIX) + ".unwritten-end.json")
}
