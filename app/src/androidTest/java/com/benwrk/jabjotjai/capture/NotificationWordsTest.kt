package com.benwrk.jabjotjai.capture

import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.recordings.RECORDED_STREAMS
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date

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
        val waiting = NotificationWords("Waiting for the sensor", "Put the strap on to start recording", bpm = null)
        assertEquals(waiting, content.copy(waiting = true).words(context))
        // As the notification is posted when a recording starts.
        assertEquals(waiting, NotificationContent.STARTING.words(context))
        val left = Formatter.formatShortFileSize(context, 500_000_000)
        assertEquals(
            "$left left on this device · Put the strap on to start recording",
            content.copy(waiting = true, spaceLeftBytes = 500_000_000).words(context).text,
        )
    }

    @Test
    fun withTheDevicesBluetoothOffItSaysToTurnItOnInPlaceOfTheReadingsAndOfPuttingTheStrapOn() {
        val off = NotificationWords("Waiting for the sensor", "Turn on Bluetooth to record", bpm = null)
        assertEquals(off, content.copy(bluetoothOff = true).words(context))
        assertEquals(off, content.copy(waiting = true, bluetoothOff = true).words(context))
        assertEquals(off, content.copy(bluetoothOff = true).wordsOnLockScreen(context, lengthMs = 60_000))
        assertEquals(
            "Waiting for the sensor: Bluetooth is off on this device, turn it on",
            context.getString(content.copy(bluetoothOff = true).inPlaceOfReadings),
        )
    }

    @Test
    fun onALockScreenThatHidesTheHeartRateItSaysOnlyThatARecordingRunsAndForHowLong() {
        fun onLockScreen(lengthMs: Long?) = content.copy(spaceLeftBytes = 500_000_000).wordsOnLockScreen(context, lengthMs)
        val minuteMs = 60_000L
        assertEquals(NotificationWords("Recording for 2h15m", text = null, bpm = null), onLockScreen(135 * minuteMs + 59_999))
        assertEquals("Recording for 1m", onLockScreen(minuteMs).title)
        // In its first minute, and while it is not known when the recording started.
        assertEquals("Recording", onLockScreen(minuteMs - 1).title)
        assertEquals("Recording", onLockScreen(null).title)
        // Nothing is being recorded while it waits, which the lock screen says too.
        assertEquals("Waiting for the sensor", content.copy(waiting = true).wordsOnLockScreen(context, 135 * minuteMs).title)
    }

    /**
     * Which streams have been missing for a minute comes before the readings, named, with since when
     * (decision `0078`), and all three are said as nothing recorded, as the notice says it.
     */
    @Test
    fun aMissingStreamIsNamedBeforeTheReadings() {
        val sinceWallMs = 1_795_766_523_219L
        val time = DateFormat.getTimeFormat(context).format(Date(sinceWallMs))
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
