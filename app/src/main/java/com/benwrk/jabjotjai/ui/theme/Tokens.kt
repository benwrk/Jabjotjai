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
 * A bedside monitor's alarm colours, which Material has no role for: red for an alarm, and amber
 * for a warning, a technical fault among them (decision `0043`), where the Philips IntelliVue manual
 * quoted in decision `0026` keeps light blue for faults. Each is used only for that, never to
 * decorate, with its `on` colour for anything drawn on it.
 */
@Immutable
class ClinicalColors(
    val alarm: Color,
    val onAlarm: Color,
    val warning: Color,
    val onWarning: Color,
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

/**
 * Where Material's top app bar puts its parts across it, for a bar of the app's own drawn as one, as the
 * monitor's steel-blue bar is. Material keeps them private (material3-android 1.5.0 sources, `AppBar.kt`,
 * read 2026-12-11): [edge] is `TopAppBarHorizontalPadding`, the navigation icon's padding from the bar's
 * start and the actions' from its end; [afterNavigation] is the same 4 dp the title's box is padded by, so
 * the title starts that far after the navigation icon's 48 dp target; and [titleStart] is where the title
 * starts with no navigation icon, `TopAppBarTitleInset`, 16 dp less that padding, plus the padding.
 */
@Immutable
class AppBarSpacing(
    val edge: Dp,
    val afterNavigation: Dp,
    val titleStart: Dp,
)

/**
 * How a screen shows that a recording is live: a red mark that flashes beside LIVE, as the
 * monitor's playback bar has it; and a strip of the last seconds of ECG, with the readings under
 * it. The heart that lights at each beat is the monitor's own.
 */
@Immutable
class LiveStyle(
    /** The live mark's red: the monitor's, and the one red not on an alarm or a destructive action. */
    val markColour: Color,
    /**
     * The connection's icon while the sensor is connected: the monitor's green, so the icon reads
     * the same on both, as its amber and red do (`docs/rules/ui.md`).
     */
    val connectedColour: Color,
    val markSize: Dp,
    /** The mark's opacity at the low point of its pulse. */
    val markDimAlpha: Float,
    /** One pulse of the mark, from full to dim and back, in ms. */
    val markPeriodMs: Int,
    val stripHeight: Dp,
    val stripStroke: Dp,
    /** A reading's icon beside its value, such as the sensor's battery and skin contact. */
    val readingIcon: Dp,
    /** How long the running recording's card takes to come in on Main once one is started, in ms. */
    val enterMs: Int,
)

internal val AppClinicalColors = ClinicalColors(
    alarm = Palette.AlarmRed,
    onAlarm = Palette.Black,
    warning = Palette.WarningAmber,
    onWarning = Palette.Black,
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

internal val AppAppBarSpacing = AppBarSpacing(
    edge = 4.dp,
    afterNavigation = 4.dp,
    titleStart = 16.dp,
)

internal val AppLiveStyle = LiveStyle(
    markColour = Palette.AlarmRed,
    connectedColour = Palette.SignalGreen,
    markSize = 10.dp,
    markDimAlpha = 0.2f,
    markPeriodMs = 1_000,
    stripHeight = 64.dp,
    stripStroke = 1.5.dp,
    readingIcon = 18.dp,
    enterMs = 450,
)

// The tokens travel down the composition as Material's own do. "Static" because they never change
// while the app runs, so Compose need not track who reads them. The defaults are the app's own
// values, so a component composed without [JabjotjaiTheme], as in a test, still draws.
internal val LocalClinicalColors = staticCompositionLocalOf { AppClinicalColors }
internal val LocalSignalColors = staticCompositionLocalOf { AppSignalColors }
internal val LocalSpacing = staticCompositionLocalOf { AppSpacing }
internal val LocalLiveStyle = staticCompositionLocalOf { AppLiveStyle }
internal val LocalAppBarSpacing = staticCompositionLocalOf { AppAppBarSpacing }

// Extension properties on Material's own theme object, so a screen reads the app's tokens the way
// it reads Material's: `MaterialTheme.spacing.large` beside `MaterialTheme.colorScheme.primary`.
// The receiver is there for that reading alone and is never used, which the IDE's
// UnusedReceiverParameter inspection reports; it is suppressed for each.

/** The alarm and warning colours. */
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

/** How a screen shows that a recording is live. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.liveStyle: LiveStyle
    @Composable @ReadOnlyComposable
    get() = LocalLiveStyle.current

/** Where Material's top app bar puts its parts across it. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.appBarSpacing: AppBarSpacing
    @Composable @ReadOnlyComposable
    get() = LocalAppBarSpacing.current
