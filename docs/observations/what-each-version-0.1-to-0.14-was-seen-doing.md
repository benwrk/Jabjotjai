# What each version, 0.1 to 0.14, was seen doing

Until decision `0145` the spec was written version by version, and each version's section opened with
what had been seen working, where and when, and what had not been seen yet. That record moved here when
the spec became one description of what the app does now, each rule with a one-line "Verified:" note.
It is kept as it was written, but that each "item N" is now the id of the rule in `docs/spec.md` that
holds that behaviour today; a later change to a rule does not make what was seen then untrue.

The test phone is a Galaxy S25 (Android 17, One UI 9), its camera hole in the middle of the top edge.
"An emulator" is an Android emulator, API 37 unless named. What was seen of the 0.13 build on the test
phone on 2026-12-08 is in `the-0.13-build-on-the-test-phone.md`.

## 0.1, the live monitor

Built and seen working on the test phone. Staying connected through 30 minutes on battery with the
screen off (`foreground-service`) was seen last, on 2026-12-01: a recording of 7h01m, from 06:30 to
13:32 (`20261130T233058Z-88a1`), with the phone unplugged, still and its screen off, battery
optimisation at its default, and the app's process the same one throughout. Doze reached its deepest
state, `IDLE`, for about 3h20m of it. The raw file holds one connection and no gap or silent stream; ECG
came at 130.047 Hz and motion at 200.956 Hz, and no step between frames was longer than one sample.
Decision `0040` rests on this recording, and `the-battery-request-and-google-plays-policy.md` reads it
against Android's Doze.

## 0.2, rewinding the running recording

Built and seen working on the test phone: the monitor going back through the recording that is running
(`timeline`, `play-pause-speed`, `past-shows-playhead`, `past-read-from-file`).

## 0.3, recordings that outlast the app being stopped

Built and seen working on the test phone, except that an update does not always resume the recording by
itself, even with the app off screen (`update-resumes-within-an-hour`; `docs/backlog.md`, "Find why an
update sometimes leaves a recording stopped with the app not in front"). 0.3 was released before this
was settled.

## 0.4 and 0.5, chart rows

Built and seen working on the test phone: rows of one signal joined into one graph, cascaded across rows
with one cursor, up to five ECG rows cascaded, rows with their own speeds, and heart-rate and RR rows.
0.9 replaced these rows with a list of traces (`chart-traces`).

## 0.6, trends across a resumed recording

Built and seen working on the test phone, except moving an earlier segment's times after a restart
(`earlier-segment-clock`), which is covered by a unit test only; the test phone was not restarted during
a recording.

## 0.7, the chart under the camera, steadier rows, and a value under the finger

Built and seen working on the test phone. The screens before a recording, which keep clear of the system
bars and the camera themselves, were seen on an emulator instead (Android 37, with a centre hole and a
corner cut-out emulated, 2026-11-28), where the app-wide font (`one-font`) was also checked. Not seen
anywhere: the monitor with a camera in a corner (`monitor-camera`), which unit tests cover, and the fixes
only a failure shows, such as the message when the last recording cannot be checked
(`last-recording-unchecked`) and a failed stream starting again on the sensor.

## 0.8, a list of recordings, a monitor lock, and every row read under the finger

Built and seen working on the test phone between 2026-11-28 and 2026-11-30, much of it on an emulator
too, except:

- the display settings in Android's backup and the recordings in a transfer (`backup-and-transfer`),
  seen only on an emulator through Android's local test transport; a transfer to a second device is not
  yet tried;
- the lock (`monitor-lock`): unlocking and its reveal were seen as built, and the rest (Stop, the cog,
  Back and the edge gestures held off, and dimming) with its first design, which the rework did not
  change, and through an instrumented test; it is not yet tried through a session of exercise;
- not seen anywhere: the volume slider giving way to the speaker alone at a large text size
  (`playback-bar`); Bluetooth permission asked at a start (`start-asks-bluetooth`); recorded data that
  cannot be read, on Main and in a recording played back (`main-unreadable`, `unreadable-lines`); and
  deleting permanently, the 30-day purge (`bin-kept-30-days`) and withdrawing an offer to resume by
  moving its recording to the bin (`bin-move`), which unit tests cover.

## 0.9, the chart as a list of traces, a row for every recording, one design around the monitor

Built and seen working on the test phone (at a font scale of 0.8) and on an emulator on 2026-11-30,
except:

- a stream falling silent (`stream-silence-recorded`), seen only with the fake sensor on an emulator,
  since no stream had fallen silent on the test phone since it was built;
- the steadier heart-rate and RR scales (`trend-scales`), checked by replaying two real recordings
  through them (decision `0027`), not watched on a device;
- seen only on an emulator: the orientation held while locked (`monitor-lock`), through an instrumented
  test; the offer to resume in the design system, with the day it names and the sensor's icon; and, at
  the default text size, the monitor's top bar keeping Stop and the lock whole;
- not seen anywhere: the sensor picker's rows with the sensor's icon (`sensor-named-by-icon`).

## 0.10, Material 3's guidelines throughout, a bin worked like Main, the recording live on Main

The bin, selecting, asking first, the words, the bin's icon, durations, tooltips and Main's rows (`bin-page`,
`selecting`, `bin-restore`, `bin-asks-first`, `bin-words`, `bin-icon`, `durations`, `icon-buttons`,
`main-row-tap`) were seen working on the test phone on 2026-12-01: the bin's icons, a tooltip, the
select-all checkbox's dash, Restore with Undo, which put the recording back with its first date in the
bin, the dialogs, which were cancelled, the bin's icon on Main, durations on Main, and Main's rows: a tap
opening the monitor, the ⋮ menu, and selecting by holding, ended by unticking the last one.

The same day, also on the test phone: the running recording's card with the strap on, its strip, heart
rate and heart, readings and size (`running-card`), through a recording interrupted six times by a
force-stop and five installs; the sizes and interruptions on Main's rows (`main-row`,
`what-a-recording-lost`); the title (`main-top-bar`); the start, Main with nothing listed and the bin's
icon hidden while empty, in a copy of the app never opened before (`main-empty`); the picker, its
Bluetooth card in that copy and a scan finding the sensor (`picker-layout`); and a recording of 2m12s,
opened from Main, playing from its start with no tap (`playback`). Not seen on a device:

