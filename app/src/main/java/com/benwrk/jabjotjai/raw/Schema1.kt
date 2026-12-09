package com.benwrk.jabjotjai.raw

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reads schema 1.x into the current model (decision `0006`). Schema 2.0 renamed the header's
 * `session` to `segment` and `phone` to `device`, the `device_info` event to `sensor_info`, and the
 * ending note's `session` to `segment` (decision `0022`); nothing else differs, so a 1.x record is
 * renamed into 2.x and then upgraded as a 2.x record is ([Schema2], [RawDecoders.forSchema]). A 1.x
 * file keeps its schema on disk and in its header.
 */
internal object Schema1 {

    /** The record types of every 1.x minor: the same as 2.x's. */
    val TYPES: Set<String> = Schema2.TYPES

    /** A 1.x record as 2.x has it. */
    fun upgrade(record: JsonObject): JsonObject = when ((record["type"] as? JsonPrimitive)?.content) {
        "header" -> record.renamed(mapOf("session" to "segment", "phone" to "device"))
        "event" -> if ((record["event"] as? JsonPrimitive)?.content == DEVICE_INFO) {
            JsonObject(record + ("event" to JsonPrimitive(RawEvents.SENSOR_INFO)))
        } else {
            record
        }

        else -> record
    }

    /** A 1.x ending note as 2.0 has it, which schema 3.0 left as it was. */
    fun upgradeEnding(note: JsonObject): JsonObject = note.renamed(mapOf("session" to "segment"))

    /** The 1.x name of [RawEvents.SENSOR_INFO]. */
    private const val DEVICE_INFO = "device_info"
}
