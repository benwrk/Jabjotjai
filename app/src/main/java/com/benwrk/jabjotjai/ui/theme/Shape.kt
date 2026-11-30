package com.benwrk.jabjotjai.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Restrained corners (decision `0026`): 4 dp for text fields, menus and snackbars, 8 dp for
 * buttons, segmented buttons and panels, and 12 dp at most, for dialogs and sheets, where
 * Material's defaults go up to 28 dp and its Expressive ones further. Material draws buttons and
 * segmented buttons as pills whatever this scale says, so `ui/components/` gives them
 * [Shapes.small] itself.
 */
internal val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(12.dp),
    largeIncreased = RoundedCornerShape(12.dp),
    extraLargeIncreased = RoundedCornerShape(12.dp),
    extraExtraLarge = RoundedCornerShape(12.dp),
)