- a three-digit heart rate leaving the card still (`running-card`), which follows from the room kept for
  it, not from watching one;
- the strip's reading stopping while the app is in the background (`running-card`);
- "No H10 found" (`picker-layout`), the sensor having been in range;
- a recording's page (`recording-page`), not looked at again after its rework.

## 0.11, the app as it was left, one way to start, battery optimisation suggested

Seen working on the test phone on 2026-12-01: New recording and Resume staying on Main, the card coming
in with "Recording started", a tap on it opening the monitor, Stop there returning to Main, and, during a
recording, the app reopened from the launcher on the monitor or on Main as it was left, Back from the
monitor going to Main and Back from Main leaving the app (`start-stays-on-main`, `opens-as-left`); the
button group in its colours, with New recording alone in a copy of the app never opened before
(`start-button-group`); the picker choosing a sensor and returning to Main, the choice kept
(`one-way-to-start`); Resume asking for Bluetooth, twice, and Bluetooth revoked during a recording,
twice, ending it with the stop named and no crash (`start-asks-bluetooth`, `bluetooth-taken-away`); the
first-run suggestion, Not now, the suggestion again after the app was stopped and resumed the recording
by itself, and Let it run unrestricted opening the operating system's request from it
(`battery-suggestion`); and New recording unavailable while the offer showed, saying why when tapped
(`offer-answered-first`). Not seen on a device:

- the app reopened on Main after the operating system had let the monitor's screen go (`opens-as-left`);
- the request opened from the offer to resume (`battery-suggestion`);
- the offer's line about battery optimisation after a stop the operating system made and did not
  resume, seen only on a stop wrongly counted as one, before that was fixed;
- the capture service declining to start without Bluetooth when it is created again to resume
  (`bluetooth-taken-away`), which nothing seen that day reached.

## 0.12, a stop said even with the app gone, warnings before a recording is lost, an even beep

