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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.benwrk.jabjotjai.ui.components.SettingsNotOpened
import com.benwrk.jabjotjai.ui.components.TonalActionButton
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Main's warning that the device is running out of space for recordings, before one starts
 * (`docs/spec.md` `space-warning`): what is left, under [DiskSpace.WARN_BEFORE_START_BYTES].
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
 * The space left where recordings are kept, as Main says it while nothing records (`docs/spec.md`
 * `space-warning`): what [look] found the last time it looked, off the main thread; null before the first look
 * answers, while a recording runs, and where the operating system could not tell.
 *
 * @param look the bytes left, as [DiskSpace.allocatableBytes] gives them
 */
internal class SpaceLeft(private val look: () -> Long?) {
    private val mutableFreeBytes = MutableStateFlow<Long?>(null)
    val freeBytes: StateFlow<Long?> = mutableFreeBytes.asStateFlow()

    /** Looks again, off the main thread, and gives what it found. */
    suspend fun lookAgain(): Long? = withContext(Dispatchers.IO) { look() }.also { mutableFreeBytes.value = it }

    /** Forgets the last look, while a recording runs and the capture service looks instead. */
    fun forget() {
        mutableFreeBytes.value = null
    }

    /**
     * Resumes by [resume] once the space has been looked at again, unless the device is then too full to
     * resume in, when [tooFull] says so instead (decisions `0081` and `0099`), as the notice's Resume
     * does. The offer shows Resume unavailable by the last look, which a tap can come before: until the
     * first look answers there is none, and Resume shows as available whatever the space.
     */
    suspend fun resumeIfRoom(resume: () -> Unit, tooFull: suspend () -> Unit) {
        if (DiskSpace.tooFullToResume(lookAgain())) tooFull() else resume()
    }
}

/**
 * [SpaceLeft] for Main, looked at whenever nothing is recording, as [listed], the list, is read again,
 * and each time the screen comes back to the front, as from freeing space in another app or on the
 * operating system's screen for it (decision `0099`). Nothing looked again then, and Resume stayed
 * unavailable as too full after space was freed elsewhere.
 */
@Composable
internal fun rememberSpaceLeft(nothingRecording: Boolean, listed: Any?, look: () -> Long?): SpaceLeft {
    val space = remember { SpaceLeft(look) }
    var looks by remember { mutableIntStateOf(0) }
    OnComingBack { looks++ }
    LaunchedEffect(nothingRecording, listed, looks) { if (nothingRecording) space.lookAgain() else space.forget() }
    return space
}

/**
 * The warning in a panel titled in amber, as a warning: the space left, about how many hours of
 * recording it holds, or that it holds less than an hour, what emptying the bin would free when the
 * bin holds anything, and the operating system's screen for freeing space, tonal, since New recording
 * stays the screen's main action. Coming back from that screen is coming back to the front, when Main
 * looks again (see [rememberSpaceLeft]).
 */
@Composable
internal fun SpaceWarningPanel(warning: SpaceWarning, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val spacing = MaterialTheme.spacing
    // Started for a result, so that the user sees which app asks (see [DiskSpace.freeUpSpace]); the result
    // itself says nothing Main needs.
    val freeUp = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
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
                    SettingsNotOpened.happened()
                }
            },
            modifier = Modifier.padding(top = spacing.medium),
        )
    }
}

private const val HOUR_MS = 3_600_000L
private const val TAG = "SpaceWarning"
