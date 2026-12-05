package com.benwrk.jabjotjai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import com.benwrk.jabjotjai.R

/**
 * A sensor's name as it advertises it, taken apart: "Polar H10 A1B2C3D4" is [maker] "Polar",
 * [model] "H10" and [id] "A1B2C3D4", the id each sensor is told apart by. A name in another form is
 * all [id]. Screens show the sensor icon and the id in place of the whole name, so "Polar H10" is
 * not repeated on every line; a screen reader still hears the whole name.
 */
data class SensorName(val maker: String?, val model: String?, val id: String, val full: String) {

    /** What stands for the icon when the text is read out: "Polar H10", or [unknown] for a name in another form. */
    fun spokenKind(unknown: String): String = listOfNotNull(maker, model).joinToString(" ").ifEmpty { unknown }

    companion object {
        fun of(name: String): SensorName {
            val full = name.trim()
            val words = full.split(Regex("\\s+"))
            return if (words.size >= 3 && words.first() == "Polar") {
                SensorName("Polar", words.subList(1, words.size - 1).joinToString(" "), words.last(), full)
            } else {
                SensorName(null, null, full, full)
            }
        }
    }
}

/** Marks where [withSensor] puts the sensor in a text formatted around it, such as "Start with %1$s". */
const val SENSOR_MARK = ""

/** The key of the sensor icon among a text's inline content (see [sensorInlineContent]). */
private const val SENSOR_ICON = "sensor-icon"

/** The space after the sensor icon, as a share of the text's size; see [appendSensor]. */
private val SENSOR_SPACE_SIZE = 0.5.em

/**
 * [text] with [SENSOR_MARK] replaced by the sensor icon and [name]'s id. The icon is an inline
 * placeholder whose alternate text, what the string holds in its place and a screen reader reads,
 * is [spokenKind], such as "Polar H10", so "Start with ⦿ A1B2C3D4" is heard as "Start with Polar H10
 * A1B2C3D4". Draw it with [sensorInlineContent]. Text without the mark is returned as it is.
 */
fun withSensor(text: String, name: SensorName, spokenKind: String): AnnotatedString = buildAnnotatedString {
    val at = text.indexOf(SENSOR_MARK)
    if (at < 0) {
        append(text)
        return@buildAnnotatedString
    }
    append(text.substring(0, at))
    appendSensor(name, spokenKind)
    append(text.substring(at + SENSOR_MARK.length))
}

/**
 * The sensor icon, then [name]'s id; see [withSensor]. The space between them is a real one, so the
 * text reads "Polar H10 A1B2C3D4" when copied or read out, drawn at half size: in the app's
 * monospaced font a space is a whole character wide, and the icon has room of its own either side.
 */
fun AnnotatedString.Builder.appendSensor(name: SensorName, spokenKind: String) {
    appendSensorIcon(spokenKind)
    withStyle(SpanStyle(fontSize = SENSOR_SPACE_SIZE)) { append(" ") }
    append(name.id)
}

/** The sensor icon alone, read out as [spoken]; see [withSensor]. */
fun AnnotatedString.Builder.appendSensorIcon(spoken: String) {
    appendInlineContent(SENSOR_ICON, spoken)
}

/**
 * Draws the sensor icon wherever [withSensor] or [appendSensor] put it, a square as tall as the text
 * and centred on the line, in [tint]: give the colour of the text around it where the text sets
 * its own. Left unset, the icon takes the content colour where it is drawn, inside the text, such
 * as a button's; read where this map is made, before the button, it would be the screen's.
 */
fun sensorInlineContent(tint: Color = Color.Unspecified): Map<String, InlineTextContent> = mapOf(
    SENSOR_ICON to InlineTextContent(Placeholder(width = 1.em, height = 1.em, placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter)) {
        Icon(
            painterResource(R.drawable.ic_sensor),
            contentDescription = null,
            tint = if (tint.isSpecified) tint else LocalContentColor.current,
            modifier = Modifier.fillMaxSize(),
        )
    },
)

/**
 * The sensor's mark with a cog on a disc at its foot: the sensor's choice, on the button that opens
 * the picker to choose it. Tinted with the content colour where it is drawn; the disc is [behind],
 * the colour it sits on, so the cog reads apart from the waves it covers.
 */
@Composable
fun ChooseSensorIcon(behind: Color, modifier: Modifier = Modifier) {
    Box(modifier) {
        Icon(painterResource(R.drawable.ic_sensor), contentDescription = null, modifier = Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize(CHOOSE_SENSOR_BADGE_SHARE).align(Alignment.BottomEnd).background(behind, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_settings), contentDescription = null, modifier = Modifier.fillMaxSize()) }
    }
}

/** The cog's disc, as a share of the sensor's mark it sits on. */
private const val CHOOSE_SENSOR_BADGE_SHARE = 0.55f
