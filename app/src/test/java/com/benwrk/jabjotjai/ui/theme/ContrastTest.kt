package com.benwrk.jabjotjai.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Every pair of colours the screens draw text or a control in meets WCAG 2.2's contrast minimum:
 * 4.5:1 for text (success criterion 1.4.3), 3:1 for an icon, a control's boundary or a swatch
 * (1.4.11). Disabled controls are exempt from both, and are not checked. Nor is the monitor's credit
 * line, which is set very faint (decision `0018`).
 */
class ContrastTest {

    private val scheme = AppColorScheme
    private val clinical = AppClinicalColors
    private val signals = AppSignalColors

    /** The surfaces text is drawn on: the black screen, the sheet, panels and dialogs, and the switch's track. */
    private val surfaces = mapOf(
        "surface" to scheme.surface,
        "surfaceContainerLow" to scheme.surfaceContainerLow,
        "surfaceContainer" to scheme.surfaceContainer,
        "surfaceContainerHigh" to scheme.surfaceContainerHigh,
        "surfaceContainerHighest" to scheme.surfaceContainerHighest,
    )

    /** The panels a screen raises off the black: Main's rows, the sheet, the panels on it and dialogs. */
    private val panels = surfaces.filterKeys { it != "surface" && it != "surfaceContainerHighest" }

    private class Pair(val name: String, val foreground: Color, val background: Color, val minimum: Double)

    private fun on(foreground: String, color: Color, backgrounds: Map<String, Color>, minimum: Double) =
        backgrounds.map { (name, background) -> Pair("$foreground on $name", color, background, minimum) }

