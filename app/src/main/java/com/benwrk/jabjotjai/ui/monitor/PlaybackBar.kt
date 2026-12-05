package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.JUMP_NS
import com.benwrk.jabjotjai.monitor.Playback
import com.benwrk.jabjotjai.monitor.atEnd
import com.benwrk.jabjotjai.monitor.elapsedText
import com.benwrk.jabjotjai.monitor.paused
import com.benwrk.jabjotjai.monitor.positionNs
import com.benwrk.jabjotjai.monitor.speed
import com.benwrk.jabjotjai.ui.components.rememberAppVersion
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import com.benwrk.jabjotjai.ui.theme.MonitorMono
import com.benwrk.jabjotjai.ui.theme.inCells

/**
 * The recording's timeline and its controls, laid out like a video player's and kept quiet so the
 * waveforms stay what the eye goes to: a thin line across the full width, from the recording's start
 * to now, over a row of small grey controls.
 *
 * Dragging the line shows the moment under the finger, paused; letting go jumps there and plays on
 * as before the drag. The arrows either side of play jump 15 seconds back or forward. The time
 * counts back from live, or from the recording's start, and a tap switches between the two. The
 * speaker mutes or unmutes the beat beep, and the slider beside it sets its volume; dragging that
 * to nothing mutes it. The cog opens the display settings.
 *
 * A [finished] recording's line runs from its start to its end. It has no LIVE, and no speaker or
 * volume, since the beep does not follow it; its time counts from its start; and at its end, play
 * and the forward jump are off, since there is nothing after it.
 *
 * @param startNs the recording's start, or null until its header has been read, or for a finished
 *   recording until its segments have been
 * @param nowNs the real time, which moves the playhead
 * @param endNs where the line ends: now for the running recording, a finished one's last line
 * @param recordingSeconds how long the recording has run, shown under the playhead's time
 */
@Composable
fun PlaybackBar(
    playback: Playback,
    startNs: Long?,
    nowNs: Long,
    endNs: Long,
    recordingSeconds: Long?,
    settings: DisplaySettings,
    onSettings: ((DisplaySettings) -> DisplaySettings) -> Unit,
    onTogglePause: () -> Unit,
    onScrub: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onSpeed: (Float) -> Unit,
    onLive: () -> Unit,
    onJump: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    finished: Boolean = false,
) {
    val live = playback is Playback.Live
    val lengthNs = if (startNs == null) 0L else (endNs - startNs).coerceAtLeast(1L)
    val atEnd = playback.atEnd(nowNs)
    var dragging by remember { mutableStateOf<Float?>(null) }
    // The moment dragged to. A running recording's line grows under a finger held still, so where the
    // knob is comes to mean a later moment, while the screen still shows this one.
    var draggedToNs by remember { mutableStateOf<Long?>(null) }
    val positionNs = draggedToNs ?: if (live) endNs else playback.positionNs(nowNs)
    val fraction = dragging ?: if (startNs == null || live) 1f else ((positionNs - startNs).toFloat() / lengthNs).coerceIn(0f, 1f)
    val endDrag = {
        // At the line's very end it means the end itself, which for a running recording is live.
        val target = if (dragging == 1f) endNs else draggedToNs
        dragging = null
        draggedToNs = null
        if (target != null) onSeek(target)
    }
    // The slider never says a drag has finished when it leaves the screen during one, as it does when
    // the device is turned: the monitor then stayed paused in the past, out of reach of Play and LIVE
    // (the test phone, 2026-12-01, and `MonitorPlaybackTest`). So the drag ends here, where the finger was.
    val endDragNow by rememberUpdatedState(endDrag)
    LifecycleStartEffect(Unit) { onStopOrDispose { endDragNow() } }

    // Touch targets smaller than the 48 dp default, so the bar takes little height from the traces.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 32.dp) {
        Column(modifier) {
            ThinSlider(
                value = fraction,
                onValueChange = {
                    if (startNs != null) {
                        val target = startNs + (it * lengthNs).toLong()
                        dragging = it
                        draggedToNs = target
                        onScrub(target)
                    }
                },
                onValueChangeFinished = endDrag,
                enabled = startNs != null,
                active = dragging != null,
                // The line reaches the screen's edges, where a swipe in is the operating system's back
                // gesture; grabbing the knob at live there closed the monitor instead of dragging it (seen
                // 2026-11-28).
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).systemGestureExclusion(),
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                JumpButton(R.drawable.ic_jump_back, pluralStringResource(R.plurals.playback_jump_back, JUMP_SECONDS, JUMP_SECONDS), enabled = startNs != null) {
                    onJump(-JUMP_NS)
                }
                SmallIconButton(
                    icon = if (playback.paused) R.drawable.ic_play else R.drawable.ic_pause,
                    description = stringResource(if (playback.paused) R.string.playback_play else R.string.playback_pause),
                    onClick = onTogglePause,
                    enabled = !finished || (startNs != null && !(playback.paused && atEnd)),
                )
                JumpButton(
                    R.drawable.ic_jump_forward,
                    pluralStringResource(R.plurals.playback_jump_forward, JUMP_SECONDS, JUMP_SECONDS),
                    enabled = startNs != null && !live && !atEnd,
                ) {
                    onJump(JUMP_NS)
                }
                val fromStartNs = if (startNs == null) 0L else (positionNs - startNs).coerceIn(0L, lengthNs)
                val time = if (settings.timeFromStart || finished) {
                    elapsedText(fromStartNs / 1_000_000_000L)
                } else {
                    stringResource(R.string.playback_behind, elapsedText((lengthNs - fromStartNs) / 1_000_000_000L))
                }
                // The playhead's time, and under it how long the recording has run. A finished
                // recording has no live to count back from.
                Column(
                    Modifier
                        .clickable(enabled = !finished, onClickLabel = stringResource(R.string.playback_time_switch)) {
                            onSettings { it.copy(timeFromStart = !it.timeFromStart) }
                        }
                        .padding(horizontal = 8.dp),
                    // Right-aligned, so the digits line up when the time above has a minus.
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(time.inCells(TIME_CELLS), color = MonitorColors.Secondary, fontFamily = MonitorMono, style = MaterialTheme.typography.labelMedium)
                    Text(
                        elapsedText(recordingSeconds ?: 0).inCells(TIME_CELLS),
                        color = MonitorColors.Secondary.copy(alpha = 0.6f),
                        fontFamily = MonitorMono,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (!finished) LiveButton(live, onLive)
                // What is left once every control either side has its full size: the beep's speaker, its
                // volume slider, and the credit in whatever then remains. On a narrow screen the slider gives
                // way, down to none, so the controls after it are never squeezed; in portrait on the test
                // phone they were, leaving the cog a target 14 dp wide (2026-11-28).
                BoxWithConstraints(Modifier.weight(1f)) {
                    val slider = volumeSliderWidth(maxWidth)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Credit(Modifier.weight(1f))
                        if (!finished) BeepVolume(settings, onSettings, slider)
                    }
                }
                SpeedButton(playback, onSpeed)
                SmallIconButton(R.drawable.ic_settings, stringResource(R.string.display_open), onOpenSettings)
            }
        }
    }
}

