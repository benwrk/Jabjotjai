package com.benwrk.jabjotjai.ui.monitor

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.ui.WindowClass
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * The monitor's bars and chart, [content], laid out by what they can follow of the device's settings:
 *
 * - **Direction:** left to right in every language, since the traces, and so the timeline, run that way.
 *   A date written for a language read from right to left comes with marks that turn its parts round in a
 *   line read from left to right, so the monitor writes its dates without them (see [withoutDirectionMarks]).
 * - **Digits:** 0 to 9 in every language. The font that ships with the app, which keeps the numbers from
 *   shifting as they change, has no others, so a number in others was drawn in another font, beside
 *   numbers that were not.
 * - **Text size:** the device's, but on a screen as low as a phone's on its side no more than
 *   [LOW_SCREEN_FONT_SCALE]. At the largest, the bars above and below left each trace a sliver (seen
 *   on the test phone, 2026-12-01). Held upright, a phone has room for it. In a window with room for
 *   larger text, as a tablet's either way up ([WindowClass.largeMonitorText]), [LARGE_WINDOW_FONT_SCALE]
 *   times the device's, to Android's largest (decision `0136`): text is the same size on every screen,
 *   while the chart is drawn to scale and grows with it, so on a large screen the labels and numbers
 *   were a phone's beside a chart several times taller.
 *
 * Lint's AppBundleLocaleChanges warns that an app bundle split by language may lack the resources of a
 * language set at run time. The language set here is the device's own, with only its digits changed,
 * whose resources any split for the device holds; and the app is distributed as APKs, not as a bundle.
 *
 * @param height the height the monitor has on the screen
 * @param window the class of the window the monitor is in
 */
@SuppressLint("AppBundleLocaleChanges")
@Composable
internal fun MonitorText(height: Dp, window: WindowClass, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val device = LocalConfiguration.current
    val locale = device.locales[0].withWesternDigits()
    val fontScale = monitorFontScale(device.fontScale, height, window)
    // A theme wrapper takes a configuration of its own and still leads to the activity, where a context
    // made for a configuration does not. The configuration holds only what differs from the device's.
    val monitorContext = remember(context, device, locale, fontScale) {
        val own = Configuration().apply {
            setLocale(locale)
            this.fontScale = fontScale
        }
        ContextThemeWrapper(context, context.theme).apply { applyOverrideConfiguration(own) }
    }
    val density = if (fontScale == device.fontScale) LocalDensity.current else remember(monitorContext) { Density(monitorContext) }
    CompositionLocalProvider(
        LocalContext provides monitorContext,
        LocalConfiguration provides monitorContext.resources.configuration,
        LocalDensity provides density,
        LocalLayoutDirection provides LayoutDirection.Ltr,
        content = content,
    )
}

/**
 * The text size the monitor uses where it is [height] tall in a window of [window]'s class, from the
 * device's: see [MonitorText]. Never smaller than the device's, so text set larger than this would make
 * it stays as set.
 */
internal fun monitorFontScale(device: Float, height: Dp, window: WindowClass): Float = when {
    height < LOW_SCREEN -> device.coerceAtMost(LOW_SCREEN_FONT_SCALE)
    window.largeMonitorText -> (device * LARGE_WINDOW_FONT_SCALE).coerceAtMost(LARGEST_FONT_SCALE).coerceAtLeast(device)
    else -> device
}

/** This language and region, with its numbers written in the digits 0 to 9. */
internal fun Locale.withWesternDigits(): Locale =
    if (DecimalFormatSymbols.getInstance(this).zeroDigit == '0') this else Locale.Builder().setLocale(this).setUnicodeLocaleKeyword("nu", "latn").build()

/**
 * This without the marks that set the direction of what is around them. Arabic (Egypt) puts a
 * right-to-left mark after a date's day and month, and in the monitor's left-to-right line that turned
 * the date round: "Viewing 30م 11:02 ,2026/11/" (an emulator, 2026-12-05).
 */
internal fun String.withoutDirectionMarks(): String = filterNot { it in DIRECTION_MARKS }

/** Left-to-right mark, right-to-left mark, Arabic letter mark, written as escapes since none of them shows. */
private const val DIRECTION_MARKS = "\u200E\u200F\u061C"

/**
 * Below this a screen is as low as a phone's on its side: Android's compact height, which holds "99.78%
 * of phones in landscape" (developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes,
 * read 2026-12-05).
 */
private val LOW_SCREEN = 480.dp

/** The largest text on a low screen, against the default. */
private const val LOW_SCREEN_FONT_SCALE = 1.3f

/**
 * How much larger the monitor's text is in a window with room for it than the device's setting makes it.
 * A judgement from screenshots of a tablet either way up and of a large desktop window, which decision
 * `0136` leaves open.
 */
internal const val LARGE_WINDOW_FONT_SCALE = 1.3f

/**
 * Android's largest text size: "Starting in Android 14, the system supports font scaling up to 200%"
 * (developer.android.com/about/versions/14/features, read 2026-12-10).
 */
private const val LARGEST_FONT_SCALE = 2f
