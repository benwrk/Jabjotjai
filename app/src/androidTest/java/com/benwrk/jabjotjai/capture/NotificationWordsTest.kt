package com.benwrk.jabjotjai.capture

import android.text.format.Formatter
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.raw.RECORDED_STREAMS
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How the recording's notification words what Main's card for the running recording shows. On a
 * device, since the words are the app's resources.
 */
@RunWith(AndroidJUnit4::class)
class NotificationWordsTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val content = NotificationContent(
        bpm = 72,
        rrMs = 830,
        contact = true,
        connection = RawEvents.CONNECTED,
        dropouts = 2,
        batteryPercentage = 90,
        readFailed = false,
    )

    @Test
    fun eachConnectionStateIsWordedAsTheCardWordsIt() {
        val wordings = mapOf(
            null to "Waiting for the sensor",
            RawEvents.CONNECTING to "Connecting",
            RawEvents.CONNECTED to "Connected",
            RawEvents.DISCONNECTED to "Disconnected",
        )
        for ((connection, wording) in wordings) {
            val inState = content.copy(connection = connection)
            assertEquals("72 bpm · RR 830 ms · $wording", inState.words(context).title)
            // What a screen reader hears for the card's icon.
            assertEquals(wording, inState.connectionText(context.resources))
        }
    }

    @Test
    fun theReadingsAreWordedAndADashStandsForWhatIsNotKnown() {
        assertEquals(NotificationWords("72 bpm · RR 830 ms · Connected", "Dropouts 2 · Battery 90% · Contact OK", bpm = 72), content.words(context))
        assertEquals("Dropouts 2 · Battery 90% · Contact OFF", content.copy(contact = false).words(context).text)
        val unknown = content.copy(bpm = null, rrMs = null, contact = null, dropouts = 0, batteryPercentage = null)
        assertEquals(NotificationWords("— bpm · Connected", "Dropouts 0 · Contact —", bpm = null), unknown.words(context))
    }

    @Test
    fun whileWaitingForTheSensorItSaysSoAndWhatToDoInPlaceOfTheReadings() {
        val waiting = NotificationWords("Waiting for the sensor", "Put the strap on, electrodes moistened", bpm = null)
        assertEquals(waiting, content.copy(waiting = true).words(context))
        // As the notification is posted when a recording starts.
        assertEquals(waiting, NotificationContent.STARTING.words(context))
        val left = Formatter.formatShortFileSize(context, 500_000_000)
        assertEquals(
            "$left left on this device · Put the strap on, electrodes moistened",
            content.copy(waiting = true, spaceLeftBytes = 500_000_000).words(context).text,
        )
    }

    /**
     * While it waits for its sensor, the notification says what Main's card and the monitor say in place of the
     * readings, its title and its text read as one: it said "Put the strap on to start recording" and "Turn on
     * Bluetooth to record" where they said "put the strap on, electrodes moistened" and "Bluetooth is off on this
     * device, turn it on".
     */
    @Test
    fun whileItWaitsItSaysWhatMainAndTheMonitorSay() {
        for (waiting in listOf(content.copy(waiting = true), content.copy(waiting = true, bluetoothOff = true))) {
            val words = waiting.words(context)
            // But for the capital that starts the notification's text.
            assertEquals(context.getString(waiting.inPlaceOfReadings).lowercase(), "${words.title}: ${words.text}".lowercase())
        }
    }

    @Test
    fun withTheDevicesBluetoothOffItSaysToTurnItOnInPlaceOfTheReadingsAndOfPuttingTheStrapOn() {
        val off = NotificationWords("Waiting for the sensor", "Bluetooth is off on this device, turn it on", bpm = null)
        assertEquals(off, content.copy(bluetoothOff = true).words(context))
        assertEquals(off, content.copy(waiting = true, bluetoothOff = true).words(context))
        assertEquals(off, content.copy(bluetoothOff = true, runningFor = RunningFor(60_000, toTheSecond = true)).wordsOnLockScreen(context))
        assertEquals(
            "Waiting for the sensor: Bluetooth is off on this device, turn it on",
            context.getString(content.copy(bluetoothOff = true).inPlaceOfReadings),
        )
    }

    /**
     * How long the recording has run comes after what most needs doing and before the readings
     * (decision `0085`): to the second while the screen is on, its zeros kept as it counts up, and in
     * whole minutes while it is off. It used to be left out of the notification but on a lock screen that
     * hides the heart rate.
     */
    @Test
    fun howLongTheRecordingHasRunComesBeforeTheReadings() {
        val minuteMs = 60_000L
        fun text(screenOn: Boolean, lengthMs: Long) = content.copy(runningFor = RunningFor.of(lengthMs, screenOn)).words(context).text
        assertEquals("2h15m08s · Dropouts 2 · Battery 90% · Contact OK", text(screenOn = true, 135 * minuteMs + 8_999))
        assertEquals("2h15m00s · Dropouts 2 · Battery 90% · Contact OK", text(screenOn = true, 135 * minuteMs))
        assertEquals("2h15m · Dropouts 2 · Battery 90% · Contact OK", text(screenOn = false, 135 * minuteMs + 59_999))
        // With the screen off, nothing in its first minute; with it on, its seconds.
        assertEquals("Dropouts 2 · Battery 90% · Contact OK", text(screenOn = false, minuteMs - 1))
        assertEquals("59s · Dropouts 2 · Battery 90% · Contact OK", text(screenOn = true, minuteMs - 1))

        val left = Formatter.formatShortFileSize(context, 500_000_000)
        assertEquals(
            "$left left on this device · 2h15m08s · Cannot read the recording",
            content.copy(
                readFailed = true,
                spaceLeftBytes = 500_000_000,
                runningFor = RunningFor.of(135 * minuteMs + 8_000, screenOn = true),
            ).words(context).text,
        )
        // Nothing is being recorded while it waits for its sensor, so it says that alone.
        assertEquals(
            "Put the strap on, electrodes moistened",
            content.copy(waiting = true, runningFor = RunningFor.of(135 * minuteMs, screenOn = true)).words(context).text,
        )
    }

    @Test
    fun onALockScreenThatHidesTheHeartRateItSaysOnlyThatARecordingRunsAndForHowLong() {
        fun onLockScreen(runningFor: RunningFor?) = content.copy(spaceLeftBytes = 500_000_000, runningFor = runningFor).wordsOnLockScreen(context)
        val minuteMs = 60_000L
        // With the screen off, in whole minutes, as before decision `0085`.
        assertEquals(NotificationWords("Recording for 2h15m", text = null, bpm = null), onLockScreen(RunningFor.of(135 * minuteMs + 59_999, screenOn = false)))
        assertEquals("Recording for 1m", onLockScreen(RunningFor.of(minuteMs, screenOn = false)).title)
        // With the lock screen shown and the screen on, to the second, as anywhere else in the notification.
        assertEquals("Recording for 2h15m08s", onLockScreen(RunningFor.of(135 * minuteMs + 8_999, screenOn = true)).title)
        assertEquals("Recording for 59s", onLockScreen(RunningFor.of(minuteMs - 1, screenOn = true)).title)
        // In its first minute with the screen off, and while it is not known when the recording started.
        assertEquals("Recording", onLockScreen(RunningFor.of(minuteMs - 1, screenOn = false)).title)
        assertEquals("Recording", onLockScreen(null).title)
        // Nothing is being recorded while it waits, which the lock screen says too.
        assertEquals(
            "Waiting for the sensor",
            content.copy(waiting = true, runningFor = RunningFor.of(135 * minuteMs, screenOn = false)).wordsOnLockScreen(context).title,
        )
    }

    /**
     * Which streams have been missing for a minute comes before the readings, named, with since when
     * (decision `0078`), and all three are said as nothing recorded, as the notice says it.
     */
    @Test
    fun aMissingStreamIsNamedBeforeTheReadings() {
        val sinceWallMs = 1_795_766_523_219L
        // As the app writes it: one word, a 12-hour time's space a no-break one (decision 0132).
        val time = RecordingText.time(context, sinceWallMs)
        val noEcg = content.copy(missingStreams = setOf(RawStreams.ECG), missingSinceWallMs = sinceWallMs)
        assertEquals("No ECG since $time · Dropouts 2 · Battery 90% · Contact OK", noEcg.words(context).text)
        assertEquals("No ECG since $time", noEcg.missingText(context))
        assertEquals("No ECG or motion since $time", noEcg.copy(missingStreams = setOf(RawStreams.ACC, RawStreams.ECG)).missingText(context))
        assertEquals("Nothing recorded since $time", noEcg.copy(missingStreams = RECORDED_STREAMS).missingText(context))
        assertEquals(null, content.missingText(context))
    }

    @Test
    fun whatMostNeedsDoingComesFirstAndAFileThatCannotBeReadShowsNoHeartRateInItsIcon() {
        val left = Formatter.formatShortFileSize(context, 500_000_000)
        assertEquals("$left left on this device · Dropouts 2 · Battery 90% · Contact OK", content.copy(spaceLeftBytes = 500_000_000).words(context).text)
        val unread = content.copy(readFailed = true, spaceLeftBytes = 500_000_000).words(context)
        assertEquals("$left left on this device · Cannot read the recording", unread.text)
        assertEquals(null, unread.bpm)
    }
}