/** A slider drawn as a thin line with a small dot, which grows while [active]. */
@Composable
private fun ThinSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true,
    active: Boolean = false,
    lineHeight: Dp = 3.dp,
    dot: Dp = 10.dp,
) {
    val colors = SliderDefaults.colors(
        thumbColor = MonitorColors.Text,
        activeTrackColor = MonitorColors.Text.copy(alpha = 0.75f),
        inactiveTrackColor = MonitorColors.Secondary.copy(alpha = 0.3f),
        disabledActiveTrackColor = MonitorColors.Secondary.copy(alpha = 0.3f),
        disabledInactiveTrackColor = MonitorColors.Secondary.copy(alpha = 0.3f),
    )
    // Material 3 1.5 takes a custom thumb and track only on a slider that keeps a state of its own,
    // so the state is kept here and follows [value], which the callers move as the knob is dragged.
    val state = remember { SliderState(value) }
    SideEffect { state.value = value }
    Slider(
        state = state,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        enabled = enabled,
        colors = colors,
        thumb = {
            // The slider gives the thumb its full height and draws it from the top, while the line
            // is centred; filling that height and centring the dot puts the dot on the line.
            Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(if (active) dot + 4.dp else dot).background(if (enabled) MonitorColors.Text else Color.Transparent, CircleShape))
            }
        },
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                modifier = Modifier.height(lineHeight),
                colors = colors,
                enabled = enabled,
                drawStopIndicator = null,
                thumbTrackGapSize = 0.dp,
                trackInsideCornerSize = 0.dp,
            )
        },
        modifier = modifier.height(24.dp),
    )
}

