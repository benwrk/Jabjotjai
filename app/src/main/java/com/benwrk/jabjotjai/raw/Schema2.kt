package com.benwrk.jabjotjai.raw

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Reads schema 2.x into the current model (decision `0006`). Schema 3.0 renamed the `gap` record to
 * `dropout` and the `end` record's `open_gaps` to `open_dropouts`, their fields as they were, and added
 * the header's `build` and `time_zone` (decision `0079`); nothing else that 2.x has differs, so a 2.x
 * record is renamed and then read as a 3.0 one is ([RawDecoders.forSchema], [Schema3]). A `gap` is
 * read as [RawLine.Retired] before it is renamed, as 3.0's `dropout` is (decision `0127`). A 2.x file
 * keeps its schema on disk and in its header.
 */
internal object Schema2 {

    /** The record types of every 2.x minor. */
    val TYPES: Set<String> = setOf("header", "event", "ecg", "acc", "hr", GAP, "end")

    /**
     * A 2.x record, but for a `gap`, as 3.0 has it. A 2.x header has no `build` or `time_zone`: a field
     * of either name in one is a field 2.x did not have, skipped as any other it did not know, rather
     * than read as 3.0's.
     */
    fun upgrade(record: JsonObject): JsonObject = when ((record["type"] as? JsonPrimitive)?.content) {
        "end" -> record.renamed(mapOf(OPEN_GAPS to OPEN_DROPOUTS))
        "header" -> JsonObject(record - HEADER_FIELDS_ADDED)
        else -> record
    }

    /** The header's fields schema 3.0 added. */
    private val HEADER_FIELDS_ADDED = setOf("build", "time_zone")

    /** The 2.x name of 3.0's `dropout` record. */
    const val GAP = "gap"

    /** The 2.x name of the `end` record's `open_dropouts`. */
    private const val OPEN_GAPS = "open_gaps"

    private const val OPEN_DROPOUTS = "open_dropouts"
}

/**
 * The same object with the keys in [names] renamed, in the order it had them. A key that already has
 * one of the new names, and is not renamed itself, is one the older schema did not have, so it is
 * left out as any field the older schema did not know would be skipped, rather than read as the
 * field renamed into its place.
 */
internal fun JsonObject.renamed(names: Map<String, String>): JsonObject = buildJsonObject {
    for ((key, value) in this@renamed) {
        if (key in names.values && key !in names) continue
        put(names[key] ?: key, value)
    }
}
