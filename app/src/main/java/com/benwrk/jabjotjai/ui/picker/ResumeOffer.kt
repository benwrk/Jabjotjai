package com.benwrk.jabjotjai.ui.picker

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
import com.benwrk.jabjotjai.capture.Recovery
import com.benwrk.jabjotjai.capture.StopCause
import com.benwrk.jabjotjai.capture.UncleanEnd
import com.benwrk.jabjotjai.ui.components.FilledActionButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.SENSOR_MARK
import com.benwrk.jabjotjai.ui.components.SensorName
import com.benwrk.jabjotjai.ui.components.TextActionButton
import com.benwrk.jabjotjai.ui.components.Unavailable
import com.benwrk.jabjotjai.ui.components.askToRunUnrestricted
import com.benwrk.jabjotjai.ui.components.sensorInlineContent
import com.benwrk.jabjotjai.ui.components.withSensor
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing
import java.time.LocalDate

/**
 * Offers to resume a recording that Stop did not end, when nothing resumed it by itself: after Force
 * stop or removal from Recents, a stopped device user, a crash, a restart the operating system refused
 * (decision `0013`), or an end the app wrote itself, for an error or its service being stopped
 * (decision `0058`). Resuming starts a new segment that names the stopped one as the one it continues.
 *
 * A panel titled in amber, as a warning, whose Resume is Main's filled button while it shows.
 * With [onBattery], it also says battery optimisation may have caused the stop, and offers the
 * request to let the app run unrestricted (`docs/spec.md` `battery-suggestion`): [onBattery] is called
 * when that is tapped, before the request opens. With [noSpace], the device is too full to resume in
 * (decision `0081`): the panel says that space must be freed first, and Resume is unavailable, saying
 * so when tapped.
 *
 * The day the recording stopped is named as seen from [today], Main's, which follows the date while
 * Main shows, so an offer left on screen overnight says "yesterday" by the morning.
 */
@Composable
fun ResumeOffer(
    unclean: UncleanEnd,
    today: LocalDate,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onBattery: (() -> Unit)? = null,
    noSpace: Unavailable? = null,
) {
    // With its day, since the offer can come the morning after a recording stopped in the night.
    val context = LocalContext.current
    val stoppedAt = unclean.capturedUntilWallMs?.let { RecordingText.moment(context, it, today) }
    // No else branch: a new cause does not compile until it is given its wording here.
    val why = stringResource(
        when (unclean.cause) {
            StopCause.OPERATING_SYSTEM -> R.string.resume_why_operating_system
            StopCause.UPDATED -> R.string.resume_why_updated
            StopCause.FORCE_STOPPED -> R.string.resume_why_force_stopped
            StopCause.DEVICE_USER_STOPPED -> R.string.resume_why_device_user_stopped
            StopCause.PERMISSION_CHANGED -> R.string.resume_why_permission_changed
            StopCause.PUT_TO_SLEEP -> R.string.resume_why_put_to_sleep
            StopCause.CRASHED -> R.string.resume_why_crashed
            StopCause.CAPTURING_FAILED -> R.string.resume_why_capturing_failed
            StopCause.SERVICE_STOPPED -> R.string.resume_why_service_stopped
            // As the stop's notice and the recording's row word it.
            StopCause.UNKNOWN -> R.string.ending_unknown
        },
    )
    val spacing = MaterialTheme.spacing
    Panel(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.resume_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.clinicalColors.warning)
        // The sensor as its icon and id, as everywhere, heard as its whole name.
        val sensor = SensorName.of(unclean.running.sensorName)
        Text(
            withSensor(
                if (stoppedAt != null) {
                    stringResource(R.string.resume_body_when, SENSOR_MARK, stoppedAt, why)
                } else {
                    stringResource(R.string.resume_body, SENSOR_MARK, why)
                },
                sensor,
                sensor.spokenKind(stringResource(R.string.sensor_spoken)),
            ),
            modifier = Modifier.padding(top = spacing.small),
            inlineContent = sensorInlineContent(),
        )
        if (onBattery != null) {
            Text(stringResource(R.string.battery_in_offer), modifier = Modifier.padding(top = spacing.small))
            TextActionButton(stringResource(R.string.battery_run_unrestricted), onClick = {
                onBattery()
                askToRunUnrestricted(context)
            })
        }
        if (noSpace != null) Text(stringResource(R.string.resume_no_space), modifier = Modifier.padding(top = spacing.small))
        // A row that wraps, so both buttons stay whole where they do not fit side by side, as in a window
        // 229 dp wide: in a plain row Resume took its full width and Dismiss broke inside the word.
        FlowRow(
            Modifier.padding(top = spacing.medium),
            horizontalArrangement = Arrangement.spacedBy(spacing.small),
            verticalArrangement = Arrangement.spacedBy(spacing.small),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            FilledActionButton(stringResource(R.string.resume_resume), onClick = onResume, unavailable = noSpace)
            TextActionButton(stringResource(R.string.resume_dismiss), onClick = onDismiss)
        }
    }
}

/**
 * Whether the card for [failed] says that space must be freed first: only where the note of how the
 * recording ended could not be written, on a device [tooFull] to resume in (decision `0081`). A file or
 * a note that could not be read is no matter of space: said whatever had failed, freeing space brought
 * no offer, and the sentence went with it.
 */
fun freeSpaceFirst(failed: Recovery.Failed, tooFull: Boolean): Boolean = tooFull && failed.noteUnwritten

/**
 * Says that whether the last recording ended could not be told, with [message] saying why: a
 * technical fault, titled in amber as the offer is (decision `0043`). Dismissing forgets its last
 * segment, as dismissing the offer to resume does; until then each opening looks again. With
 * [noSpace], as when the device is too full to write the note of how it ended ([freeSpaceFirst]), it
 * says that space must be freed first, after which the offer to resume can come (decision `0081`).
 */
@Composable
fun RecoveryFailure(message: String, onDismiss: () -> Unit, modifier: Modifier = Modifier, noSpace: Boolean = false) {
    val spacing = MaterialTheme.spacing
    Panel(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.recovery_failed_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.clinicalColors.warning)
        Text(stringResource(R.string.recovery_failed_body, message), modifier = Modifier.padding(top = spacing.small))
        if (noSpace) Text(stringResource(R.string.recovery_failed_no_space), modifier = Modifier.padding(top = spacing.small))
        TextActionButton(stringResource(R.string.resume_dismiss), onClick = onDismiss, modifier = Modifier.padding(top = spacing.small))
    }
}
