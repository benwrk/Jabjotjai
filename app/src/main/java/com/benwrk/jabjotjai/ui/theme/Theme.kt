package com.benwrk.jabjotjai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/**
 * The app's one colour scheme (decision `0026`): black, with lists, sheets, menus and dialogs on
 * raised neutral greys, controls in steel blue, secondary and tertiary roles left neutral, and a
 * red for destructive actions. Dark only, whatever the device is set to, and never the
 * wallpaper's colours, so there is one scheme to design and check. Every role is set, so no
 * component falls back on Material's purple baseline.
 */
internal val AppColorScheme = darkColorScheme(
    primary = Palette.SteelBlue80,
    onPrimary = Palette.SteelBlue20,
    primaryContainer = Palette.SteelBlue30,
    onPrimaryContainer = Palette.SteelBlue90,
    inversePrimary = Palette.SteelBlue40,
    secondary = Palette.Grey80,
    onSecondary = Palette.Grey15,
    secondaryContainer = Palette.Grey23,
    onSecondaryContainer = Palette.Grey93,
    tertiary = Palette.Grey80,
    onTertiary = Palette.Grey15,
    tertiaryContainer = Palette.Grey23,
    onTertiaryContainer = Palette.Grey93,
    background = Palette.Black,
    onBackground = Palette.Grey93,
    surface = Palette.Black,
    onSurface = Palette.Grey93,
    surfaceVariant = Palette.Grey17,
    onSurfaceVariant = Palette.Grey60,
    // What a surface raised by tonal elevation is mixed with: grey, so a raised surface stays a
    // neutral grey rather than turning blue.
    surfaceTint = Palette.Grey93,
    inverseSurface = Palette.Grey90,
    inverseOnSurface = Palette.Grey13,
    error = Palette.Red65,
    onError = Palette.Red12,
    errorContainer = Palette.Red30,
    onErrorContainer = Palette.Red90,
    outline = Palette.Grey48,
    outlineVariant = Palette.Grey23,
    scrim = Palette.Black,
    surfaceBright = Palette.Grey23,
    surfaceContainer = Palette.Grey10,
    surfaceContainerHigh = Palette.Grey13,
    surfaceContainerHighest = Palette.Grey17,
    surfaceContainerLow = Palette.Grey7,
    surfaceContainerLowest = Palette.Black,
    surfaceDim = Palette.Black,
    primaryFixed = Palette.SteelBlue90,
    primaryFixedDim = Palette.SteelBlue80,
    onPrimaryFixed = Palette.SteelBlue10,
    onPrimaryFixedVariant = Palette.SteelBlue30,
    secondaryFixed = Palette.Grey90,
    secondaryFixedDim = Palette.Grey80,
    onSecondaryFixed = Palette.Grey10,
    onSecondaryFixedVariant = Palette.Grey23,
    tertiaryFixed = Palette.Grey90,
    tertiaryFixedDim = Palette.Grey80,
    onTertiaryFixed = Palette.Grey10,
    onTertiaryFixedVariant = Palette.Grey23,
)

/**
 * The design system every screen but the monitor reads (decision `0026`, `docs/rules/ui.md`):
 * [AppColorScheme], [AppShapes], [Typography] in the shipped monospaced font, Material's standard
 * motion rather than the Expressive one, and the app's own tokens, read as
 * [MaterialTheme.clinicalColors], [MaterialTheme.signalColors] and [MaterialTheme.spacing].
 */
@Composable
fun JabjotjaiTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalClinicalColors provides AppClinicalColors,
        LocalSignalColors provides AppSignalColors,
        LocalSpacing provides AppSpacing,
        LocalLiveStyle provides AppLiveStyle,
        LocalAppBarSpacing provides AppAppBarSpacing,
    ) {
        MaterialTheme(
            colorScheme = AppColorScheme,
            motionScheme = MotionScheme.standard(),
            shapes = AppShapes,
            typography = Typography,
            content = content,
        )
    }
}
