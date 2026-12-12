# Won't fix

Faults found and deliberately left as they are, so the next review does not report them again as
new. **Curated, as the backlog is**: delete an entry once it is fixed or stops being true, and move
it to `docs/backlog.md` once what would change the answer happens.

An entry says what is wrong, why it is left, and what would change that. A
choice between options with a real tradeoff goes in `docs/decisions/` instead.

## A recording binned while the device's clock was wrong can be deleted early

A recording moved to the bin while the clock is wrong, such as set back before network time
arrives after a start-up, gets a `deleted_wall_ms` in the past, and the bin deletes it permanently
the next time the app opens with the right clock (`RecordingBin.purge`). Left because it needs the
clock wrong at the moment of binning, which network time corrects soon after start-up, and the
user chose to bin it, so only the 30 days to change their mind are lost. Would change if a binned
recording is ever found deleted early. Found by a review of the capture code, traced from the code,
not seen.

## A cut-short ending note is never written again

Recovery writes the ending note with a plain `writeText` (`CaptureRecovery.inspect`), so a process
killed or a power cut in that instant leaves a torn note, and a note that exists is never written
again: that segment stays "cannot tell" for good, never offered, and the app says only that it
cannot tell, when the watchdog, the re-created capture service or a start-up first finds it
(decision `0058`). Left because the note is a few hundred bytes written once per stopped segment,
the recording itself is untouched and listed, and what is lost is the one-tap resume. Would change
if a torn note is ever found. Found by the same review, traced from the code, not seen.

## On a device too full to save the app's preferences, a stop can be said again at each opening after a force-stop

Recovery keeps, beside what the app remembers of a stopped segment, the start-up its stop was first
found in, and the boot receiver the start-up it has acted on, so that the boot broadcast that comes as
the app is opened after a force-stop is told from a start-up's (decision `0058`). Both are kept in the
app's preferences. On a device too full to write them, neither is, so a stop from before a restart is
taken for new at every such broadcast and said again, heard: "Recording stopped", or "Recording may have
stopped" where its ending note could not be written either. Seen on an API 37 emulator on 2026-12-09,
the preferences' directory made unwritable to stand in for a full device: the app was force-stopped and
opened three times, each opening brought the broadcast, which said the stop again in a new notice, and
the preferences on disk stayed as they were; each force-stop took the notice away. Left because any
place to keep the mark is on the same full storage, a force-stop ends the process that held it in
memory, what is said is true each time, and it is said as the app opens, where Main's offer, or its
card that the last recording could not be checked, says the same and asks for space to be freed. Would
change if the broadcast after a force-stop could be told apart without storing anything, as by
`ApplicationStartInfo.wasForceStopped`, which `0058` rejected as the general way. Found when resuming
was reworked, traced from the code, and reproduced as above.

## Two files with the same segment id are listed as one, silently

`RecordingIndex.join` drops a second file whose header names the same segment id, without saying
so. Left because the app cannot write one: a segment id is its start time plus a random suffix.
Would change once the app reads files it did not write itself, such as from an import or a sync.
Found by the same review, traced from the code.

## Stock Android's one-time "Viewing full screen" notice covers the monitor's lock

The monitor's lock hides the navigation (decision `0049`), and on stock Android the first lock
brings up the operating system's notice over the top of the monitor, where the lock is: "Viewing
full screen", "To exit, swipe down from the top of your screen", and "Got it" (an API 37 emulator,
2026-11-30, `ImmersiveModeConfirmation` in `dumpsys window`). Until "Got it" is tapped, a slide from
the lock lands on the notice. One UI 9 did not show it on the test phone. Left because it is one tap
on a notice shown once, and not on the phone in use. Would change if someone on stock Android finds
it in the way.

## At large text sizes a tall trace crosses its row's label

Each waveform row's label sits on a thin strip at the row's top left, and the trace is scaled to the
row's whole height, so a tall trace, such as a large QRS, passes over the label; the larger the font
scale, the larger the strip. Seen on the test phone on 2026-12-08 at 2.0, and touching it at 1.0 in
landscape (`docs/observations/the-0.13-build-on-the-test-phone.md`). Left because the strip keeps
the label readable where the trace crosses it, and keeping the trace below the label would cost
trace height at large text sizes. Would change if a label is found unreadable.

## TalkBack has not been walked through the monitor

Every control on the monitor is named (`docs/spec.md` `monitor-screen-reader`), as the accessibility tree read
on the test phone on 2026-12-08 showed, but whether TalkBack's swipes reach each has not been
tried: adb could not drive TalkBack's gestures there. Left because the monitor is for reading
traces, which a screen reader cannot convey, so screens are built to accessibility standards
without a TalkBack walk-through (`docs/rules/ui.md`). Would change once the app has readings worth
hearing, such as a detector's, or someone who uses a screen reader is to use it.

## On Bluetooth headphones the beat beep sounds well after the heart flashes

The beep is sounded when a beat comes due, and the output plays it once it has passed through the
audio path: on the test phone with a Sudio C8 the audio server gave that path a latency of 412 ms,
60 ms of it the beep's own lead and the rest the Bluetooth link's (`dumpsys media.audio_flinger`,
2026-12-01, decision `0050`), and the delay was seen against the heart's flash. Through the
phone's speaker the path is shorter; not measured. Left for now. Would change if
the beep and the flash are to line up on Bluetooth: the latency can be measured while playing
(`AudioTrack.getTimestamp`), and then the flash shown that much later, or the beep sounded that much
earlier where the beat is known in time.

## A move of recordings to a new phone has been tried only between emulators

