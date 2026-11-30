package com.benwrk.jabjotjai.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.benwrk.jabjotjai.R

/**
 * Why a control cannot be used now (`docs/rules/ui.md`). The control stays in view, drawn with the
 * disabled colours Material gives that control, but it is not disabled: a disabled Compose control
 * receives no taps, and this one's tap runs [explain] in place of its action. A screen reader hears
 * [heard] as its state, which says that it is unavailable and why.
 */
class Unavailable(val heard: String, val explain: () -> Unit)

/** Unavailable for [reason]: heard as "Unavailable." and the reason, and tapped, passes it to [show]. */
@Composable
fun unavailableBecause(reason: String, show: (String) -> Unit): Unavailable =
    Unavailable(stringResource(R.string.unavailable_because, reason)) { show(reason) }

/** Gives a screen reader [unavailable]'s state in place of the control's own. */
internal fun Modifier.heardAs(unavailable: Unavailable?): Modifier =
    if (unavailable == null) this else semantics { stateDescription = unavailable.heard }
