// Every assertion here puts the expected value first. The IDE takes the call under test, given
// literals, for the expected value, and would swap them.
@file:Suppress("KotlinMisorderedAssertEqualsArguments")

package com.benwrk.jabjotjai.raw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RawDecodersTest {

    @Test
    fun parsesMajorDotMinorAndNothingElse() {
        assertEquals(RawSchema(1, 0), RawSchema.parse("1.0"))
        assertEquals(RawSchema(1, 12), RawSchema.parse("1.12"))
        assertEquals(RawSchema(10, 0), RawSchema.parse("10.0"))
        for (text in listOf("", "1", "1.", ".1", "1.0.0", "v1.0", " 1.0", "1.0 ", "01.0", "1.01", "a.b", "-1.0")) {
            assertNull("<$text> should not parse", RawSchema.parse(text))
        }
    }

    /**
     * A part too large for an Int, as only a damaged or foreign header could hold, is no schema, and its
     * file one that cannot be read. It threw NumberFormatException, which no reader catches as such.
     */
    @Test
    fun aPartTooLargeForAnIntIsNoSchema() {
        for (text in listOf("12345678901.0", "1.12345678901", "2147483648.0")) {
            assertNull("<$text> should not parse", RawSchema.parse(text))
        }
        assertEquals(RawSchema(Int.MAX_VALUE, 0), RawSchema.parse("2147483647.0"))
        assertNull(RawDecoders.schemaOf("""{"type":"header","schema":"12345678901.0"}"""))
        assertThrows(UnreadableRawFileException::class.java) {
            RawDecoders.forHeaderLine("""{"type":"header","schema":"12345678901.0"}""", "test file")
        }
    }

    @Test
    fun theCurrentSchemaIsTheOneTheWriterStamps() {
        assertEquals(RAW_SCHEMA, RawSchema.CURRENT.toString())
        assertEquals(RawSchema.CURRENT, RawDecoders.schemaOf(RawCodec.encode(Samples.header)))
    }

    @Test
    fun readsEveryMinorOfAKnownMajorAndRefusesOtherMajors() {
        assertNotNull(RawDecoders.forSchema(RawSchema(1, 0)))
        assertNotNull(RawDecoders.forSchema(RawSchema(1, 7)))
        assertNull(RawDecoders.forSchema(RawSchema(0, 9)))
        assertNotNull(RawDecoders.forSchema(RawSchema(2, 0)))
        assertNotNull(RawDecoders.forSchema(RawSchema(3, 0)))
        assertNotNull(RawDecoders.forSchema(RawSchema(3, 4)))
        assertNotNull(RawDecoders.forSchema(RawSchema(4, 0)))
        assertNotNull(RawDecoders.forSchema(RawSchema(4, 2)))
        assertNull(RawDecoders.forSchema(RawSchema(5, 0)))
    }

    @Test
    fun readsTheSchemaWithoutDecodingTheRestOfTheHeader() {
        // A header from a future major may have changed every other field; its schema is still readable.
        assertEquals(RawSchema(5, 1), RawDecoders.schemaOf("""{"type":"header","schema":"5.1","renamed":true}"""))
    }

    @Test
    fun findsNoSchemaInALineThatIsNotAWellFormedHeader() {
        val notHeaders = listOf(
            "",
            "not json",
            """{"type":"ecg","schema":"1.0"}""",
            """{"type":"header"}""",
            """{"type":"header","schema":1.0}""",
            """{"type":"header","schema":"one"}""",
        )
        for (line in notHeaders) assertNull("<$line>", RawDecoders.schemaOf(line))
    }

    @Test
    fun forHeaderLineRefusesWhatItCannotRead() {
        assertThrows(UnreadableRawFileException::class.java) {
            RawDecoders.forHeaderLine("""{"type":"header","schema":"5.0"}""", "test file")
        }
        assertThrows(UnreadableRawFileException::class.java) {
            RawDecoders.forHeaderLine(RawCodec.encode(Samples.ecg), "test file")
        }
    }
}