/** A small grey icon button, fainter while not [enabled], as the jump buttons are. */
@Composable
private fun SmallIconButton(icon: Int, description: String, onClick: () -> Unit, enabled: Boolean = true) {
    val tint = if (enabled) MonitorColors.Secondary else MonitorColors.Secondary.copy(alpha = 0.38f)
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(BUTTON_SIZE)) {
        Icon(painterResource(icon), contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/** The size of each of the playback bar's icon buttons. */
internal val BUTTON_SIZE = 36.dp

/** The volume slider's width when there is room for it. */
internal val VOLUME_SLIDER_WIDTH = 72.dp

/** The narrowest the volume slider is drawn; with less room the speaker shows alone. */
internal val MIN_VOLUME_SLIDER_WIDTH = 32.dp

/**
 * The volume slider's width when the speaker and the slider have [available] between them: the full
 * width where it fits, less where it does not, and null, for no slider, below the narrowest that is
 * still usable.
 */
internal fun volumeSliderWidth(available: Dp): Dp? =
    (available - BUTTON_SIZE).coerceAtMost(VOLUME_SLIDER_WIDTH).takeIf { it >= MIN_VOLUME_SLIDER_WIDTH }

/**
 * Mute and volume for the beat beep, like a video player's: the speaker mutes or unmutes, and the
 * slider, [sliderWidth] wide or left out where it is null, shows nothing while muted. Unmuting a
 * volume left near nothing brings it back to full.
 */
@Composable
private fun BeepVolume(settings: DisplaySettings, onSettings: ((DisplaySettings) -> DisplaySettings) -> Unit, sliderWidth: Dp?) {
    SmallIconButton(
        icon = if (settings.beep) R.drawable.ic_volume_on else R.drawable.ic_volume_off,
        description = stringResource(if (settings.beep) R.string.playback_beep_mute else R.string.playback_beep_unmute),
        onClick = {
            onSettings {
                if (it.beep) {
                    it.copy(beep = false)
                } else {
                    it.copy(beep = true, beepVolume = if (it.beepVolume < MIN_UNMUTED_VOLUME) 1f else it.beepVolume)
                }
            }
        },
    )
    if (sliderWidth == null) return
    val description = stringResource(R.string.playback_beep_volume)
    ThinSlider(
        value = if (settings.beep) settings.beepVolume else 0f,
        onValueChange = { volume ->
            // Dragging to nothing mutes and keeps the last volume heard, for unmuting.
            onSettings { if (volume > 0f) it.copy(beep = true, beepVolume = volume) else it.copy(beep = false) }
        },
        dot = 8.dp,
        modifier = Modifier.width(sliderWidth).semantics { contentDescription = description },
    )
}

/** The speed, and a menu of the others. Faster than 1× needs something to catch up on, so not at live. */
@Composable
private fun SpeedButton(playback: Playback, onSpeed: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            stringResource(R.string.playback_speed, plainNumber(playback.speed)).inCells(SPEED_CELLS),
            color = MonitorColors.Secondary,
            fontFamily = MonitorMono,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clickable { open = true }.padding(horizontal = 10.dp, vertical = 8.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (speed in Playback.SPEEDS) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.playback_speed, plainNumber(speed))) },
                    enabled = playback !is Playback.Live || speed <= 1f,
                    onClick = {
                        open = false
                        onSpeed(speed)
                    },
                )
            }
        }
    }
}

/** A red dot at live, as on a live video stream; grey behind it, where a tap goes back to live. */
@Composable
private fun LiveButton(live: Boolean, onLive: () -> Unit) {
    Row(
        Modifier.clickable(enabled = !live, onClick = onLive).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(if (live) MonitorColors.Alarm else MonitorColors.Secondary, CircleShape))
        Text(
            stringResource(R.string.playback_live),
            color = if (live) MonitorColors.Text else MonitorColors.Secondary,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/** The jump buttons' seconds, drawn inside their arrows. */
private const val JUMP_SECONDS = (JUMP_NS / 1_000_000_000L).toInt()

/** Below this, unmuting brings the volume back to full rather than to near silence. */
private const val MIN_UNMUTED_VOLUME = 0.1f

/** A circular arrow with the seconds it jumps inside it, as a video player draws it; grey when [enabled] is off. */
@Composable
private fun JumpButton(icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    val tint = if (enabled) MonitorColors.Secondary else MonitorColors.Secondary.copy(alpha = 0.38f)
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(BUTTON_SIZE)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
            // The arrow's circle is centred a twelfth of the icon below its middle.
            Text(
                JUMP_SECONDS.toString(),
                color = tint,
                fontSize = 7.sp,
                lineHeight = 7.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Room for the times up to 99 hours, with the minus of a time behind live, and for "0.5×". */
private const val TIME_CELLS = 9
private const val SPEED_CELLS = 4

/**
 * The credit, as one line: the app's name, its version and its author, then where it was made
 * (decision 0018). It is small and very faint, in the space between LIVE and the volume, and only
 * where it fits whole with room either side; otherwise the space stays empty. The version is read
 * from the installed app, so it is the one running.
 */
@Composable
private fun Credit(modifier: Modifier) {
    val version = rememberAppVersion()
    val text = stringResource(R.string.credit, stringResource(R.string.app_name), version)
    val style = MaterialTheme.typography.labelSmall.copy(color = MonitorColors.Secondary.copy(alpha = CREDIT_ALPHA), fontSize = CREDIT_FONT_SIZE)
    val measurer = rememberTextMeasurer()
    val width = remember(text, style) { measurer.measure(text, style).size.width }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val room = constraints.maxWidth - with(LocalDensity.current) { (CREDIT_MARGIN * 2).roundToPx() }
        if (width <= room) Text(text, style = style, maxLines = 1)
    }
}

/** How strongly the credit is drawn, against the secondary text colour. */
private const val CREDIT_ALPHA = 0.35f

/** The credit's size, smaller than the smallest of Material's label styles. */
private val CREDIT_FONT_SIZE = 9.sp

/** The least room either side of the credit. */
private val CREDIT_MARGIN = 16.dp