Decision `0019` lets a device-to-device transfer take the recordings and backs up only the display
settings. Two emulators have shown each part of that, a transfer carrying both segments byte for
byte (`docs/observations/backup-and-transfer.md`), but not a real move: Google's own transfer
between two devices, what a transfer does with more than 2 GB of recordings (decision `0042`), and
whether Samsung's Smart Switch goes through Android's transfer at all are not seen, so
`README.md`'s Data safety section does not say what a move carries. Left for now; it needs a
second phone to move to. Would change when one is at hand, and then means trying a real move with
recordings over and under 2 GB and saying in the README what it carries.

## A frame the sensor's SDK drops before the app takes it may not be counted as a dropout

The SDK hands each stream's frames over through a buffer of 64, filled with `trySend` whose result
it discards, so a frame that finds it full is dropped without a word (`BlePMDClient.safeParseAndEmit`,
`BleHrClient`, `ChannelUtils.monitorNotifications`, SDK 9.0.0, read from its bytecode on
2026-11-30). A thread of the app's own takes them and does nothing else, so a loss now needs that
thread kept from the CPU for about 11 s of accelerometer frames, 35 s of ECG or 64 s of heart rate;
with it, a write held for 15 s on the test phone lost nothing (2026-11-30, `StrapStallTest`). Left
because the loss stays visible: each ECG and accelerometer sample carries the sensor's own time,
so a hole shows as a jump in it, and finding one is analysis, not the writer's to decide (decisions
`0004` and `0028`). The readers count frames lost while connected as a dropout only from a frame whose
own step spans the hole, as the SDK spreads a frame back over frames the sensor lost (decision
`0126`); whether a frame dropped here leaves such a frame after it is not known, so it may show only as
the jump, uncounted. Heart rate has no sensor time, but the silence check counts from each frame's
arrival on that same thread, so a stream it has not heard from for 10 s is written as
`stream_silent` while the capture thread runs. Would change if frames are ever found lost this way.

## CI's emulator job keeps a withdrawn emulator or system image until a higher revision comes

The emulator job restores the newest cache entry saved for its system image, and sdkmanager replaces
an installed package only when its repository offers a higher revision (`.github/workflows/ci.yml`, by
the step that restores it; decision `0048`). So a revision Google withdraws, or an image it publishes
again under the same revision, stays in the job until Google publishes a higher one or someone deletes
the entry by hand, in the repository's Actions caches. Every run restores the entry, so GitHub's removal
of an entry not accessed for 7 days does not reach it, if a restore counts as an access, which GitHub's
page on caching does not define. Left because neither has been seen, and the job would still run
whatever it restored, as it ran before Google changed it; keying the entry by the revisions the
repository offers would mean asking sdkmanager for them before the restore. Would change if a run is
found on a revision Google has withdrawn or replaced, or on one that fails where a fresh install passes.
Found by a review of the workflow, traced from it and from the SDK tools' repository library, not seen.

## No real low-end phone is tried

A recording has run only on the test phone, a flagship (Galaxy S25), and on emulators. Whether one holds
up where the CPU, memory and storage are slow, the screen lagging before the recording does, was tried
on an emulator constrained to one core and 750 to 790 MB of memory available, under load (decision
`0119`), and what that left of a screen ending capture went to the backlog's "Decide whether capture
runs in a process of its own". Left because no low-end phone will be available to try it on. What an emulator leaves out, such as a slow phone's own
storage and its maker's battery management, stays untried. Would change if someone on a budget phone
reports trouble recording.

## In Doze, the wait for a destroyed service's ending may not keep the device awake

When the operating system destroys the capture service mid-segment, `onDestroy` waits up to half a
second for the segment's ending, so that the process still counts as one executing a service, whose
partial wake lock keeps working, while the end record is written (decision `0119`). In Doze that may
not be enough. Android's documentation says that in Doze the system "Ignores wake locks"
(developer.android.com/training/monitoring-device-state/doze-standby, read 2026-12-11), and
`PowerManagerService.setWakeLockDisabledStateLocked`, as a review of decision `0119` read it in a copy
of Android's source whose branch was not recorded, disables a partial wake lock in Doze for an app off
the power-save exemption list whose process stands below a bound foreground service, as one executing a
service's `onDestroy` does. The device could then sleep part-way through the ending, and the end record
and the notice that the recording stopped would come when it next wakes, or, were the process frozen and
killed meanwhile, the segment would be left without its end record for recovery to find, as a killed
process's is. No frame already written is lost.

Left because, of the ways that page gives to hold partial wake locks in Doze, the only one open to an app
with no server to message it is that exemption: "An app that is partially exempt can use the network and
hold partial wake locks during Doze and App Standby" (same page), where the other is a Firebase message,
which gives "temporary access to network services and partial wakelocks". The app already asks for the
exemption (decisions `0017` and `0040`), and granted, it puts the app on that list (decision `0047`,
Evidence). In the case the wait was made for, the app restricted in the background (decision `0047`),
the service leaves the foreground a minute before it is stopped, so by the same rule the recording's
own wake lock would already be disabled in Doze through that minute, before the wait begins. Outside
Doze, the wait does what decision `0119` says. Would change if an ending is seen held up by Doze on a
device, or if Android comes to keep a destroyed service's wake lock working in Doze. Found by a review
of decision `0119`, read from source and documentation, not seen on a device. An instrumented test
cannot show it: during one, `dumpsys activity processes` gave the app's process a foreground service's
state, `FGS`, for its `(instrumentation)` (an API 37 emulator, 2026-12-11), a standing at which the
rule, as read, leaves a wake lock working.