Seen working on the test phone on 2026-12-01: the running recording's card with its start and length
over its sensor and size and its readings (`running-card`); a row's details a line each, an end other
than Stop in amber on a line of its own (`main-row`); an install over a recording with Main in front,
resumed by itself (`update-resumes-within-an-hour`); a stop said with nothing of the app running, by the
watchdog after Bluetooth was revoked and after deep sleep, 4 to about 9 minutes after the stop, and a
recording a restart stopped resumed once the phone was unlocked, saying "Recording resumed" (`watchdog`,
`restart-resumes`); the battery suggestion's sentence on resuming (`battery-suggestion`); the warning
while battery settings restrict the app (`background-restriction-warning`); the even beep on Bluetooth
headphones (`beep-one-track`); and the picker listing only the sensors a scan hears
(`picker-heard-only`). Seen only on an emulator: the card's sensor and size on one line (`running-card`),
a stop named "force-stopped or removed from recent apps" (`stop-named`), and notifications asked for on
their own, with Main's panel while they are off (`notifications-panel`). Not seen on a device:

- the card's ECG strip and its chevron, and what it shows once a recording has lost something
  (`running-card`);
- amber for a technical fault, such as a scan that failed (`amber-for-faults`);
- the warnings before the device runs out of space (`space-warning`), seen on an emulator, where the
  space the app could write was 866 MB while `df` showed 1.5 GB;
- the settings page for the notices' channel (`notices-channel`).

## 0.13, a recording that says what it is missing, every dropout counted, notices that pop up

Seen working on the test phone on 2026-12-08 (`the-0.13-build-on-the-test-phone.md`): a recording waiting
for its sensor saying so, and the notice that nothing is received coming after 5 minutes, then with a
later build after a minute, and going once frames came (`waiting-for-sensor`, `nothing-received-notice`);
Bluetooth turned off during a recording said on the monitor, Main's card and the notification, counted
as one dropout, its time not recorded said on Main's row and drawn on the timeline (`waiting-for-sensor`,
`notification-waiting`, `dropouts-found-from-file`, `what-a-recording-lost`, `timeline-gaps`); no skin
contact shown as a dash and said after a minute (`no-contact-no-heart-rate`, `no-contact-notice`); ECG
and motion at once in a recording started 10 s after another (`start-right-after-another`); a recording
an update had just stopped resumed by itself (`update-resumes-within-an-hour`), and the beep heard in the
background after that update and after a restart, before the app was opened (`beep-after-resume`); a
recording whose service the operating system stopped offered on Main (`offer-to-resume`); One UI's
uninstall dialog with Keep app data unticked (`keep-data-on-uninstall`); scrubbing cut short by turning
the device, or let go in a dropout under way, playing on (`scrubbing`, `past-shows-once-read`); a
waveform row moving on through a gap (`waveform-through-a-gap`); a trace of five rows drawn within 0.5 s
of the monitor opening (`chart-fills-at-once`); the monitor and playback at text sizes 1.0 and 2.0, held
either way, every control at least 48 by 48 dp and nothing cut off (`monitor-targets`,
`monitor-nothing-cut`); the clock following the 12- or 24-hour setting and the time zone at once, and a
stop question left unanswered not greeting the next recording (`monitor-follows-source`, `stop-asks`); the
monitor left to right with the digits 0 to 9 in Arabic (`monitor-left-to-right`); the picker going on once
Bluetooth was allowed in Settings, and keeping its scan as the device turned (`picker-follows-bluetooth`);
the REPLAY banner, with the top bar's clock at the moment shown (`replay-banner`); and finer scrubbing,
with its tip (`finer-scrubbing`).

On 2026-12-09: the recording's notification never sounding or popping up, its heart kept in the status
bar and on the lock screen, and the notices heard beside it (`notification-channel`); and Back on Main
moving the app to the back where its icon opened it, and closing it where the recording's notification
did (`back-from-main`). On 2026-12-10: a beep lowered by the slider heard even through the speaker, the
hum unheard (`beep-hum`), and the notices popping up with the app's chime (`notices-channel`).

