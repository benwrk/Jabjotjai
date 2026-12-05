package com.benwrk.jabjotjai.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The bedside-monitor palette: saturated traces on black, one colour per channel, and the same
 * colour for a channel's waveform and its numerics. Only the monitor reads it, until the monitor is
 * moved onto the theme's tokens (`docs/rules/ui.md`); its values come from [Palette], as the
 * theme's do, so the two cannot drift apart (decision `0026`).
 */
object MonitorColors {
    val Background = Palette.Black
    val Ecg = Palette.SignalGreen

    /**
     * The heart rate and the last RR interval while the sensor reports no skin contact: dimmed, as the
     * heart-rate and RR rows dim such values when set to show them, and still readable.
     */
    val EcgNoContact = Palette.Green58
    val AccX = Palette.SignalYellow
    val AccY = Palette.SignalCyan
    val AccZ = Palette.SignalMagenta
    val Text = Palette.Grey93
    val Secondary = Palette.Grey60

    /**
     * What stands back from the secondary text beside it: the recording's length under the
     * playhead's time, and the dash for a skin contact that is not known. The darkest of the greys
     * that text on black can be read in (`ContrastTest`).
     */
    val Faint = Palette.Grey48
    val Divider = Palette.Grey15
    val Warning = Palette.WarningAmber
    val Alarm = Palette.AlarmRed

    /**
     * Behind a tip, and behind what is read under a held finger: raised off the black, and dark
     * enough to read the alarm's red on.
     */
    val Tip = Palette.Grey10

    /**
     * Behind what says the monitor shows the past, so it is not taken for live: the bar that names a
     * finished recording being played back, and the running recording's banner while it shows its
     * past (decision `0062`).
     */
    val Viewing = Palette.SteelBlue16

    /**
     * [signal]'s colour on a trace of the running recording's past (decision `0062`): its own, muted half
     * way to [Secondary], so each signal is still told from the others and the trace does not read as
     * now. A colour that is not a signal's stays as it is.
     */
    fun past(signal: Color): Color = when (signal) {
        Ecg -> Palette.MutedSignalGreen
        AccX -> Palette.MutedSignalYellow
        AccY -> Palette.MutedSignalCyan
        AccZ -> Palette.MutedSignalMagenta
        Text -> Palette.Grey77
        else -> signal
    }

    /**
     * A stretch of trace cut off at the band's edge. White, because the warning amber is too close
     * to the accelerometer's yellow X to tell apart on the same band.
     */
    val Clipped = Palette.White
}
