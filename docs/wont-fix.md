# Won't fix

Faults found and deliberately left as they are, so the next review does not report them again as
new. **Curated, as the backlog is**: delete an entry once it is fixed or stops being true, and move
it to `docs/backlog.md` once what would change the answer happens.

An entry says what is wrong, why it is left, what would change that, and who closed it when. A
choice between options with a real tradeoff goes in `docs/decisions/` instead.

## A recording binned while the device's clock was wrong can be deleted early

A recording moved to the bin while the clock is wrong, such as set back before network time
arrives after a start-up, gets a `deleted_wall_ms` in the past, and the bin deletes it permanently
the next time the app opens with the right clock (`RecordingBin.purge`). Left because it needs the
clock wrong at the moment of binning, which network time corrects soon after start-up, and the
owner chose to bin it, so only the 30 days to change their mind are lost. Would change if a binned
recording is ever found deleted early. Found by a review of the capture code, traced from the code,
not seen; closed by the owner on 2026-12-01.

## A cut-short ending note is never written again

Recovery writes the ending note with a plain `writeText` (`CaptureRecovery.inspect`), so a process
killed or a power cut in that instant leaves a torn note, and a note that exists is never written
again: that segment stays "cannot tell" for good, never offered, and the watchdog says only that it
cannot tell. Left because the note is a few hundred bytes written once per stopped segment, the
recording itself is untouched and listed, and what is lost is the one-tap resume. Would change if a
torn note is ever found. Found by the same review, traced from the code, not seen; closed by the
owner on 2026-12-01.

## A resume whose file is never made loses the offer for the segment it continued

Resuming saves the new segment as the running one before its file exists (`CaptureService.start`);
if the file is never made, as when `RawWriter.create` throws, recovery clears what it remembered,
and the segment it continued is no longer offered. Left because the failure is said, in a
"Recording stopped" notice with its reason (decision `0045`), and the earlier segment's file stays
and is listed; only the one-tap resume is lost.
Would change if it is ever seen. Found by the same review, traced from the code, not seen; closed
by the owner on 2026-12-01.

## Two files with the same segment id are listed as one, silently

`RecordingIndex.join` drops a second file whose header names the same segment id, without saying
so. Left because the app cannot write one: a segment id is its start time plus a random suffix.
Would change once the app reads files it did not write itself, such as from an import or a sync.
Found by the same review, traced from the code; closed by the owner on 2026-12-01.

## Stock Android's one-time "Viewing full screen" notice covers the monitor's lock

The monitor's lock hides the navigation (decision `0049`), and on stock Android the first lock
brings up the operating system's notice over the top of the monitor, where the lock is: "Viewing
full screen", "To exit, swipe down from the top of your screen", and "Got it" (an API 37 emulator,
2026-11-30, `ImmersiveModeConfirmation` in `dumpsys window`). Until "Got it" is tapped, a slide from
the lock lands on the notice. One UI 9 did not show it on the test phone. Left because it is one tap
on a notice shown once, and not on the phone in use. Would change if someone on stock Android finds
it in the way. Closed by the owner on 2026-12-01.

## On the Sudio C8 a beep lowered by the beep slider sounds uneven

The beep slider lowers the tone's own level, the track's gain being the slider's value squared,
while the media volume, on headphones that take Bluetooth's absolute volume, is applied in the
headphones (`DEVICE_VOLUME_BEHAVIOR_ABSOLUTE` for the C8, `dumpsys audio`, 2026-12-01). On the test
phone with a Sudio C8 on 2026-12-01, at one media volume, the owner heard the app's tone at full
level even, and the same tone 10, 20, 25 and 31 dB lower uneven, every few beats a little louder or
quieter: played by the app, the slider at 0.169 (31 dB lower), and by Files by Google from WAV
files at each level. So it lies after the app, in the phone's Bluetooth path or the headphones;
which is unconfirmed. Left at the owner's word, with nothing said in the app. Would change if it is
heard on other headphones too. Closed by the owner on 2026-12-01.

## On Bluetooth headphones the beat beep sounds well after the heart flashes

The beep is sounded when a beat comes due, and the output plays it once it has passed through the
audio path: on the test phone with a Sudio C8 the audio server gave that path a latency of 412 ms,
60 ms of it the beep's own lead and the rest the Bluetooth link's (`dumpsys media.audio_flinger`,
2026-12-01, decision `0050`), and the owner saw the delay against the heart's flash. Through the
phone's speaker the path is shorter; not measured. Left for now at the owner's word. Would change if
the beep and the flash are to line up on Bluetooth: the latency can be measured while playing
(`AudioTrack.getTimestamp`), and then the flash shown that much later, or the beep sounded that much
earlier where the beat is known in time. Closed by the owner on 2026-12-01.

## A move of recordings to a new phone has been tried only between emulators

Decision `0019` lets a device-to-device transfer take the recordings and backs up only the display
settings. Two emulators have shown each part of that, a transfer carrying both segments byte for
byte (`docs/observations/backup-and-transfer.md`), but not a real move: Google's own transfer
between two devices, what a transfer does with more than 2 GB of recordings (decision `0042`), and
whether Samsung's Smart Switch goes through Android's transfer at all are not seen, so
`README.md`'s Data safety section does not say what a move carries. Left for now at the owner's
word; it needs a second phone to move to. Would change when one is at hand, and then means trying
a real move with recordings over and under 2 GB and saying in the README what it carries. Closed by
the owner on 2026-12-01.

## A frame the sensor's SDK drops before the app takes it leaves no gap record

The SDK hands each stream's frames over through a buffer of 64, filled with `trySend` whose result
it discards, so a frame that finds it full is dropped without a word (`BlePMDClient.safeParseAndEmit`,
`BleHrClient`, `ChannelUtils.monitorNotifications`, SDK 9.0.0, read from its bytecode on
2026-11-30). A thread of the app's own takes them and does nothing else, so a loss now needs that
thread kept from the CPU for about 11 s of accelerometer frames, 35 s of ECG or 64 s of heart rate;
with it, a write held for 15 s on the test phone lost nothing (2026-11-30, `StrapStallTest`). Left
because the loss stays visible: each ECG and accelerometer sample carries the sensor's own time,
so a hole shows as a jump in it, and finding one is analysis, not the writer's to decide (decisions
`0004` and `0028`). Heart rate has no sensor time, but the silence check counts from each frame's
arrival on that same thread, so a stream it has not heard from for 10 s is written as
`stream_silent` while the capture thread runs. Would change if frames are ever found lost this way.
Closed by the owner on 2026-12-01.
