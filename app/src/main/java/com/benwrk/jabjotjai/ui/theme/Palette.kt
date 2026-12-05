package com.benwrk.jabjotjai.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Every colour the app draws, by what it looks like, not what it is for. The theme gives each one
 * its job: the colour scheme's roles and the app's own tokens in [JabjotjaiTheme], and the
 * monitor's palette in [MonitorColors]. A screen never names one of these (`docs/rules/ui.md`).
 *
 * A grey is named by its share of white in percent, `#262626` being 15; a steel blue or a red
 * roughly by its lightness, 0 black to 100 white, as Material names a tone.
 */
internal object Palette {
    val Black = Color(0xFF000000)
    val White = Color(0xFFFFFFFF)

    // Neutral greys: the panels raised off the black, and the text on them.
    val Grey7 = Color(0xFF121212)
    val Grey10 = Color(0xFF1A1A1A)
    val Grey13 = Color(0xFF222222)
    val Grey15 = Color(0xFF262626)
    val Grey17 = Color(0xFF2C2C2C)
    val Grey23 = Color(0xFF3A3A3A)
    val Grey48 = Color(0xFF7A7A7A)
    val Grey60 = Color(0xFF9A9A9A)
    val Grey80 = Color(0xFFCCCCCC)
    val Grey90 = Color(0xFFE5E5E5)
    val Grey93 = Color(0xFFEDEDED)

    // Steel blue, for whatever the user operates. 80 is CSS's LightSteelBlue.
    val SteelBlue10 = Color(0xFF0D1B2A)
    val SteelBlue16 = Color(0xFF1B2A3A)
    val SteelBlue20 = Color(0xFF1F3044)
    val SteelBlue30 = Color(0xFF34495E)
    val SteelBlue40 = Color(0xFF4A6178)
    val SteelBlue80 = Color(0xFFB0C4DE)
    val SteelBlue90 = Color(0xFFD6E2F0)

    // A softer red than the alarm's, for destructive actions: readable on the raised panels, where
    // the alarm's red is not.
    val Red65 = Color(0xFFFF6E66)
    val Red12 = Color(0xFF410E0B)
    val Red30 = Color(0xFF8C1D18)
    val Red90 = Color(0xFFF9DEDC)

    // A bedside monitor's alarm colours (decisions `0026` and `0043`): high and lower priority.
    val AlarmRed = Color(0xFFFF3B30)
    val WarningAmber = Color(0xFFFFB020)

    // The signals' traces, saturated on black, one colour per signal.
    val SignalGreen = Color(0xFF00F060)
    val SignalYellow = Color(0xFFFFD400)
    val SignalCyan = Color(0xFF00E0FF)
    val SignalMagenta = Color(0xFFFF6BFF)

    // The signal green dimmed, for a heart rate sent without skin contact: the darkest that text on the
    // raised panels can still be read in (`ContrastTest`).
    val Green58 = Color(0xFF00A040)

    // The signals' colours muted, each half way to Grey60, for the traces of the past (decision `0062`),
    // and Grey93 so for RR, whose colour that is.
    val MutedSignalGreen = Color(0xFF4DC57D)
    val MutedSignalYellow = Color(0xFFCDB74D)
    val MutedSignalCyan = Color(0xFF4DBDCD)
    val MutedSignalMagenta = Color(0xFFCD83CD)
    val Grey77 = Color(0xFFC4C4C4)
}
