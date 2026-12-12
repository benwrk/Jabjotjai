package com.benwrk.jabjotjai.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * A snackbar's words, [message], with [spoken], what a screen reader hears for them, where the two differ, as
 * where they hold a length: "2h15m08s" can be read as metres (`docs/rules/ui.md`). Show it in an
 * [AppSnackbarHost].
 */
class SpokenSnackbar(
    override val message: String,
    val spoken: String,
    override val actionLabel: String? = null,
    override val duration: SnackbarDuration = if (actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Long,
) : SnackbarVisuals {
    override val withDismissAction: Boolean get() = false
}

/**
 * Material's snackbar host, whose snackbar gives a screen reader a [SpokenSnackbar]'s spoken words in place of
 * its message, and is otherwise Material's own.
 */
@Composable
fun AppSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        val visuals = data.visuals
        if (visuals !is SpokenSnackbar) {
            Snackbar(data)
            return@SnackbarHost
        }
        // As Material's `Snackbar(snackbarData)` draws one, but for what its message says to a screen reader
        // (material3 1.5.0 source, read 2026-12-12).
        Snackbar(
            modifier = Modifier.padding(SNACKBAR_MARGIN),
            action = visuals.actionLabel?.let { label ->
                {
                    TextButton(onClick = data::performAction, colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)) {
                        Text(label)
                    }
                }
            },
        ) { Text(visuals.message, Modifier.semantics { contentDescription = visuals.spoken }) }
    }
}

/** Material's margin around a snackbar it draws from its data, which [AppSnackbarHost] keeps for one it draws itself. */
private val SNACKBAR_MARGIN = 12.dp
