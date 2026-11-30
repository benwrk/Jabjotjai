package com.benwrk.jabjotjai.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R

/**
 * At or below this, a battery is drawn in the warning colour, on the monitor and on Main: the level
 * at which the status bar warns. On the test phone that is 15 %: the framework's
 * `config_lowBatteryWarningLevel`, with no overlay replacing it (`cmd overlay lookup`), and with the
 * phone on battery and its level set with `dumpsys battery set level`, One UI's status bar turned
 * its battery red at 15, not at 16 (Galaxy S25, One UI 9.0, 2026-12-01).
 */
internal const val LOW_BATTERY_PERCENTAGE = 15

/** The sensor mark's size inside the sensor's battery, as a share of the battery's inner height. */
private const val SENSOR_MARK_SHARE = 0.8f

/** What a battery glyph carries inside it, to tell the device's from the sensor's. */
internal enum class BatteryMark { NONE, CHARGING, PLUGGED, SENSOR }

/**
 * A battery on its side, filled to [percentage] from the left as the system status bar draws it,
 * carrying [mark]: the sensor's has the sensor icon in it; the device's a bolt while charging, and
 * a plug while plugged in but not charging. The mark is cut out of the fill once that reaches past
 * the middle, showing [cutOut], the colour behind the glyph, and drawn in the battery's colour
 * before then, so it shows either way.
 */
@Composable
internal fun BatteryGlyph(percentage: Int?, mark: BatteryMark, color: Color, cutOut: Color) {
    val sensor = painterResource(R.drawable.ic_sensor)
    Canvas(Modifier.size(width = 18.dp, height = 10.dp)) {
        val width = size.width
        val height = size.height
        val stroke = 1.dp.toPx()
        val body = Size(width * 0.9f, height)
        val level = (percentage ?: 0).coerceIn(0, 100)
        drawRect(color, Offset(body.width, height * 0.3f), Size(width - body.width, height * 0.4f))
        drawRoundRect(color, Offset.Zero, body, CornerRadius(1.5.dp.toPx()), style = Stroke(stroke))
        drawRect(color, Offset(stroke, stroke), Size((body.width - 2 * stroke) * level / 100f, height - 2 * stroke))
        val centre = Offset(body.width / 2, height / 2)
        val markColor = if (level >= 50) cutOut else color
        when (mark) {
            BatteryMark.NONE -> Unit
            BatteryMark.CHARGING -> {
                val bolt = Path().apply {
                    moveTo(centre.x + height * 0.15f, height * 0.1f)
                    lineTo(centre.x - height * 0.28f, height * 0.56f)
                    lineTo(centre.x, height * 0.56f)
                    lineTo(centre.x - height * 0.15f, height * 0.9f)
                    lineTo(centre.x + height * 0.28f, height * 0.44f)
                    lineTo(centre.x, height * 0.44f)
                    close()
                }
                drawPath(bolt, markColor)
            }

            BatteryMark.PLUGGED -> {
                // A plug on its side, prongs to the right and its cord to the left.
                val unit = height
                drawRect(markColor, Offset(centre.x - unit * 0.22f, centre.y - unit * 0.24f), Size(unit * 0.34f, unit * 0.48f))
                for (prongTop in listOf(-0.17f, 0.07f)) {
                    drawRect(markColor, Offset(centre.x + unit * 0.12f, centre.y + unit * prongTop), Size(unit * 0.24f, unit * 0.1f))
                }
                drawRect(markColor, Offset(centre.x - unit * 0.4f, centre.y - unit * 0.05f), Size(unit * 0.18f, unit * 0.1f))
            }

            BatteryMark.SENSOR -> {
                // A square inside the outline, smaller than its inner height so the waves clear it.
                val side = (height - 2 * stroke) * SENSOR_MARK_SHARE
                translate(left = centre.x - side / 2, top = centre.y - side / 2) {
                    with(sensor) { draw(Size(side, side), colorFilter = ColorFilter.tint(markColor)) }
                }
            }
        }
    }
}