Seen only on an emulator, many of them in tests alone: a restart of only the system process resuming a
recording (`restart-resumes`) and not blamed on battery optimisation (`battery-suggestion`); the data
kept on uninstalling coming back (`keep-data-on-uninstall`); screens animated, and the back gesture
showing the screen it goes back to (`page-transitions`); the licences (`licences`); the request to turn
Bluetooth on, and the picker with Bluetooth off (`start-asks-bluetooth`, `picker-follows-bluetooth`); the
beep's hint and the notice that a recording resumed saying nothing of a wait (`beep-after-resume`); the
notification's length and Mute beep (`notification-screen-off`, `notification-mute-beep`); a recording a
failed write ended waiting for space (`resume-waits-for-space`); the notice of missing streams reworded,
a stop said once, and playback's beep (`missing-stream-notice`, `stop-said-once`, `beep-in-the-past`);
the time zone and the build in each header (`header-zone-and-build`); the smaller gaps in resuming, and
the notice's Resume (`resume-that-cannot-start`, `notice-resume-resumes`); the beep moved onto a new
track, on the API 37.0 image (`beep-after-resume`); the gain's steps of about √2, a fixed gain's band, and
every scale fitted when the view's content is replaced (`waveform-gain`, `fixed-gain-baseline`,
`view-replaced`); the capture service following a recording and ending a segment off the main thread,
on one core under load, and through a night's recording that ran 4 h 57 min until the test's fake
sensor, which keeps every frame it sends, filled the app's heap (`capture-off-main-thread`); the monitor
reading on a thread of its own, on one core (`monitor-own-thread`); each notification in a group of its
own, on API 33 to 37, and a notice heard beside another on Android 16's first release, API 36
(`notification-groups`); the launcher icon (`launcher-icon`); and every dropout found from the file, and
the waveforms placed afresh after a dropout (`dropouts-found-from-file`, `waveform-placed-afresh`). Not
seen on a device:

- the heart rate hidden on the lock screen (`notification-lock-screen`);
- a restart of the device not blamed on battery optimisation, and a stop noticed before a later restart
  still followed by the suggestion to run unrestricted (`battery-suggestion`);
- the connection kept up on a phone that gives an attempt 30 s, ECG and motion found unavailable, and a
  missing stream got back by connecting again, its pause growing to a minute (`keeps-trying-to-connect`,
  `missing-stream-reconnects`): no stream has failed or fallen silent alone on the test phone;
- Stop ending a recording during a stream's setup (`stop-ends-at-once`);
- a stop over Android 17's memory limit resumed (`resumes-by-itself`), an older stop offered rather than
  resumed after an update (`update-resumes-within-an-hour`), a stop said at once when the service is
  started again (`stop-said-once`), one the app cannot tell stopped said after a restart, and a recording
  waiting for its sensor resumed after a restart (`restart-resumes`);
- on the monitor, the past the same however reached (`past-shows-playhead`), nothing read while it is
  not on screen (`monitor-not-read-offscreen`), its contrast (`monitor-contrast`), the banner's two words
  and the timeline's grey gaps (`replay-banner`, `timeline-gaps`), "Interrupted" over an interruption
  (`interruption-shown`), the gain by the moment shown (`automatic-gain`) and the RR scale's five digits
  (`monitor-nothing-cut`);
- a screen reader reaching every part of the monitor (`monitor-screen-reader`): on the test phone each
  part is named in the accessibility tree, but TalkBack could not be driven over adb;
- Main, its questions, a recording's page and the bin, as `start-survives-turning`, `main-list`,
  `recording-page-comes-back`, `cards-scroll`, `bin-asks-first`, `selecting`, `battery-suggestion`,
  `stopped-left-out-until-read`, `space-warning` and `bin-restore` have them;
- the last RR interval held between beats (`last-rr-holds`), a finished recording played a second past
  its last line, its length counted to it (`playback`), lines that could not be read
  (`unreadable-lines`), and "no contact" under the finger (`chart-readout`);
- a missing stream said and counted by name (`missing-stream-notice`, `first-frame-wait-is-a-dropout`),
  and durations in three units (`durations`);
- frames the sensor lost while connected counted as a dropout (`frames-lost-are-a-dropout`), tried only
  on the JVM, over every recording kept.

## 0.14

Each of its changes was seen in tests, and most in screenshots, on an emulator; what was seen is in
each rule's "Verified:" note. None had been seen on the test phone or a large screen when the spec
became one description.
