package com.benwrk.jabjotjai.raw

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reads schema 3.x into the current model (decision `0006`). Schema 4.0 has no `dropout` record and no
 * `end` record's `open_dropouts`: every dropout is found from the file's events and frames
 * ([DropoutTracker], decision `0127`), which say what those held. Nothing else differs, so a 3.x
 * `dropout` is read as [RawLine.Retired], and an `end` without its `open_dropouts`. A 3.x file keeps its
 * schema on disk and in its header, and its records as they were written.
 */
internal object Schema3 {

    /** The record types of every 3.x minor. */
    val TYPES: Set<String> = setOf("header", "event", "ecg", "acc", "hr", DROPOUT, "end")

    /** A 3.x record, but for a `dropout`, as 4.0 has it. */
    fun upgrade(record: JsonObject): JsonObject = when ((record["type"] as? JsonPrimitive)?.content) {
        "end" -> JsonObject(record - OPEN_DROPOUTS)
        else -> record
    }

    /** The record type schema 4.0 no longer has. */
    const val DROPOUT = "dropout"

    /** The `end` record's field schema 4.0 no longer has. */
    private const val OPEN_DROPOUTS = "open_dropouts"
}
