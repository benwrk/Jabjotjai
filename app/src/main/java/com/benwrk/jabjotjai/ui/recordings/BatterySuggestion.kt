package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.StopCause
import com.benwrk.jabjotjai.capture.UncleanEnd
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.SegmentEnding
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.TextActionButton
import com.benwrk.jabjotjai.ui.components.TonalActionButton
import com.benwrk.jabjotjai.ui.components.askToRunUnrestricted
import com.benwrk.jabjotjai.ui.theme.spacing
import java.time.LocalDate

/**
 * Main's suggestion to let the app run unrestricted while battery optimisation is on
 * (`docs/spec.md` 0.11 item 5, decisions `0040` and `0041`): once, the first time Main opens, and
 * again after the app is stopped during a recording by the operating system or for a cause unknown.
 */
sealed interface BatterySuggestion {
    /** Never answered yet. */
    data object FirstRun : BatterySuggestion

    /** The app was stopped during a recording at [stoppedWallMs], noted after the last answer. */
    data class AfterStop(val stoppedWallMs: Long) : BatterySuggestion

    companion object {
        /**
         * What to suggest, if anything: nothing while battery optimisation is off ([optimised] false);
         * [FirstRun] until the user has answered once, at [answeredWallMs]; then [AfterStop] for the
         * latest segment of [recordings] that battery optimisation may have ended, on a device that
         * last started up at [bootWallMs] (see [batteryMayBeWhy]), noted after that answer.
         */
        fun of(recordings: List<Recording>, optimised: Boolean, answeredWallMs: Long?, bootWallMs: Long): BatterySuggestion? {
            if (!optimised) return null
            if (answeredWallMs == null) return FirstRun
            val stopped = recordings.asSequence().flatMap { it.segments }.filter { segment ->
                val ending = segment.ending
                ending is SegmentEnding.Noted && ending.note.notedWallMs > answeredWallMs && ending.note.batteryMayBeWhy(bootWallMs)
            }.maxOfOrNull { it.lastWallMs } ?: return null
            return AfterStop(stopped)
        }
    }
}

/**
 * Whether battery optimisation may be why the app was stopped, as this note has it, on a device that
 * last started up at [bootWallMs] on the wall clock: the operating system stopped it, or the cause is
 * not known. Not when it was force-stopped or removed from Recents, its device user was stopped, it
 * was updated or it crashed.
 *
 * Nor when the device restarted. A restart leaves no record of the process's exit, as seen on the test
 * phone on 2026-12-01, so a stop without one, on a device that has started up since the segment's last
 * line, is taken for the restart's, however many times it has started up since.
 */
fun EndingNote.batteryMayBeWhy(bootWallMs: Long): Boolean = when (StopCause.of(exit)) {
    StopCause.OPERATING_SYSTEM -> true
    StopCause.UNKNOWN -> exit != null || lastLine == null || lastLine.wallMs >= bootWallMs
    else -> false
}

/**
 * Whether battery optimisation may be why this recording stopped, as its note has it
 * ([EndingNote.batteryMayBeWhy]). Never for one the app ended itself, which says why: its note is only
 * made from its `end` record, with no exit in it, so it would read as a stop of unknown cause.
 */
fun UncleanEnd.batteryMayBeWhy(bootWallMs: Long): Boolean = running.endReason == null && note.batteryMayBeWhy(bootWallMs)

/**
 * The suggestion in a panel above Main's start or running recording: what battery optimisation may
 * do, or that it may be why the app was stopped, then the request (decision `0017`), tonal, since
 * New recording or Resume stays the screen's main action, and Not now. Either answers it ([onAnswer]).
 * The day of a stop is named as seen from [today], Main's, as the offer to resume names it.
 */
@Composable
internal fun BatterySuggestionPanel(suggestion: BatterySuggestion, today: LocalDate, onAnswer: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val spacing = MaterialTheme.spacing
    val body = when (suggestion) {
        BatterySuggestion.FirstRun -> stringResource(R.string.battery_first_run)
        is BatterySuggestion.AfterStop -> stringResource(R.string.battery_after_stop, RecordingText.moment(context, suggestion.stoppedWallMs, today))
    }
    Panel(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.battery_title), style = MaterialTheme.typography.titleMedium)
        Text(body, modifier = Modifier.padding(top = spacing.small))
        // A row that wraps, so both buttons stay whole at a large font size: in a plain row the first
        // took its full width and left Not now a column of letters, then none.
        FlowRow(
            Modifier.padding(top = spacing.medium),
            horizontalArrangement = Arrangement.spacedBy(spacing.small),
            verticalArrangement = Arrangement.spacedBy(spacing.small),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            TonalActionButton(stringResource(R.string.battery_run_unrestricted), onClick = {
                onAnswer()
                askToRunUnrestricted(context)
            })
            TextActionButton(stringResource(R.string.battery_not_now), onClick = onAnswer)
        }
    }
}