    private val pairs: List<Pair> = buildList {
        // Text, and the controls' labels.
        addAll(on("onSurface", scheme.onSurface, surfaces, TEXT))
        addAll(on("onSurfaceVariant", scheme.onSurfaceVariant, surfaces, TEXT))
        addAll(on("primary", scheme.primary, mapOf("surface" to scheme.surface) + panels, TEXT))
        addAll(on("error", scheme.error, mapOf("surface" to scheme.surface) + panels, TEXT))
        add(Pair("onPrimary on primary", scheme.onPrimary, scheme.primary, TEXT))
        add(Pair("onPrimaryContainer on primaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer, TEXT))
        add(Pair("onSecondaryContainer on secondaryContainer", scheme.onSecondaryContainer, scheme.secondaryContainer, TEXT))
        add(Pair("onError on error", scheme.onError, scheme.error, TEXT))
        add(Pair("onErrorContainer on errorContainer", scheme.onErrorContainer, scheme.errorContainer, TEXT))
        // A snackbar and its action.
        add(Pair("inverseOnSurface on inverseSurface", scheme.inverseOnSurface, scheme.inverseSurface, TEXT))
        add(Pair("inversePrimary on inverseSurface", scheme.inversePrimary, scheme.inverseSurface, TEXT))
        // Alarms and warnings, a fault among them since it has no colour of its own (decision
        // `0043`): on the black, and a warning on a row's panel too.
        addAll(on("alarm", clinical.alarm, mapOf("surface" to scheme.surface), TEXT))
        addAll(on("warning", clinical.warning, mapOf("surface" to scheme.surface) + panels, TEXT))
        add(Pair("onAlarm on alarm", clinical.onAlarm, clinical.alarm, TEXT))
        add(Pair("onWarning on warning", clinical.onWarning, clinical.warning, TEXT))
        // The signals: text on the monitor's black, and swatches on the cog menu's panels.
        val signal = mapOf(
            "ecg" to signals.ecg,
            "heartRate" to signals.heartRate,
            "rr" to signals.rr,
            "accX" to signals.accX,
            "accY" to signals.accY,
            "accZ" to signals.accZ,
        )
        for ((name, color) in signal) {
            addAll(on(name, color, mapOf("surface" to scheme.surface), TEXT))
            addAll(on(name, color, panels, GRAPHIC))
        }
        // The monitor, drawn in its own colours: on its black, in its tips, some of which are in the
        // alarm's red, and on the viewer's bar.
        val onBlack = mapOf("the monitor" to MonitorColors.Background)
        val monitorSurfaces = onBlack + ("the monitor's tip" to MonitorColors.Tip)
        addAll(on("monitor text", MonitorColors.Text, monitorSurfaces + ("the viewer's bar" to MonitorColors.Viewing), TEXT))
        addAll(on("monitor warning", MonitorColors.Warning, monitorSurfaces + ("the viewer's bar" to MonitorColors.Viewing), TEXT))
        addAll(on("monitor alarm", MonitorColors.Alarm, monitorSurfaces, TEXT))
        addAll(on("monitor secondary", MonitorColors.Secondary, monitorSurfaces, TEXT))
        addAll(on("monitor green", MonitorColors.Ecg, monitorSurfaces, TEXT))
        // The traces of the running recording's past, and their labels, in muted colours (decision `0062`).
        for ((name, color) in listOf(
            "ECG" to MonitorColors.Ecg,
            "X" to MonitorColors.AccX,
            "Y" to MonitorColors.AccY,
            "Z" to MonitorColors.AccZ,
            "RR" to MonitorColors.Text,
        )) {
            addAll(on("monitor past $name", MonitorColors.past(color), monitorSurfaces, TEXT))
        }
        // The banner that says the monitor shows the past.
        add(Pair("monitor text on the replay banner", MonitorColors.Text, MonitorColors.Viewing, TEXT))
        // The steel-blue bar's controls (decision `0133`): Back's arrow, in the colour a top app bar gives its
        // navigation icon, the scheme's onSurface (it was an icon button's grey, onSurfaceVariant), and the live
        // mark on Go to live's tonal button, whose words are the tonal button's own.
        add(Pair("a navigation icon's arrow on the steel-blue bar", scheme.onSurface, MonitorColors.Viewing, GRAPHIC))
        add(Pair("the live mark on a tonal button", MonitorColors.Alarm, scheme.secondaryContainer, GRAPHIC))
        addAll(on("monitor faint", MonitorColors.Faint, onBlack, TEXT))
        // A control's boundary: an outlined button, a segmented button, a text field, a switch's track.
        addAll(on("outline", scheme.outline, surfaces, GRAPHIC))
        // A chosen segment and a switch that is on, against what they sit on.
        addAll(on("primary as a switch's track", scheme.primary, panels, GRAPHIC))
    }

    @Test
    fun everyPairMeetsItsMinimum() {
        // Every ratio, in the test report, so a change of colour shows how much room it left.
        for (pair in pairs) println("${pair.name}: %.2f".format(contrast(pair.foreground, pair.background)))
        val failing = pairs.filter { contrast(it.foreground, it.background) < it.minimum }
            .map { "${it.name}: %.2f, needs %.1f".format(contrast(it.foreground, it.background), it.minimum) }
        assertTrue("below the minimum:\n" + failing.joinToString("\n"), failing.isEmpty())
    }

    /** The formula itself, against values WCAG and common checkers give. */
    @Test
    fun contrastIsWcagsRatio() {
        assertEquals(21.0, contrast(Color.Black, Color.White), 0.01)
        assertEquals(1.0, contrast(Color.White, Color.White), 0.001)
        // #777777 on white is the grey that just fails 4.5:1.
        assertEquals(4.48, contrast(Color(0xFF777777), Color.White), 0.01)
        // Order does not matter.
        assertEquals(contrast(Color(0xFF777777), Color.White), contrast(Color.White, Color(0xFF777777)), 1e-9)
    }

    private companion object {
        const val TEXT = 4.5
        const val GRAPHIC = 3.0

        /** WCAG 2.2's contrast ratio of two opaque sRGB colours: (L1 + 0.05) / (L2 + 0.05), the lighter over the darker. */
        fun contrast(a: Color, b: Color): Double {
            val (lighter, darker) = listOf(luminance(a), luminance(b)).sortedDescending()
            return (lighter + 0.05) / (darker + 0.05)
        }

        /** WCAG's relative luminance: each sRGB channel made linear, weighted by how bright it looks. */
        fun luminance(color: Color): Double {
            fun linear(channel: Float): Double {
                val c = channel.toDouble()
                return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
        }
    }
}
