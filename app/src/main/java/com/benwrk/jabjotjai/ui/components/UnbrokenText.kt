package com.benwrk.jabjotjai.ui.components

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em

/**
 * [text] on as many lines as it needs, broken only at its spaces and never inside a word: so a date and a
 * time, each written as one word (`RecordingText`), may go on separate lines, but neither is ever broken,
 * which would read as another date ("28/11/20" over "26"). Where one word alone is wider than the room, as
 * the day "Sat, 28/11/2026" in a window 229 dp wide at a large text size, the whole text is drawn smaller,
 * by steps, just enough that every word fits a line whole (decision `0132`), rather than broken. Its lines
 * keep their spacing in proportion to the smaller size.
 */
@Composable
fun UnbrokenText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified) {
    Text(text, modifier, color = color, style = style.withLineHeightInProportion(), autoSize = WholeWords)
}

/**
 * This style with its line height as a share of its font size, so a font drawn smaller keeps the same
 * spacing between lines in proportion, rather than the full size's.
 */
private fun TextStyle.withLineHeightInProportion(): TextStyle =
    if (fontSize.isSp && lineHeight.isSp && fontSize.value > 0f) copy(lineHeight = (lineHeight.value / fontSize.value).em) else this

/**
 * The style's own size where the text, laid out in the room it has, breaks only between words
 * ([breaksOnlyBetweenWords]), and otherwise the largest size below it, in steps of [STEP] of it, at which
 * it does, down to [SMALLEST] of it, below which it is left at that, broken, rather than drawn too small to
 * read. Sizes in em, a share of the style's own, which `performLayout` lays the text out at.
 */
private object WholeWords : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var share = 1f
        while (share > SMALLEST) {
            if (performLayout(constraints, text, share.em).breaksOnlyBetweenWords()) return share.em
            share -= STEP
        }
        return SMALLEST.em
    }

    // One of a kind, as TextAutoSize asks a singleton's equality to be.
    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = System.identityHashCode(this)
}

/**
 * Whether every line of this layout but the last ends at a space, or at a line's own end, rather than
 * inside a word: a line breaks inside a word only where the word is wider than the line. A no-break space is
 * part of the word it is in: Java's `Character.isWhitespace` is false of it, where Kotlin's `Char.isWhitespace` is
 * true of every space.
 */
internal fun TextLayoutResult.breaksOnlyBetweenWords(): Boolean {
    val text = layoutInput.text.text
    return (0 until lineCount - 1).all { line ->
        // The line's end with the spaces it ends at, after which the next line starts.
        val end = getLineEnd(line, visibleEnd = false)
        end == 0 || Character.isWhitespace(text[end - 1])
    }
}

/** The smallest an [UnbrokenText] is drawn, as a share of its style's size: two fifths. */
private const val SMALLEST = 0.4f

/** How much smaller, as a share of its style's size, each size an [UnbrokenText] tries is than the one before. */
private const val STEP = 0.025f
