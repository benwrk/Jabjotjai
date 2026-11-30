package com.benwrk.jabjotjai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A bedside monitor's alarm colours, which Material has no role for: red for a high-priority alarm,
 * amber for a warning, light blue for a technical fault, as the Philips IntelliVue manual quoted in
 * decision `0026` colours them. Each is used only for that, never to decorate, with its `on`
 * colour for anything drawn on it.
 */
@Immutable
class ClinicalColors(
    val alarm: Color,
    val onAlarm: Color,
    val warning: Color,
    val onWarning: Color,
    val technical: Color,
    val onTechnical: Color,
)

/**
 * Each signal's colour, as the monitor draws its trace: used only on that signal's data and on a
 * control that names the signal (decision `0026`). Heart rate is drawn in the ECG's green, as
 * the monitor draws it.
 */
@Immutable
class SignalColors(
    val ecg: Color,
    val heartRate: Color,
    val rr: Color,
    val accX: Color,
    val accY: Color,
    val accZ: Color,
)

/** The steps every gap and margin is taken from, so the screens keep one rhythm. */
@Immutable
class Spacing(
    val extraSmall: Dp,
    val small: Dp,
    val medium: Dp,
    val large: Dp,
    val extraLarge: Dp,
)

internal val AppClinicalColors = ClinicalColors(
    alarm = Palette.AlarmRed,
    onAlarm = Palette.Black,
    warning = Palette.WarningAmber,
    onWarning = Palette.Black,
    technical = Palette.TechnicalBlue,
    onTechnical = Palette.Black,
)

internal val AppSignalColors = SignalColors(
    ecg = Palette.SignalGreen,
    heartRate = Palette.SignalGreen,
    rr = Palette.Grey93,
    accX = Palette.SignalYellow,
    accY = Palette.SignalCyan,
    accZ = Palette.SignalMagenta,
)

internal val AppSpacing = Spacing(
    extraSmall = 4.dp,
    small = 8.dp,
    medium = 12.dp,
    large = 16.dp,
    extraLarge = 24.dp,
)

// The tokens travel down the composition as Material's own do. "Static" because they never change
// while the app runs, so Compose need not track who reads them. The defaults are the app's own
// values, so a component composed without [JabjotjaiTheme], as in a test, still draws.
internal val LocalClinicalColors = staticCompositionLocalOf { AppClinicalColors }
internal val LocalSignalColors = staticCompositionLocalOf { AppSignalColors }
internal val LocalSpacing = staticCompositionLocalOf { AppSpacing }

// Extension properties on Material's own theme object, so a screen reads the app's tokens the way
// it reads Material's: `MaterialTheme.spacing.large` beside `MaterialTheme.colorScheme.primary`.
// The receiver is there for that reading alone and is never used, which the IDE's
// UnusedReceiverParameter inspection reports; it is suppressed for these three.

/** The alarm, warning and technical-fault colours. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.clinicalColors: ClinicalColors
    @Composable @ReadOnlyComposable
    get() = LocalClinicalColors.current

/** The signals' colours. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.signalColors: SignalColors
    @Composable @ReadOnlyComposable
    get() = LocalSignalColors.current

/** The spacing scale. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.spacing: Spacing
    @Composable @ReadOnlyComposable
    get() = LocalSpacing.current
