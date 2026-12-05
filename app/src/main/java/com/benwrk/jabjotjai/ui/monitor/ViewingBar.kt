package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import java.util.Date

/**
 * The bar across the top of the monitor while it plays back a finished recording, naming it by
 * the date and time it started in the device's formats ("Viewing 28 Nov 2026, 04:51"), so it is
 * never taken for live (`docs/spec.md` 0.8 item 11). Back returns to the recording's page. If part
 * of the recording could not be read, it says so here too, whichever rows the chart shows, so the
 * time that part would have filled never passes for a quiet one: [unreadable] segments, and
 * [unreadableLines] lines in those read, which leave a blank where nothing says a gap. What does not
 * fit beside Back on one line takes another.
 */
@Composable
internal fun ViewingBar(startWallMs: Long, unreadable: Int, onBack: () -> Unit, modifier: Modifier = Modifier, unreadableLines: Int = 0) {
    val context = LocalContext.current
    val timeSettings = rememberTimeSettings()
    val (date, time) = remember(context, startWallMs, timeSettings) {
        // Without the marks that would turn the date round in the monitor's left-to-right line (see MonitorText).
        RecordingText.date(context, startWallMs).withoutDirectionMarks() to RecordingText.time(context, startWallMs).withoutDirectionMarks()
    }
    val title = stringResource(R.string.monitor_viewing, date, time)
    Row(modifier.fillMaxWidth().background(MonitorColors.Viewing).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        // As tall as every other target on the monitor's bars: Material keeps 48 dp clear around a text button,
        // but the button itself is 40 dp tall.
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = TARGET_SIZE)) { Text(stringResource(R.string.back), color = MonitorColors.Text) }
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(title, color = MonitorColors.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(end = 12.dp))
            if (unreadable > 0) {
                Text(
                    pluralStringResource(R.plurals.monitor_trend_unreadable, unreadable, unreadable),
                    color = MonitorColors.Warning,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
            if (unreadableLines > 0) {
                Text(
                    pluralStringResource(R.plurals.monitor_lines_unreadable, unreadableLines, unreadableLines),
                    color = MonitorColors.Warning,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/**
 * Across the top of the running recording's chart while it shows the past, so the past is never
 * taken for live (decision `0062`): REPLAY, the playhead's time of day, [playheadWallMs], in the
 * device's format, and how far behind live it is, [behindMs]; and Go to live, which a tap anywhere on
 * it does, [onLive]. In the steel blue of the viewer's bar, which on the monitor means that what it
 * shows is not live. What does not fit beside Go to live on one line takes another.
 */
@Composable
internal fun ReplayBanner(playheadWallMs: Long?, behindMs: Long, onLive: () -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    val timeFormat = rememberReadoutTimeFormat(milliseconds = false)
    val time = playheadWallMs?.let { timeFormat.format(Date(it)) } ?: stringResource(R.string.monitor_no_value)
    val spoken = stringResource(R.string.spoken_replay, time, Durations.spoken(resources, behindMs))
    Box(
        modifier
            .fillMaxWidth()
            .background(MonitorColors.Viewing)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.playback_go_live), onClick = onLive)
            .semantics { contentDescription = spoken }
            .heightIn(min = TARGET_SIZE)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Said in words by the description, so a screen reader is not given the digits too. Cleared
        // around the words, not on each, so a test still finds them where they are drawn.
        Row(Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.monitor_replay),
                    color = MonitorColors.Text,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Text(
                    stringResource(R.string.monitor_replay_at, time, Durations.short(resources, behindMs)),
                    color = MonitorColors.Text,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
            Text(stringResource(R.string.playback_go_live), color = MonitorColors.Text, style = MaterialTheme.typography.labelLarge, softWrap = false)
        }
    }
}

/**
 * How far reading a finished recording's segments has got, before it can be shown: a bar and a
 * percentage, on a backing of its own, since it is drawn over the chart and may fall on a row's label.
 */
@Composable
internal fun ViewingProgress(fraction: Float, modifier: Modifier = Modifier) {
    Column(
        modifier.background(MonitorColors.Background, RoundedCornerShape(8.dp)).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.monitor_viewing_reading, (fraction * 100).toInt()),
            color = MonitorColors.Secondary,
            style = MaterialTheme.typography.labelMedium,
        )
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.padding(top = 6.dp).width(240.dp),
            color = MonitorColors.Text,
            trackColor = MonitorColors.Divider,
        )
    }
}
