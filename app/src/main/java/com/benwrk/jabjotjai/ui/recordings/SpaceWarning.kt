package com.benwrk.jabjotjai.ui.recordings

import android.content.ActivityNotFoundException
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.DiskSpace
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.TonalActionButton
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * Main's warning that the device is running out of space for recordings, before one starts
 * (`docs/spec.md` 0.12 item 6): what is left, under [DiskSpace.WARN_BEFORE_START_BYTES].
 *
 * @param freeBytes the space left, or null if it could not be told, when nothing is said
 * @param binBytes what the recordings in the bin take, which emptying it would free
 */
class SpaceWarning(val freeBytes: Long, val binBytes: Long) {
    /**
     * About how long a recording the space would hold, at about what an hour takes, in whole hours, an
     * estimate not to be read to the minute; null under an hour, which whole hours would write as none.
     */
    val holdsMs: Long? get() = (freeBytes / DiskSpace.BYTES_PER_HOUR * HOUR_MS).takeIf { it > 0 }

    companion object {
        fun of(freeBytes: Long?, binBytes: Long): SpaceWarning? =
            freeBytes?.takeIf { it < DiskSpace.WARN_BEFORE_START_BYTES }?.let { SpaceWarning(it, binBytes) }
    }
}

/**
 * The warning in a panel titled in amber, as a warning: the space left, about how many hours of
 * recording it holds, or that it holds less than an hour, what emptying the bin would free when the
 * bin holds anything, and the operating system's screen for freeing space, tonal, since New recording
 * stays the screen's main action. [onReturned] is called on coming back from that screen, whatever it
 * freed, to look again.
 */
@Composable
internal fun SpaceWarningPanel(warning: SpaceWarning, onReturned: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val spacing = MaterialTheme.spacing
    val freeUp = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onReturned() }
    val size = RecordingText.size(context, warning.freeBytes)
    val holdsMs = warning.holdsMs

    // As shown, and as a screen reader says it, a length in words (`docs/rules/ui.md`).
    fun body(length: (Long) -> String) = if (holdsMs != null) {
        resources.getString(R.string.main_space_body, size, length(holdsMs))
    } else {
        resources.getString(R.string.main_space_body_under_hour, size, length(HOUR_MS))
    }
    val spoken = body { Durations.spoken(resources, it) }
    Panel(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.main_space_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.clinicalColors.warning)
        Text(
            body { Durations.short(resources, it) },
            modifier = Modifier.padding(top = spacing.small).semantics { contentDescription = spoken },
        )
        if (warning.binBytes > 0) {
            Text(stringResource(R.string.main_space_bin, RecordingText.size(context, warning.binBytes)), modifier = Modifier.padding(top = spacing.small))
        }
        TonalActionButton(
            stringResource(R.string.main_space_free_up),
            onClick = {
                try {
                    freeUp.launch(DiskSpace.freeUpSpace(context))
                } catch (e: ActivityNotFoundException) {
                    Log.w(TAG, "no screen to free space", e)
                }
            },
            modifier = Modifier.padding(top = spacing.medium),
        )
    }
}

private const val HOUR_MS = 3_600_000L
private const val TAG = "SpaceWarning"
