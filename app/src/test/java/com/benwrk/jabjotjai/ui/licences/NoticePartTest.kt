package com.benwrk.jabjotjai.ui.licences

import com.benwrk.jabjotjai.ui.licences.NoticePart.Heading
import com.benwrk.jabjotjai.ui.licences.NoticePart.Item
import com.benwrk.jabjotjai.ui.licences.NoticePart.Licence
import com.benwrk.jabjotjai.ui.licences.NoticePart.Paragraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NoticePartTest {

    @Test
    fun eachPartIsFoundWithoutItsMarks() {
        val markdown = """
            <!-- Generated; edit the script. -->

            # Third-party notices

            The app includes the software
            listed here.

            ## A licence

            - `group:artifact:1.0`
            - A font, the monitor's
              (`font.ttf`).

            ### Text

            ```
            # Not a heading

            - Not an item
            ```
        """.trimIndent()
        assertEquals(
            listOf(
                Paragraph("The app includes the software listed here."),
                Heading(2, "A licence"),
                Item("group:artifact:1.0"),
                Item("A font, the monitor's (font.ttf)."),
                Heading(3, "Text"),
                Licence("# Not a heading"),
                Licence("- Not an item"),
            ),
            noticeParts(markdown),
        )
    }

    @Test
    fun aLicencesLinesBrokenToFitAreJoinedAndItsOthersKept() {
        val markdown = """
            ```
            Copyright 2008 Google Inc.
            All rights reserved.

            Redistribution and use in source and binary forms, with or without
            modification, are permitted provided that the following conditions are
            met:
                * Redistributions of source code must retain the above copyright notice,
                * Redistributions in binary form must not.
            ```
        """.trimIndent()
        assertEquals(
            listOf(
                Licence("Copyright 2008 Google Inc.\nAll rights reserved."),
                Licence(
                    "Redistribution and use in source and binary forms, with or without modification, are permitted provided that " +
                        "the following conditions are met:\n" +
                        "* Redistributions of source code must retain the above copyright notice,\n" +
                        "* Redistributions in binary form must not.",
                ),
            ),
            noticeParts(markdown),
        )
    }

    /** Every word of the file the release carries, in its order: a part left out would leave a notice out of the app. */
    @Test
    fun noWordOfTheReleasesNoticesIsLeftOut() {
        val file = File("../THIRD_PARTY_NOTICES.md").readText()
        val shown = file.lines().filterNot { it.startsWith("<!--") || it == "# Third-party notices" }.joinToString("\n")
        assertTrue("the notices hold hundreds of lines", shown.lines().size > 500)
        assertEquals(words(shown), words(noticeParts(file).joinToString("\n") { it.text }))
    }

    private fun words(text: String): List<String> = text.replace("`", "").split(Regex("\\s+")).filterNot { it in MARKS }

    private companion object {
        val MARKS = setOf("", "#", "##", "###", "-")
    }
}
