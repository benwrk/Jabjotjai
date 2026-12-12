package com.benwrk.jabjotjai.raw

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What one line of a raw file turned out to be. A line is reported, never silently dropped. */
sealed interface RawLine {
    data class Record(val record: RawRecord) : RawLine

    /** Valid JSON whose `type` this build does not know, as a newer schema minor may write. */
    data class Unknown(val type: String) : RawLine

    /**
     * A record of a type the line's own schema had and the current one has not, whose meaning readers
     * now find from the file's other lines, so that none reads it: the `dropout` record of schema 3.0,
     * `gap` before it, whose dropouts [DropoutTracker] finds from the events and frames (decision
     * `0127`). Passed over, as a type this build does not know is, and not a damaged line.
     */
    data class Retired(val type: String) : RawLine

    /** Not a valid record of any known type. */
    data class Malformed(val text: String, val error: String) : RawLine
}

/** Converts between [RawRecord]s and the lines of a raw file. */
object RawCodec {

    private val json = Json {
        classDiscriminator = "type"
        // A field with a default, such as an ending note's `type` and `schema`, is written rather than left out.
        encodeDefaults = true
        // A field that does not apply is left out rather than written as null.
        explicitNulls = false
        // A field added by a newer schema minor is skipped.
        ignoreUnknownKeys = true
    }

    /** The `type` values of this schema, one per [RawRecord] subtype. */
    val knownTypes: Set<String> = setOf("header", "event", "ecg", "acc", "hr", "end")

    /** One line of JSON, without the trailing newline. */
    fun encode(record: RawRecord): String = json.encodeToString(RawRecord.serializer(), record)

    /** Decodes one line of the current schema, without its trailing newline. */
    fun decode(line: String): RawLine = decode(line, knownTypes, retired = emptySet()) { it }

    /**
     * Decodes one line, without its trailing newline, of a schema whose record types are [types],
     * after [upgrade] has turned a record of an older schema into the current one (decision `0006`).
     * A type is known or not by the line's own schema, before it is upgraded: a type an older schema
     * did not have is one it would have skipped, even if a later schema gave a type that name. A line
     * of one of [retired], types of that schema the current one has not, is [RawLine.Retired].
     */
    internal fun decode(line: String, types: Set<String>, retired: Set<String>, upgrade: (JsonObject) -> JsonObject): RawLine {
        val element = try {
            json.parseToJsonElement(line)
        } catch (e: SerializationException) {
            return RawLine.Malformed(line, e.message ?: "not valid JSON")
        }
        val type = ((element as? JsonObject)?.get("type") as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
            ?: return RawLine.Malformed(line, "not an object with a string \"type\" field")
        if (type !in types) return RawLine.Unknown(type)
        if (type in retired) return RawLine.Retired(type)
        return try {
            RawLine.Record(json.decodeFromJsonElement(RawRecord.serializer(), upgrade(element)))
        } catch (e: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException, and so is a failed `require`
            // in a record's init block, such as an ECG frame whose lists differ in length.
            RawLine.Malformed(line, e.message ?: "does not match type \"$type\"")
        }
    }

    /** An [EndingNote] as the one line of its file, without a trailing newline. */
    fun encode(note: EndingNote): String = json.encodeToString(EndingNote.serializer(), note)

    /** An [UnwrittenEnd] as the one line of its file, without a trailing newline. */
    fun encode(end: UnwrittenEnd): String = json.encodeToString(UnwrittenEnd.serializer(), end)

    /** Reads an [UnwrittenEnd]'s line, or returns null if it is not one. */
    fun decodeUnwrittenEnd(line: String): UnwrittenEnd? = try {
        json.decodeFromString(UnwrittenEnd.serializer(), line).takeIf { it.type == UnwrittenEnd.TYPE }
    } catch (e: IllegalArgumentException) {
        null
    }

    /**
     * Reads an ending note's line, of whichever schema wrote it, or returns null if it is not one.
     * Schemas 3.0 and 4.0 changed nothing in the note, so only a 1.x note is renamed.
     */
    fun decodeEnding(line: String): EndingNote? = try {
        val note = json.parseToJsonElement(line) as? JsonObject ?: throw SerializationException("not an object")
        val schema = (note["schema"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let(RawSchema::parse)
        json.decodeFromJsonElement(EndingNote.serializer(), if (schema?.major == 1) Schema1.upgradeEnding(note) else note)
    } catch (e: IllegalArgumentException) {
        null
    }
}
