package com.benwrk.jabjotjai.ui.theme

/**
 * The bedside-monitor palette: saturated traces on black, one colour per channel, and the same
 * colour for a channel's waveform and its numerics. Only the monitor reads it, until the monitor is
 * moved onto the theme's tokens (`docs/rules/ui.md`); its values come from [Palette], as the
 * theme's do, so the two cannot drift apart (decision `0026`).
 */
object MonitorColors {
    val Background = Palette.Black
    val Ecg = Palette.SignalGreen
    val AccX = Palette.SignalYellow
    val AccY = Palette.SignalCyan
    val AccZ = Palette.SignalMagenta
    val Text = Palette.Grey93
    val Secondary = Palette.Grey60
    val Divider = Palette.Grey15
    val Warning = Palette.WarningAmber
    val Alarm = Palette.AlarmRed

    /** The bar that names a finished recording being played back, so the monitor is not taken for live. */
    val Viewing = Palette.SteelBlue16

    /**
     * A stretch of trace cut off at the band's edge. White, because the warning amber is too close
     * to the accelerometer's yellow X to tell apart on the same band.
     */
    val Clipped = Palette.White
}
