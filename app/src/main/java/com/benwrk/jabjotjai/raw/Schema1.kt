package com.benwrk.jabjotjai.raw

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Reads schema 1.x into the current model (decision `0006`). Schema 2.0 renamed the header's
 * `session` to `segment` and `phone` to `device`, the `device_info` event to `sensor_info`, and the
 * ending note's `session` to `segment` (decision `0022`); nothing else differs, so a 1.x record is
 * renamed and then read as 2.0. A 1.x file keeps its schema on disk and in its header.
 */
internal object Schema1 {

    /** Decodes one line of a 1.x file. */
    fun decode(line: String): RawLine = RawCodec.decode(line, ::upgrade)

    /** A 1.x record as 2.0 has it. */
    fun upgrade(record: JsonObject): JsonObject = when ((record["type"] as? JsonPrimitive)?.content) {
        "header" -> record.renamed(mapOf("session" to "segment", "phone" to "device"))
        "event" -> if ((record["event"] as? JsonPrimitive)?.content == DEVICE_INFO) {
            JsonObject(record + ("event" to JsonPrimitive(RawEvents.SENSOR_INFO)))
        } else {
            record
        }

        else -> record
    }

    /** A 1.x ending note as 2.0 has it. */
    fun upgradeEnding(note: JsonObject): JsonObject = note.renamed(mapOf("session" to "segment"))

    /** The 1.x name of [RawEvents.SENSOR_INFO]. */
    private const val DEVICE_INFO = "device_info"

    /** The same object with the keys in [names] renamed, in the order it had them. */
    private fun JsonObject.renamed(names: Map<String, String>): JsonObject = buildJsonObject {
        for ((key, value) in this@renamed) put(names[key] ?: key, value)
    }
}
