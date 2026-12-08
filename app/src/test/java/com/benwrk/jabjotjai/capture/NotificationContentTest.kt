package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.EarlierDropouts
import com.benwrk.jabjotjai.monitor.HR_STALE_NS
import com.benwrk.jabjotjai.monitor.MonitorModel
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.dropoutGoingOnAt
import com.benwrk.jabjotjai.monitor.dropoutsLostNs
import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.Dropouts
import com.benwrk.jabjotjai.recordings.RECORDED_STREAMS
import com.benwrk.jabjotjai.recordings.RecordingDropouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationContentTest {

    private val second = 1_000_000_000L
    private val startMonoNs = 100 * second

    /**
     * A segment that started at [startMonoNs], connected, reported battery, and sent one heart rate a second
     * later, with [contact] as [contactSupported] says.
     */
    private val header = HeaderRecord(
        schema = RAW_SCHEMA,
        segment = "20261127T120000Z-0000",
        app = "0.1.0 (1000)",
        sdk = "9.0.0",
        device = Device(make = "samsung", model = "SM-S931B", android = "17", api = 37),
        start = Stamp(wallMs = 0, monoNs = startMonoNs),
        sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
        sensorEpoch = "2000-01-01",
    )

    private fun snapshot(contact: Boolean = true, contactSupported: Boolean = true): MonitorSnapshot {
        val model = MonitorModel(keepNs = 0)
        model.setHeader(header)
        listOf(
            EventRecord(0, startMonoNs, RawEvents.CONNECTED),
            EventRecord(0, startMonoNs, RawEvents.BATTERY, levelPct = 90),
            HrRecord(
                0, startMonoNs + second, bpm = 72,
                rr1024 = listOf(
                    850,
                ),
                rrMs = listOf(830), rrAvailable = true, contact = contact, contactSupported = contactSupported, correctedBpm = 0, ppgQuality = 0,
            ),
        ).forEach { model.accept(RawLine.Record(it)) }
        return model.snapshot()
    }

    /**
     * While the sensor reports no skin contact, the notification and Main's card show no heart rate and no
     * RR interval, only that there is no contact (decision `0072`). They used to show the sensor's numbers,
     * which then are not the heart's: "167 bpm · RR 690 ms" on the test phone on 2026-12-08.
     */
    @Test
    fun withoutSkinContactItShowsNoHeartRateOrRrIntervalButSaysThereIsNoContact() {
        val now = startMonoNs + 2 * second
        assertEquals(
            NotificationContent(
                bpm = null,
                rrMs = null,
                contact = false,
                connection = RawEvents.CONNECTED,
                dropouts = 0,
                batteryPercentage = 90,
                readFailed = false,
            ),
            NotificationContent.of(snapshot(contact = false), now, readFailed = false, screenOn = true),
        )
        // A sensor that does not report contact shows its heart rate, as before.
        val unreported = NotificationContent.of(snapshot(contact = false, contactSupported = false), now, readFailed = false, screenOn = true)
        assertEquals(listOf<Any?>(72, 830, null), listOf(unreported.bpm, unreported.rrMs, unreported.contact))
    }

    /**
     * The dropouts shown are the whole recording's (decision `0064`): the running segment's own, with
     * what the segments it continues lost added once the capture service has counted them, the time
     * included, and one going on counted up to now.
     */
    @Test
    fun theDropoutsShownAreTheWholeRecordings() {
        val own = snapshot().copy(dropouts = 1, dropoutsEndedLostNs = 0, dropoutSinceNs = startMonoNs)
        val now = startMonoNs + 2 * second
        val notCountedYet = LiveReading.of(own, readError = null, timeline = null, earlierDropouts = null)
        assertEquals(1, NotificationContent.of(notCountedYet.snapshot, now, readFailed = false, screenOn = true).dropouts)
        val earlier = EarlierDropouts.Counted(Dropouts(count = 3, lostNs = 60 * second))
        val counted = LiveReading.of(own, readError = null, timeline = null, earlierDropouts = earlier)
        assertEquals(4, NotificationContent.of(counted.snapshot, now, readFailed = false, screenOn = true).dropouts)
        assertEquals(62 * second, counted.snapshot.dropoutsLostNs(now))
        // The one going on is what makes that time count up, as Main's card writes it.
        assertTrue(counted.snapshot.dropoutGoingOnAt(now))
        assertFalse(counted.snapshot.copy(dropoutSinceNs = null).dropoutGoingOnAt(now))
        assertEquals(RecordingDropouts.Counted(Dropouts(count = 4, lostNs = 62 * second)), counted.dropouts(now))
    }

    /**
     * What Main's card and the recording's page say of the running recording's dropouts: nothing while
     * the segments it continues are being counted, and not known where one of them could not be read,
     * as a finished recording's row says it. That case used to leave the segment out and give the rest
     * as the recording's whole count.
     */
    @Test
    fun theCardSaysTheDropoutsAreNotKnownWhereAnEarlierSegmentCouldNotBeRead() {
        val own = snapshot().copy(dropouts = 1, dropoutsEndedLostNs = 5 * second)
        val resumed = own.copy(header = own.header?.copy(continues = "20261127T110000Z-0000"))
        val now = startMonoNs + 2 * second
        assertEquals(RecordingDropouts.Counting, LiveReading.of(resumed, readError = null, timeline = null, earlierDropouts = null).dropouts(now))
        // A segment that continues none has nothing earlier to wait for.
        assertEquals(
            RecordingDropouts.Counted(Dropouts(count = 1, lostNs = 5 * second)),
            LiveReading.of(own, readError = null, timeline = null, earlierDropouts = null).dropouts(now),
        )

        val failed = LiveReading.of(resumed, readError = null, timeline = null, earlierDropouts = EarlierDropouts.Failed(Dropouts(2, 0), "read error"))
        assertEquals(RecordingDropouts.Failed("read error"), failed.dropouts(now))
        // The count on the monitor and in the notification still has what could be read.
        assertEquals(3, NotificationContent.of(failed.snapshot, now, readFailed = false, screenOn = true).dropouts)
    }

    // The last RR interval follows the heart rate: there while the heart rate is current and the screen on.
    @Test
    fun withTheScreenOnItShowsTheHeartRateAndTheLastRrInterval() {
        val fresh = NotificationContent.of(snapshot(), nowMonoNs = startMonoNs + 2 * second, readFailed = false, screenOn = true)
        assertEquals(
            NotificationContent(
                bpm = 72,
                rrMs = 830,
                contact = true,
                connection = RawEvents.CONNECTED,
                dropouts = 0,
                batteryPercentage = 90,
                readFailed = false,
            ),
            fresh,
        )

        // 3725 s after the start the heart rate is stale, and its RR interval and contact go with it; and
        // nothing has been received since its last record, a second after the start (decision `0078`).
        val stale = NotificationContent.of(snapshot(), nowMonoNs = startMonoNs + 3_725 * second, readFailed = false, screenOn = true)
        assertEquals(
            NotificationContent(
                bpm = null,
                rrMs = null,
                contact = null,
                connection = RawEvents.CONNECTED,
                dropouts = 0,
                batteryPercentage = 90,
                readFailed = false,
                missingStreams = RECORDED_STREAMS,
                missingSinceWallMs = 1_000,
            ),
            stale,
        )
    }

    /**
     * A stream that has sent nothing for a minute while the others go on is said beside the readings, with
     * since when, and its wait from the segment's start is a dropout, counted at its minute though no line
     * has been read since (decision `0078`). Neither used to be: ECG that never came while heart rate did
     * went unsaid and uncounted.
     */
    @Test
    fun aStreamMissingForAMinuteIsSaidWithSinceWhenAndCounted() {
        val model = MonitorModel(keepNs = 0)
        model.accept(RawLine.Record(header))
        for (at in listOf(1L, 30L, 59L)) model.accept(RawLine.Record(Samples.hr.copy(monoNs = startMonoNs + at * second)))
        fun at(seconds: Long, readFailed: Boolean = false) =
            NotificationContent.of(model.snapshot(), startMonoNs + seconds * second, readFailed = readFailed, screenOn = true)

        assertEquals(listOf(emptySet<String>(), 0), at(59).let { listOf(it.missingStreams, it.dropouts) })
        val atTheMinute = at(60)
        assertEquals(setOf(RawStreams.ECG, RawStreams.ACC), atTheMinute.missingStreams)
        assertEquals(header.start.wallMs, atTheMinute.missingSinceWallMs)
        assertEquals(1, atTheMinute.dropouts)

        // Motion comes at 70 s: ECG alone is missing, still in the one dropout.
        model.accept(RawLine.Record(AccRecord(0, startMonoNs + 70 * second, listOf(1), listOf(0), listOf(0), listOf(0))))
        val later = at(71)
        assertEquals(listOf(setOf(RawStreams.ECG), header.start.wallMs, 1), listOf(later.missingStreams, later.missingSinceWallMs, later.dropouts))
        // A file that cannot be read says nothing of what is missing.
        assertEquals(emptySet<String>(), at(71, readFailed = true).missingStreams)
    }

    @Test
    fun withTheScreenOffItLeavesOutWhatChangesAtEveryBeatAndKeepsTheRest() {
        val content = NotificationContent.of(snapshot(), nowMonoNs = startMonoNs + 2 * second, readFailed = false, screenOn = false)
        assertEquals(
            NotificationContent(
                bpm = null,
                rrMs = null,
                contact = true,
                connection = RawEvents.CONNECTED,
                dropouts = 0,
                batteryPercentage = 90,
                readFailed = false,
            ),
            content,
        )
    }

    /**
     * How long the recording has run is kept to the second while the screen is on, as the notification
     * counts it then, and to the minute while it is off, so that there it changes, and is posted, only
     * once a minute (decision `0085`). It used to be said only on a lock screen that hides the heart
     * rate, and only in whole minutes.
     */
    @Test
    fun howLongTheRecordingHasRunIsToTheSecondWithTheScreenOnAndToTheMinuteWithItOff() {
        val hourMs = 3_600_000L
        val minuteMs = 60_000L
        fun runningFor(screenOn: Boolean, lengthMs: Long?) =
            NotificationContent.of(snapshot(), nowMonoNs = startMonoNs + 2 * second, readFailed = false, screenOn = screenOn, lengthMs = lengthMs).runningFor

        val lengthMs = 2 * hourMs + 15 * minuteMs + 8_999
        assertEquals(RunningFor(2 * hourMs + 15 * minuteMs + 8_000, toTheSecond = true), runningFor(screenOn = true, lengthMs))
        assertEquals(RunningFor(2 * hourMs + 15 * minuteMs, toTheSecond = false), runningFor(screenOn = false, lengthMs))
        // Not known, as before the recording's start has been read; and a wall clock set back before the
        // start counts as none.
        assertEquals(null, runningFor(screenOn = true, lengthMs = null))
        assertEquals(RunningFor(0, toTheSecond = true), runningFor(screenOn = true, lengthMs = -5_000))
    }

    /**
     * The notification looks again just after the length's next whole second, so that the time each look
     * takes cannot add up to a second it never shows (decision `0085`). It used to wait a plain second.
     */
    @Test
    fun theNextLookComesJustAfterTheLengthsNextWholeSecond() {
        assertEquals(1_010L, RunningFor.untilNextSecondMs(8_000))
        assertEquals(510L, RunningFor.untilNextSecondMs(8_500))
        assertEquals(11L, RunningFor.untilNextSecondMs(8_999))
        // Before the start, by a wall clock set back, the next whole second is still the next one.
        assertEquals(510L, RunningFor.untilNextSecondMs(-500))
        // With no length to follow, a second.
        assertEquals(1_000L, RunningFor.untilNextSecondMs(null))
    }

    @Test
    fun theHeartRateGoesStaleOnTheMonitorsSchedule() {
        val arrived = startMonoNs + second
        assertEquals(72, NotificationContent.of(snapshot(), arrived + HR_STALE_NS - 1, readFailed = false, screenOn = true).bpm)
        assertEquals(null, NotificationContent.of(snapshot(), arrived + HR_STALE_NS, readFailed = false, screenOn = true).bpm)
    }

    @Test
    fun beforeAnythingIsReadOnlyTheFailureIsKnown() {
        val content = NotificationContent.of(MonitorSnapshot.EMPTY, nowMonoNs = 5 * second, readFailed = true, screenOn = true)
        assertEquals(
            NotificationContent(bpm = null, rrMs = null, contact = null, connection = null, dropouts = 0, batteryPercentage = null, readFailed = true),
            content,
        )
    }

    @Test
    fun itWaitsForTheSensorUntilAFrameComesWhateverTheConnectionSays() {
        fun waiting(snapshot: MonitorSnapshot, readFailed: Boolean = false) =
            NotificationContent.of(snapshot, nowMonoNs = startMonoNs + second, readFailed = readFailed, screenOn = true).waiting

        val model = MonitorModel(keepNs = 0)
        assertEquals(true, waiting(model.snapshot()))
        for (event in listOf(RawEvents.CONNECTING, RawEvents.CONNECTED)) model.accept(RawLine.Record(EventRecord(0, startMonoNs, event)))
        assertEquals("connected, but nothing sent", true, waiting(model.snapshot()))
        // A file that cannot be read does not say that nothing was received.
        assertEquals(false, waiting(model.snapshot(), readFailed = true))
        model.accept(RawLine.Record(EcgRecord(0, startMonoNs, listOf(1), listOf(10))))
        assertEquals(false, waiting(model.snapshot()))
        // Lost later, it is a dropout, not the wait for the start.
        model.accept(RawLine.Record(EventRecord(0, startMonoNs, RawEvents.DISCONNECTED)))
        assertEquals(false, waiting(model.snapshot()))
    }

    @Test
    fun withTheDevicesBluetoothOffTheReadingsGiveWayWhateverWasReceivedBefore() {
        fun content(snapshot: MonitorSnapshot, readFailed: Boolean = false) =
            NotificationContent.of(snapshot, nowMonoNs = startMonoNs + 2 * second, readFailed = readFailed, screenOn = true)
        fun power(value: String) = RawLine.Record(EventRecord(0, startMonoNs, RawEvents.BLE_POWER, value = value))

        val model = MonitorModel(keepNs = 0)
        model.accept(power(RawEvents.BLE_POWER_OFF))
        val beforeAnything = content(model.snapshot())
        assertEquals(true, beforeAnything.bluetoothOff)
        assertEquals(R.string.waiting_for_bluetooth, beforeAnything.inPlaceOfReadings)
        // A file that cannot be read does not say how Bluetooth is.
        assertEquals(false, content(model.snapshot(), readFailed = true).readingsGiveWay)

        model.accept(power(RawEvents.BLE_POWER_ON))
        assertEquals(R.string.waiting_for_sensor, content(model.snapshot()).inPlaceOfReadings)
        model.accept(RawLine.Record(EcgRecord(0, startMonoNs, listOf(1), listOf(10))))
        assertEquals(false, content(model.snapshot()).readingsGiveWay)
        // Off after frames came: nothing more can come until it is on.
        model.accept(power(RawEvents.BLE_POWER_OFF))
        val afterFrames = content(model.snapshot())
        assertEquals(listOf(false, true, true), listOf(afterFrames.waiting, afterFrames.bluetoothOff, afterFrames.readingsGiveWay))
    }

    private fun spaceLeft(freeBytes: Long?) =
        NotificationContent.of(MonitorSnapshot.EMPTY, nowMonoNs = 5 * second, readFailed = false, screenOn = true, freeBytes = freeBytes).spaceLeftBytes

    @Test
    fun theSpaceLeftIsSaidOnlyUnderAGigabyteAndOnlyToTheMegabyte() {
        assertEquals(null, spaceLeft(1_000_000_000))
        assertEquals(999_000_000L, spaceLeft(999_999_999))
        assertEquals(0L, spaceLeft(999_999))
        assertEquals(null, spaceLeft(null))
    }

    @Test
    fun theSpaceShrinkingWithinAMegabyteLeavesTheNotificationAsItIs() {
        // As a recording writes, the space falls by kilobytes a second; the content, and so the
        // notification, changes only once a megabyte is gone.
        val before = NotificationContent.of(MonitorSnapshot.EMPTY, 5 * second, readFailed = false, screenOn = true, freeBytes = 500_900_000)
        val after = NotificationContent.of(MonitorSnapshot.EMPTY, 6 * second, readFailed = false, screenOn = true, freeBytes = 500_010_000)
        val next = NotificationContent.of(MonitorSnapshot.EMPTY, 7 * second, readFailed = false, screenOn = true, freeBytes = 499_990_000)
        assertEquals(before, after)
        assertEquals(499_000_000L, next.spaceLeftBytes)
    }
}
