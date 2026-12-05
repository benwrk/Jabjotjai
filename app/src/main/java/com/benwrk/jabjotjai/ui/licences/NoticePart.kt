package com.benwrk.jabjotjai.ui.licences

/** A part of the third-party notices, its Markdown's marks taken off. */
internal sealed interface NoticePart {
    val text: String

    /** A heading, of [level] 2 for a licence or a library of its own, and 3 under one. */
    data class Heading(val level: Int, override val text: String) : NoticePart

    data class Paragraph(override val text: String) : NoticePart

    /** One of a list, such as a library. */
    data class Item(override val text: String) : NoticePart

    /** A paragraph of a licence's own text. */
    data class Licence(override val text: String) : NoticePart
}

/**
 * The parts of [markdown], `THIRD_PARTY_NOTICES.md` as `scripts/third-party-notices.sh` writes it,
 * which uses no more of Markdown than this reads: headings, paragraphs, lists, fenced texts, and a
 * comment for whoever would edit the file. Its title is left out, as the screen has its own.
 */
internal fun noticeParts(markdown: String): List<NoticePart> {
    val parts = mutableListOf<NoticePart>()
    var fenced = false
    // The lines of the paragraph or list item being read.
    val lines = mutableListOf<String>()
    fun endParagraph() {
        if (lines.isEmpty()) return
        parts += when {
            fenced -> NoticePart.Licence(unwrapped(lines))
            lines.first().startsWith(ITEM) -> NoticePart.Item(plain(lines).removePrefix(ITEM))
            else -> NoticePart.Paragraph(plain(lines))
        }
        lines.clear()
    }
    for (line in markdown.lines()) {
        val heading = if (fenced) null else HEADING.matchEntire(line)
        when {
            line == FENCE -> {
                endParagraph()
                fenced = !fenced
            }
            line.isBlank() -> endParagraph()
            heading != null -> {
                endParagraph()
                val (marks, text) = heading.destructured
                if (marks.length > 1) parts += NoticePart.Heading(marks.length, plain(listOf(text)))
            }
            !fenced && line.startsWith(COMMENT) -> Unit
            else -> {
                if (!fenced && line.startsWith(ITEM)) endParagraph()
                lines += line
            }
        }
    }
    endParagraph()
    return parts
}

private fun plain(lines: List<String>): String = lines.joinToString(" ") { it.trim() }.replace("`", "")

/**
 * A licence's paragraph with the line breaks that only kept it within about 80 columns taken out,
 * which on a phone would break every second line short. A break is one of those when the line before
 * it is about that long; a shorter line ended there by itself, and a longer one was never broken.
 */
private fun unwrapped(lines: List<String>): String = buildString {
    lines.forEachIndexed { index, line ->
        // A tab, as between a term and its definition, is drawn with no width.
        val text = line.trim().replace('\t', ' ')
        if (index > 0) append(if (lines[index - 1].trimEnd().length in WRAPPED && !text.startsWith(BULLET)) ' ' else '\n')
        append(text)
    }
}

private val HEADING = Regex("(#+) (.*)")
private const val FENCE = "```"
private const val ITEM = "- "
private const val COMMENT = "<!--"
private const val BULLET = "* "
private val WRAPPED = 60..100
