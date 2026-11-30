# Backlog

Work that is known to be outstanding. **Curated, not accumulated**: delete an entry when it is
done or stops being true (git keeps the history), so every entry here is still true.

An entry says what is missing, why it matters, and what done looks like. A question whose options
are already known goes in `docs/decisions/` with `status: Open` instead, and work that waits on
one links to it. A design still taking shape stays here, where it can change in place, until it is
decided.

## Take new README screenshots for 0.9.0

The README's text describes 0.9, but its pictures still show 0.8: the chart's old row settings,
and Main, a recording's page and the sensor picker before the design system. The owner wants
what the pictures show thought out again for 0.9, not 0.8's pages retaken, once 0.9's scope is
closed (2026-11-30). Proposed, for the owner to settle before `ReadmeScreenshots` is changed:

- **At the top**: the live monitor in landscape, as a clip, laid out as 0.9 can: ECG folded
  across two rows above heart-rate and RR trends.
- **Watching live**: the cog menu's list of traces, in place of 0.8's row settings; one ECG drawn
  two ways, fast above the same ECG slower and at another gain, folded across three rows, in
  place of the separate fast-and-slow and cascade pictures; heart-rate and RR trends across an
  hour of the night, a value marked at a scale's edge; the readout under a finger; the locked
  monitor; and the monitor in portrait.
- **Rewinding**: the rewinding clip, and a finished recording viewed from its row on Main.
- **Recordings**: Main, with the running recording on top and the night's recordings below, their
  end times, a raised "+1", their lengths, and View and Delete on each row; a clip of the fast
  scroller, its bubble naming each day it passes; a recording's page; and the offer to resume,
  saying when the recording stopped. The sensor picker is left out.
- **In the background**: the recording's notification, if the emulator shows it as a phone does.

The fast scroller shows only on a list longer than the screen, which the night of 28 November,
the data decision `0024` fixes, does not fill. That picture needs recordings from several days,
copied and stripped of the sensor's identity as `0024`'s are, and a decision amending `0024`.

Done when the owner has settled the list, every picture in the README shows 0.9, and each alt
text says what its picture shows.

## Back up the signing keystore somewhere that survives losing the machine

Every build is signed with one stable key (decision `0010`), and the installed app accepts an
update only from that key, so losing the keystore means the next build forces an uninstall,
which erases every recording on the device. The keystore lives only on the development machine.
Done when a copy is kept somewhere that survives losing that machine, and a copy restored from it
shows certificate SHA-256 `325a1e6688323ec147ea2eeb2dcd2c44d900b1e4301d2c996735863fcb5b4799` in
`keytool -list`.

## Replace the adopted debug key with a dedicated signing key

The stable key is, for now, the development machine's debug key, with Android's default debug
keystore passwords (decision `0010`). The operating system accepts an update signed with a
different key only if it carries "a valid proof-of-rotation"
(developer.android.com/google/play/app-updates, read 2026-11-27). Done when a dedicated key signs
every build, the test phone's installed build has updated to it without an uninstall (seen on the
device, with the date), CI's secrets and expected certificate digest name the new key, and a
decision records it.

## See a failed stream start again on the sensor

A stream that fails, or ends, while the sensor stays connected is now recorded and started again
on the same connection after a growing pause (`keepStreaming`, tested with a fake stream). That
the H10 streams again after such a restart has not been seen: no stream has failed on the test
phone without a disconnection, and the SDK has switched a stream's notifications off after a
restart before (see `PolarH10Link.startStream`). Done when a raw file shows a `stream_error`
followed, on the same connection, by `stream_started` and that stream's frames, with the date;
if the frames do not come, record what logcat shows. A stream that goes silent without an error
is the entry "Record a stream that goes silent" below.

## Warn before the disk fills

Nothing checks free space before or during a recording. A full disk now fails the recording
loudly: the failed write's fragment is ended before the next record (`RawWriter`), and recovery
reports what it could not read or write instead of throwing (`CaptureRecovery.inspect`). An hour
of recording takes about 36 MB on the test phone (a 36 MB recording of about an hour, 2026-11-27).
A deleted recording keeps its space for 30 days in the bin (decision `0020`), so the warning
should say when emptying the bin would free enough. Done when the app warns before starting with
too little space for a night, and during a recording when space runs low, with the thresholds
chosen by the owner.

## Say what the stored times measure

- ECG, accelerometer and heart-rate frames are stamped on the intake thread as the SDK's flow
  hands them over, before any wait behind a write or a sync on the capture thread
  (`PolarH10Link.stampedOnArrival`, `PolarH10LinkTest`). Before that stamp lies the SDK's own
  path, from its Bluetooth callback through its buffer to the intake thread, whose length is not
  measured. Files from earlier builds stamped frames when the capture thread took them, so their
  `mono_ns` and `wall_ms` include any wait behind `fd.sync()` (traced 2026-11-28; the size of
  the wait is not measured).
- Each stream's frames wait in a buffer of their own and are written in turn, so after a wait on
  the capture thread, lines of different streams can be out of `mono_ns` order by up to that wait.
  After a wait of over 10 s, the silence check, which runs on the capture thread, can write a
  stream silent while its frames, stamped inside that silence, are still waiting (decision
  `0028`); the old way had the same race. Nothing in `docs/raw-format.md` promises lines in time
  order, and `CaptureTimeline` already allows for it.
- In SDK 9.0.0 only the last sample of a frame carries the sensor's own time; the others are
  computed from it in `double` and rounded, and on the first frame of a stream from the nominal
  rate (`PmdTimeStampUtils.getTimeStamps`, read from the SDK's bytecode on 2026-11-28, not
  checked again since).

Done when how long a write and a sync take on the test phone has been measured, which bounds how
late an earlier build's frames may be stamped, and `docs/raw-format.md` says which of `t_ns` is
measured, that frames from builds before the intake thread may be stamped late, and that lines of
different streams need not be in `mono_ns` order, in a note that leaves the 1.0 section as written
(`docs/rules/raw-format.md`).

## Record frames lost before the app takes them

The SDK hands each stream's frames to the app through a buffer of 64 per collector, filled with
`trySend` whose result it discards, so a frame that finds the buffer full is dropped and nothing
reports it (`BlePMDClient.safeParseAndEmit`, `BleHrClient`, `ChannelUtils.monitorNotifications`,
SDK 9.0.0, read from its bytecode on 2026-11-30). The job that empties that buffer runs where the
stream is collected. That was the capture thread, which also writes and syncs the file, so any
wait there of 64 frames, about 11 s of accelerometer frames at the 5.6 a second of raw file
`20261127T152036Z-31fd`, lost frames. The intake thread now collects the streams and does nothing
else. A test with a fake sensor that hands frames on the same way loses 135 of 200 frames the old
way and none now (`PolarH10LinkTest`), and so does the real SDK: on the test phone with the strap
worn (2026-11-30, `StrapStallTest`, installed with `install -r` and run with `am instrument`), a
write held for 15 s left one hole of 3,230 ms in the accelerometer's `t_ns` with the streams
collected on the capture thread, and none with the intake thread; ECG, whose 64 frames last
about 35 s, lost nothing either way, and neither run disconnected or recorded a stream error.

Still open: an intake thread starved of the CPU for that long would still lose frames, and a hole
in a stream's `t_ns` with no gap record is a missing stretch, which `AGENTS.md` rules out. Done when
a frame lost before the app takes it shows in the raw file as a gap or an event, or a decision
records why the sensor's own times are enough to find one.

## Test interrupted recordings in CI, without a sensor

The stop-and-resume paths of decision `0013` (an update, Force stop, a kill that the operating
system restarts, swiping the app away) have only been checked by hand, on the test phone with a
sensor on. Before a release, that check on a real device with a real sensor is recommended but
must not be required, so the paths that matter need a test that runs on every push.

Done when instrumented tests on an emulator in CI drive a recording fed by a fake sensor,
interrupt it each of those ways, and check the raw files (ending note and reason, the resumed
segment's `continues`, frames after the resume); the fake sensor exists only in the test source
set, never as a switch in a shipped build (`AGENTS.md`); and a decision records the approach.
Decision `0021` is that approach: in-app tests with a fake sensor, an `adb` script in CI for the
interruptions that end the app's process, and the test phone at times.

`scripts/interruptions.sh` is that script. On an emulator it updates a recording, force-stops it
and resumes it from the offer, kills it, swipes it away, stops it, then checks the files with the
app's own decoders; it passed on the API 37 emulator on 2026-11-29. Nothing runs it in CI yet.

## Finish proving 0.3 on the test phone

Seen working on 2026-11-27: an update during a recording, with the app off screen, resumed it into
a new segment whose header names the old one and wrote the old one's ending note with reason
`PACKAGE_UPDATED`, every time; the offer to resume appeared after a recording was left unfinished;
and swiping the app away from recent apps left the recording running (the same process and file,
129 lines and 15 heart rates in the next 15 s, no `end` record). Force stop during a recording
restarted nothing, the ending note gave `USER_REQUESTED` ("[FORCE STOP]"), and opening the app
offered to resume it as force-stopped; Resume continued it into a new segment. After the kill
below, opening the app offered to resume it as stopped by the operating system, and Resume
continued it likewise. Not yet as specified:

- **A kill that the operating system restarts did not restart.** The app's process was killed
  with `adb shell run-as com.benwrk.jabjotjai kill -9 <pid>` (battery optimisation on). The event
  log has `am_proc_died` and no `am_schedule_service_restart`; three and a half minutes later the
  service record was still there with `app=null`, `startRequested=true`, `isForeground=true`, and
  nothing had restarted it. Opening the app then wrote the ending note with reason `SIGNALED`.
  Mechanism unconfirmed: whether a kill from the app's own user, rather than the low-memory
  killer, is why no restart was scheduled, or One UI's battery management. On an API 37 emulator
  running Google's AOSP image, on 2026-11-29, the same kill, with battery optimisation on, was
  restarted: the event log has `am_schedule_service_restart` with a 1000 ms delay, and the
  service's process started again a second later, into a segment that continues the old one. So
  the kill's source does not stop the restart there.
- **The dead recording's notification stayed up**: the lock screen showed its heart icon with a
  heart rate three and a half minutes after the kill, while nothing was capturing.
- **An update does not always resume by itself**: see "Find why an update sometimes does not
  resume the recording" below.

Done when each has been seen on the test phone, with the date, and the raw files checked, or the
spec changed to say what happens instead.

## Find why an update sometimes does not resume the recording

An update during a recording is meant to resume it by itself: the operating system sends the
updated app `ACTION_MY_PACKAGE_REPLACED`, and `UpdateReceiver` resumes the recording (decision
`0013`). Five times it did not. Each time `adb shell dumpsys activity broadcasts history` listed
`MY_PACKAGE_REPLACED` to `UpdateReceiver` as SKIPPED, reason `mBroadcastConsumerSkip`, nothing
else restarted the service, and the recording stayed stopped until the app was opened and Resume
tapped:

- 2026-11-27, twice, with the app on screen; the operating system restarted the app for its
  activity before sending the broadcast.
- 2026-11-28 at 00:54, with the app off screen after pressing Home. The phone showed its lock
  screen at 00:55; whether it was locked at 00:54 is not known. The recording was stopped for
  90 s.
- 2026-11-28 at 19:12:29, with the monitor on screen and the phone unlocked and awake. The event
  log has `am_kill` for the update at 19:12:29.520, and `am_proc_start` for `MainActivity`, reason
  `top-activity`, at 19:12:29.898, 186 ms after the broadcast was queued and before anything
  opened the app. The install before it, at 19:08:06 with another app on screen and the phone
  unlocked, went the other way: `am_proc_start` for `UpdateReceiver`, reason `broadcast`, the
  broadcast delivered 776 ms after it was queued, and the recording resumed.
- 2026-11-28 at 21:01:42, from the home screen, with the launcher in front and the phone unlocked
  and awake: the first with both. The app had been in front 42 s before, when this recording was
  started from Main (`am_wtf` for the foreground service start, `uidState: TOP`, at 21:01:00). The
  event log has `am_kill` for the update at 21:01:41.854 and no `am_proc_start` for the app after
  it; the broadcast was queued at 21:01:42.065 and skipped. The recording was stopped for 71 s,
  until Resume was tapped at 21:02:53.

The other installs that night, ten between 00:09 and 02:12, all from the home screen with the
phone unlocked, resumed by themselves. So did one on 2026-11-28 at 19:45:59, after pressing Home
with the monitor on screen, the phone unlocked and awake: `am_kill` for the update at
19:46:04.033, `am_proc_start` for `UpdateReceiver`, reason `broadcast`, at 19:46:04.591, the
broadcast delivered 422 ms after it was queued, and the new segment's start 0.99 s after the old
segment's last line. So did one at 20:56:49, from the home screen with the phone unlocked and
awake: `am_kill` at 20:56:53.786, `am_proc_start` for `UpdateReceiver`, reason `broadcast`, at
20:56:54.471, and the new segment's start 1.18 s after the old segment's last line. Mechanism
unconfirmed: what makes the operating system skip the broadcast is
decided in its broadcast queue, whose source is not among the SDK sources. Until it is
understood, an update can leave a recording stopped until the app is next opened, even from the
home screen with the device unlocked (21:01:42), so after any update during a recording, check
that it resumed.

To tell the next occurrence apart, record for each install during a recording: the time; whether
the device was locked and its screen on (`dumpsys window`, `isKeyguardShowing`; `dumpsys power`,
`mWakefulness`); whether the app was on screen; `dumpsys activity broadcasts history` around
`MY_PACKAGE_REPLACED`; and the event log (`logcat -b events`) for the package's `am_proc_died`,
`am_kill` and force-stop entries. Done when the cause is known, and either every update resumes
the recording, by the broadcast or another way, or the app and README say when it does not.

## Prove on the test phone that 0.6 places an earlier segment correctly after a restart

`docs/spec.md` 0.6 item 2 moves an earlier segment's times onto the current segment's clock when
the device restarted between them (`clockShiftNs`). A unit test reads an earlier segment across a
restart and fails without the shift, but it has not been seen on the test phone. Done when a
recording resumed after restarting the test phone has been seen with the earlier segment's trend
and timeline in the right place, with the date.

## Decide whether the recording's notification shows icons

Icons for RR, gaps, battery and contact in the notification need a custom layout, and Android
treats a notification as a Live Update only if it has no custom views
(`Notification.hasPromotableCharacteristics`, SDK 37 source, read 2026-11-27). On the test phone
(Galaxy S25, One UI 9) promotion kept the notification open in the shade with Stop showing, where
without it One UI folded it to one line; it drew no status-bar chip and did not keep it first
(seen 2026-11-27). Unknown: what promotion does on other devices, and whether one row of icons fits
the folded custom view.

Done when the folded and open views of a custom layout have been seen on the test phone beside
the current notification, and the owner has chosen one.

## Prove a recording survives 30 minutes on battery with the screen off

`docs/spec.md` 0.1 item 4, staying connected in the background, is the one 0.1 requirement not
yet seen working. Seen so far on the test phone (2026-11-27): 59 minutes with the screen on and
the phone charging, and about 3 minutes locked on battery, both with no gaps; Doze never went
past `INACTIVE`, and it does not start while the phone charges.

On 2026-11-28 a recording ran overnight for 8 h 32 min, 04:51 to 13:23, in one segment with no gap
and every line decoding, with the app by then let off battery optimisation. Whether the phone was
unplugged and its screen off was not noted, and the raw file holds neither, so it does not settle
this entry; nor does it test the default, with optimisation on.

Done when a recording has run for at least 30 minutes with the phone unplugged, still, and its
screen off, with battery optimisation left at its default, and the raw file shows no gaps and
the usual ECG and accelerometer rates; record the deepest state `dumpsys deviceidle` reached and
the date. If the recording drops, exempt the app from battery optimisation and run it again: the
difference is what the battery-management walkthrough below has to ask for.

## See a backup and a transfer do what decision 0019 says, on a second device

Decision `0019` backs up the display settings, lets a device-to-device transfer take the
recordings, and keeps a backup from running while a recording does. Tried on 2026-11-28 on an
emulator (Android 17, API 37, Google Play image), with two real segment files, the display
settings and `capture.xml` planted through `run-as`:

- **Cloud backup and restore** (the local transport, as Android's testing guide does it, then an
  uninstall and a reinstall): only the display settings came back. No recordings, no
  `capture.xml`.
- **Transfer**: with the local transport reporting itself as a transfer
  (`backup_local_transport_parameters` set to `is_device_transfer=true`), the backup took both
  segment files and the settings, and a restore session (`bmgr restore`) wrote both segments back
  with the same SHA-256, the settings, and no `capture.xml`. Google's own transfer transport, in
  the guide's test mode, also took both segment files. An uninstall and reinstall on the same
  device restores under the cloud rules whatever the backup took, so the guide's own transfer
  script (`backup_enable_d2d_test_mode`) brought back only the settings: a restore at install uses
  the transfer rules only from the set a new device was set up from.
- **A backup waits for the app**: the emulator cannot record without a sensor, so the app stood
  in the foreground by being on screen. With it there and first in the scheduled backup's
  queue (its interval cut to 60 s through `backup_manager_constants`), a forced run of that job
  (`cmd jobscheduler run -f android 52418896`) left the app's process alone, backed up the next
  app instead, and put this one back in the queue 72 minutes ahead. Only the platform's branch for
  an app in the foreground queues an app ahead of now.
- **A recording counts as in the foreground**: on the test phone, with a recording running and the
  launcher in front, the app's process was in state 4, a foreground service, and the scheduled
  backup puts off any app in state 6 or below.

Three findings for anyone testing this, from the platform source:

- **`bmgr backupnow` ignores `backupInForeground`.** Only the scheduled backup checks it, so a
  forced backup during a recording would shut the app down. Never force one on a device that is
  recording.
- **A restore first clears all the app's data**, for an app without its own backup agent, as this
  one is. A new device has nothing to lose, but `bmgr restore` on the test phone would delete its
  recordings. The emulator's log showed it: "Clearing app data preparatory to full restore".
- **A stopped app is not backed up**: one never opened, or force-stopped. Its settings wait until
  it is opened again.

Receipts: the testing guide (developer.android.com/identity/data/testingbackup, read
2026-11-28); the platform source from the archived AOSP mirror of `frameworks/base`, last pushed
2025-11-12 and so older than Android 17 (`UserBackupManagerService.beginFullBackup`,
`requestBackup` and `getEligibilityRulesForRestoreAtInstall`, `FullRestoreEngine`,
`BackupEligibilityRules.appIsStopped`, `ActivityManagerService.isAppForeground`), read
2026-11-28.

Not yet seen: a transfer to a second device, and whether Samsung's Smart Switch goes through
Android's transfer at all. Done when a transfer to a second device has carried a recording across,
checked byte for byte against the old device, and the settings with it, and `README.md`'s Data
safety section says that a transfer moves recordings.

## Walk the user through exempting the app from battery management

`AGENTS.md` ("Capture") requires it: vendor battery management can end a recording silently, so
the app has to guide the user through exempting it, with the settings paths verified on the
actual device. The monitor's amber battery icon now opens the operating system's own request to
stop battery optimisation (decision `0017`); allowing it there set One UI's own battery setting
for the app to Unrestricted, and the icon went (seen 2026-11-28). There is no first-run step
yet, and One UI's other battery management (sleeping apps, adaptive battery) is not covered.
Done when a first-run checklist exists and each of its settings paths has been checked on the
test phone (Galaxy S25, Android 17, One UI 9.0), with the date.

## Fit the monitor at the default text size and larger

The test phone runs at a font scale of 0.8 and a display density of 420, so 411 dp across in
portrait (`adb shell settings get system font_scale` and `wm density`, 2026-11-28).

The top bar's squeeze is fixed. A fixed 600 dp used to choose one row, and the last parts of a row
were measured last, so on an emulator in US English at the default text size (Medium Phone,
Android 37, portrait, 2026-11-30) the viewer's lock was left 16 px wide, and in
`MonitorTopBarTest` the same layout left Stop 0 dp wide at 411 and 650 dp. Now the bar takes one
row only where its parts fit, measured, and gives the warnings, Stop and the lock their room
before the sensor and the clock, whose text wraps when short of it (`planTopBar`). How a wrapped
clock looks has not been seen on the phone.

Still open:

- The calibration pulse keeps below the label by `LABEL_SPACE = 20.dp`, but the label is 11 sp text
  on a 16 sp line with 2 dp of padding, so from a font scale of about 1.15 the pulse's top passes
  the label's bottom.
- What the viewer's top bar shows (see "Make it plain what on the monitor is live and what is
  past").

Done when the monitor and the viewer have been seen in portrait and landscape on the test phone at
the default and the largest font scale, and in US English, with the beep failing and battery
optimisation on: nothing cut off, nothing overlapping, and Stop and the lock always whole.

## Find why every stream paused for 5 s on 2026-11-28

In the segment `20261127T215128Z-68c3`, at 12:58:36 on 2026-11-28, the device received nothing
from any stream for 5.1 to 5.5 s and then caught up: the sensor's timestamps run on across the
pause with no sample missing, so the frames came late rather than not at all. Ruled out: a
disconnection, a gap or a stream error (none recorded), and loss; the receive times are otherwise
never more than 2.4 s apart over the 8.5 hours. The cause is unknown. A pause of 10 s or more is
now written as `stream_silent` (decision `0028`); a shorter one shows only in the receive times.
To explain the next one, log the Bluetooth connection's own events and the device's idle state
around it. Done when one has been caught with those logs and its cause named, or the cause is
shown to be outside the app.

## Check the first night's other long RR intervals against the ECG

The segment `20261127T215128Z-68c3` (2026-11-28, 04:51 to 13:23) holds five RR intervals over 2 s,
of 2.8 to 6.2 s, at 06:56, 07:36, 10:46, 11:13 and 11:42, with the sensor's heart rate at 76 to 87
around each. The one at 10:46, 6,150 ms, was movement: the accelerometer shows the wearer turning
over, and the ECG is at its limit for six seconds, so the sensor's beat detection had nothing to go
on. Done when the other four have been checked the same way, from the ECG and the accelerometer
around each, and what they were is written here.

## Decide what the gap count counts

The gap count on the top bar and in the notification ("Gaps N") is the number of `gap` records in
the segment being written (`MonitorModel`, `EarlierTrends`), which says less than it seems to:

- A record is one stream, so one disconnection adds up to three, for ECG, motion and heart rate
  (`CaptureSession.disconnected`).
- A record is written when its stream resumes, so the count does not move during an outage, and
  a dropout still open at Stop is only in the end record's `open_gaps`, never counted.
- It starts again at 0 in each segment of a resumed recording, though the tip says it counts the
  whole recording's gaps, and it does not count interruptions.
- Samples lost while a stream stayed connected are not recorded as gaps (`docs/raw-format.md`),
  and neither is a stream that goes silent while connected (the entry above), so a count of 0
  does not mean nothing was lost.

Candidates are the number of dropouts, counting a disconnection once, and the time they lost,
each across every segment of the recording and counted from the moment a dropout begins. This is
read from the code, 2026-11-28, and was seen on the test phone the same day: Bluetooth switched off
for 6 s at 19:23:25 lost about 12 s of each stream and moved the count from 0 to 3, one `gap`
record per stream, and only once the streams resumed; replayed from inside the gap, it read 0.
Done when the owner has chosen what it shows, and the top bar, the notification, the tip and
`docs/spec.md` agree.

## Let the user hide heart rate from the lock screen

The recording's notification shows heart rate on the lock screen, the owner's chosen default
(`docs/spec.md`, 0.1 item 4). Done when a setting switches the notification to showing only that
a recording is running and for how long, with the full content after unlocking.

## Show the third-party licences inside the app

The licences of the software the app includes go with each release as `THIRD_PARTY_NOTICES.md`,
beside the APKs (decision `0015`), but the app itself does not show them. Polar's SDK licence asks
for "adequate copyright markings" on the product, and Apache 2.0 for the licence to go to whoever
receives the binaries. Done when the app has a screen, reachable from the display settings, that
shows the same notices the release carries, generated from the same source so the two cannot
differ.

## Confirm the `SessionStart` hook in a fresh Claude Code session

It can only fire at session start, so it has not been observed working. Run
`git config --unset core.hooksPath`, start a session, and check that `git config core.hooksPath`
prints `.githooks` again (decision `0002`). Done when seen working; if it fails, record what was
observed.

The other mechanism this entry used to track, the path-scoped pointer, was seen working on
2026-11-27: writing a file under `docs/decisions/` brought the pointer from
`.claude/rules/decisions.md` into the session (decision `0001`).

## Make scrubbing hold up when interrupted

Found by reading `MonitorViewModel`, not yet tried on the phone:

- A drag that starts and never finishes, such as one cut short by rotating the device mid-drag
  (the activity is recreated and the view model kept), leaves `beforeScrub` and `scrubTarget`
  set. After that, LIVE, the jumps and seeking all return to a paused moment, and playing on
  moves the playhead over a frozen trace, until another drag finishes. Whether Material 3's
  `Slider` skips `onValueChangeFinished` when it leaves the screen is unverified.
- `readMoment` waits for the first line after the target, so a scrub near "now" while the sensor
  is disconnected never ends; the scrub targets are collected one after another, so every later
  one waits behind it until the finger lifts.
- A drag from live does not clear the earlier picture the way leaving live does, so a quick
  release shows a moment from an earlier visit until the past reader catches up.

Done when each has a test or has been tried on the phone, and none leaves the monitor stuck or
showing another moment.

## Make scrubbing finer as the finger moves up from the timeline

The timeline's whole width is the whole recording, so the longer the recording, the more time
each pixel of a drag covers: on the test phone's timeline in landscape, about 2,200 px across, a
three-hour recording is about 5 s a pixel. The owner's idea (2026-11-28): while dragging, moving the
finger up away from the timeline makes each pixel of sideways movement cover less time, so a
moment can be found to the second without zooming. Open: how far up gives which fineness, and how
the drag shows the fineness in use. Done when that is chosen, dragging further from the timeline
moves the playhead in finer steps, and it has been tried on the test phone.

## Make it plain what on the monitor is live and what is past

After a day of using 0.7.0 the owner found it confusing, while scrubbed back, which part of the
screen shows the past and which shows now (2026-11-28). In the past, the waveforms, the heart-rate
and RR rows, the heart rate, the heart's flash, contact, the sensor's battery, the gap count and
the last RR show the playhead's moment (`docs/spec.md` 0.2 item 3), but the top bar's clock and the
device's battery show now (`readPhoneStatus` in `MonitorTopBar.kt`), in the same style beside them.
The only sign of being in the past is the grey LIVE at the bottom. A sweeping row adds to it: even
live, the part right of the cursor is the sweep before.

Proposed:

- **Being in the past is one unmistakable state.** A banner across the top of the waveforms, such
  as "REPLAY · 03:12:45 · 24:10 behind", goes live when tapped, and the traces take a second
  colour while in the past. Live looks as it does now.
- **The top bar is all the playhead's moment**, its clock labelled as such, and only what is about
  now, the device's battery and the stop button, sits together apart from it.

Options to weigh once those have been used: the live heart rate shown small beside a replayed one;
the waveforms scrolling with a playhead line at the right edge while in the past, sweeping again at
live, though that overrides each row's own choice; and the timeline shading the stretch from the
knob to live. Done when the owner has chosen, a glance tells past from live on the test phone, and
`docs/spec.md` says what each part of the monitor shows in the past.

## Try the monitor lock through a session of exercise

The lock against stray touches (`docs/spec.md` 0.8 item 10) was tried on the test phone over adb
on 2026-11-28, in both orientations: locked, taps on Stop and the cog, Back, slides in from either
side edge and a single slide up from the bottom edge all did nothing; two slides up in quick
succession went home and the monitor was still locked on return; a touch darkened the monitor and
showed the track, the ring and the hint for three seconds; a slide let go short sprang back; a
slide down from the lock, or from just below it, into the ring unlocked; and with dimming chosen
the display went to a tenth of full brightness (`dumpsys display`, `Display Brightness=0.1`) and
back on unlocking.

Three findings shaped it, as the code's comments record. A slide from the top bar's corner towards
the middle opened the app as a pop-up window instead, a device maker's corner gesture that
excluding the spot from the back gesture did not stop (One UI 9), while slides straight down did
not, so the lock slides straight down. A slide starting in the top edge's gesture area was once
taken to show the status bar, so a finger may take the lock just below it. App pinning worked (the
operating system asked "App is pinned", and unlocking unpinned it), but the owner chose hiding the
navigation instead, as games do, so leaving takes two slides and no question.

On stock Android the first lock brings up the operating system's one-time "Viewing full screen"
notice, "To exit, swipe down from the top of your screen", over the top of the monitor, since the
navigation is hidden; until it is dismissed with "Got it", a slide from the lock lands on the
notice (an API 37 emulator, 2026-11-30; its window is `ImmersiveModeConfirmation` in
`dumpsys window`). One UI 9 did not show it on the test phone. Whether to explain it, or keep the
lock clear of it, is open.

What adds up only in use: whether a sweaty finger slides it reliably, whether the ring and the
slide are the right size, and whether a tenth of full brightness is readable mid-workout. Done when
it has been through a session of exercise on the test phone and whatever got in the way is fixed.

## Find what turned the monitor's screen off, if it happens again

Closed as not reproduced, 2026-11-30. On the night of 2026-11-29 the test phone's screen went off
with the live monitor showing, about ten minutes after it was last on, while the phone sat on a
charger whose power comes and goes. It was not a timeout, and the app's keep-screen-on was
working:

- `dumpsys power`'s WakeUp History, One UI's list of each wake and sleep with its reason and the
  app in front, gives reason `application` (uid 1000) for the five times the screen went off with
  the app in front: 02:43, 02:55, 03:07, 03:43 and 13:55 on 2026-11-30. The one `timeout` that
  day, at 16:36, came 2 minutes after a recording stopped and the app went back to Main.
- "Stay awake" was off that night (`settings_change_history` shows it switched on at 16:43 the
  next day), yet the screen stayed on 8½ to 26 minutes past the 2-minute timeout.
- In the viewer, which runs the same `Monitor`, the window carried `FLAG_KEEP_SCREEN_ON`
  (`dumpsys window windows`, `fl=81810180`; the flag is `0x80`), WindowManager held a screen-bright
  wake lock, both held through the cog menu and the lock, and the screen outlasted a 15 s timeout.

Ruled out: pocket protection and the proximity sensor. `screen_off_pocket` is on, but the
pocket-mode sensor fired only as the screen came on, the proximity sensor recorded nothing that
night (`dumpsys sensorservice`, last 50 events of each), and face down on a table, with the
proximity sensor reading near, the screen stayed on for two minutes. Not tried: whether the
charger's power dropping out is what asks for sleep. Mechanism unconfirmed. No app can refuse such
a request: `PowerManager.goToSleep` "Overrides all the wake locks that are held" and needs the
system's `DEVICE_POWER` permission (AOSP `frameworks/base`, archived mirror, read 2026-11-30): the
monitor's keep-screen-on (`docs/spec.md` 0.9 item 3) cannot prevent it.

If it happens again, within half an hour, since the phone's system log reached back only about
that far: run `adb logcat -b system -d | grep "Going to sleep"`, which names the reason and the
caller's uid, and `adb shell dumpsys power` for the WakeUp History, and note whether the charger
was delivering power.

Done when a recurrence has been caught this way and what asked for sleep is named.

## Make every beat's beep sound alike and clean on Bluetooth headphones

The owner heard it on 2026-11-30 on the test phone with a Sudio C8: each beat's beep is a little
louder or quieter than the one before, and each crackles a little at its end. Through the phone's
speaker the beeps sounded even and no crackle was heard, though the speaker's fidelity makes the
owner unsure of the evenness. Not yet tried with a wired headset.

The phone's Bluetooth state, read with `adb shell dumpsys bluetooth_manager` on 2026-11-30 while the
C8 was disconnected, gives its last link as SBC at 44.1 kHz, 16-bit stereo; SBC is the only codec
the C8 offered (its selectable capabilities list SBC alone, and it reports no optional codecs).
A2DP offload is on. The tone is made at 48 kHz, so it is converted to 44.1 kHz somewhere on its
way to the C8; where, and whether that matters, is unconfirmed.

What the app sends is the same at every beat. `BeatBeeper` builds one 80 ms tone at 880 Hz once,
holds it in one static `AudioTrack`, and at each beat stops it, rewinds it and plays it again, at
the same gain unless the beep-volume slider moves. The tone fades in over 5 ms and out over 15 ms,
and its last sample is zero, so it ends in silence rather than being cut off mid-wave. So both
differences come either from how each replay is started and runs out or from somewhere after the
app hands the tone over. Where they come from is unconfirmed. Leads to check, not findings: the
tone's conversion from 48 to 44.1 kHz; SBC coding so short a tone differently depending on where
it falls in its frames; the static track running out of samples at the tone's end; the audio
output going idle between beeps and waking for each one; and the C8's own processing.

What would tell them apart, each heard on the C8: the same tone played by another app from a
file; a trial build that keeps the track playing and writes silence between beeps; a trial build
that makes the tone at 44.1 kHz; and the beeps through a wired headset.

Done when the beeps sound equally loud and end cleanly on the C8, with each beep still following
the media volume and never taking audio focus (decision `0009`), or when the cause is shown to lie
outside the app and recorded here with the evidence.

## Keep the monitor's indicators current

- `StopQuestion` is process-wide and cleared only when answered, so a question opened from the
  notification and left unanswered can greet the next recording's monitor (not tried).
- The clock's 12- or 24-hour format is remembered, so changing it, or the time zone, shows only
  after the screen is rebuilt.

Done when each follows its source while the monitor is open, tried on the test phone.

## Fix smaller inconsistencies in the monitor

Found by reading, not yet tried on the phone:

- The gap count shown in the past depends on how the playhead got there: playing from an earlier
  segment into the current one adds the two segments' counts, while jumping straight into the
  current one shows only its own.
- On opening, the monitor reads back 256 KB (`TAIL_START_BYTES`), about 25 s at the measured
  10 KB/s, less than the 40 s a slow sweep shows.
- The past reader is not restarted when the number of sweeps kept changes, and a scrub reads 10 s
  ahead, less than one sweep at 6.25 mm/s.

Done when each is fixed or shown not to happen.

## Check the screen's edges on the test phone

On the README's portrait screenshot the gesture handle crosses the elapsed time below the
timeline, although the screen pads for the system bars; mechanism unconfirmed.

Done when the bottom insets have been checked on the test phone.

## Make the monitor usable with TalkBack and readable in low light

The timeline has no description (TalkBack reads "slider, 100 percent"), Stop and the speed, time
and LIVE controls are not marked as buttons, and the charts have no description. By the WCAG
contrast formula, the red tip text on its grey is 4.05:1, below the 4.5:1 that text of 12 sp
needs; the elapsed time is 3.14:1 and the dash for unknown contact 1.85:1. Done when TalkBack can
reach and name every control on the test phone, and every text and symbol meets 4.5:1 (3:1 for
large text and icons).

## Smaller fixes on the picker and resume screens

- `BluetoothPermissionGate` checks again only after Allow is tapped, so permission granted in
  Settings still shows the gate on return.
- The picker restarts scanning, and empties its list, every time the device rotates.
- Times and the elapsed time are formatted for the default locale, so a locale with other digits
  leaves the monospaced font; with `supportsRtl` on, a right-to-left locale mirrors the playback
  bar while the waveforms still run left to right.

Done when each is fixed and tried on the test phone.

## Measure the monitor's work and take it off the main thread

Found by reading, not measured:

- The monitor's readers fold every line and copy the whole kept waveform window on the main
  thread, about 350 KB a line for one 40 s sweep by arithmetic; replay at 8× and a cascade of
  several rows multiply that. Only reading and decoding run elsewhere (`flowOn(Dispatchers.IO)`).
  The service's own reader folds on the main thread too.
- The view model starts those readers from `init`, so they keep tailing the file all night while
  the app is in the background and nothing is drawn.
- Each frame, each trace allocates two `Path`s and a list of runs, and each trend row scans its
  whole history, earlier segments included, although at 15 to 60 minutes a row moves about a pixel
  every few seconds.
- `PhoneStatus` makes two `BatteryManager` calls every second, also in the background.

Done when an allocation and CPU trace of the monitor on the test phone, live and replaying, has
been recorded before and after; nothing runs for the monitor while it is not on screen; and
folding and copying happen off the main thread, at most once per frame.

## Prove a recording holds up on a low-end phone, and keep a frozen screen from ending it

On a slow phone the screen should lag before the recording does. Capture writes on its own
thread and the screens only read the file, so a slow screen does not hold up a write, and the
load is light: about 8 lines and 10 KB a second. Not measured, and two risks remain:

- **A frozen screen can end the recording.** The screens and the capture service share one
  process. Android declares an app not responding when a touch waits 5 s; in the foreground "the
  ANR dialog lets the user force quit the app", and otherwise "it's silently stopped"
  (developer.android.com/topic/performance/vitals/anr and /training/articles/perf-anr, read
  2026-11-30; neither says what becomes of a foreground service in that process). Stopping the
  process stops capture, and recovery offers to resume (decision `0013`); whether the service
  restarts by itself after one is unverified. A screen that does its work in short pieces lags
  without this, and with the screen off no touch waits. The service's live reader and
  notification loop run on the main thread (`liveScope`), besides the work listed under "Measure
  the monitor's work and take it off the main thread" and "Split CaptureService and narrow
  Capture". Capture in its own process could not be ended by the screen at all, but the screens
  share `Capture`'s state, the service's `CaptureTimeline` and `DisplaySettingsStore` with it in
  memory, so that is a decision to make with measurements, not a quick fix.
- **Nothing has run on a low-end phone.** The test phone is a flagship.

Done when the service runs nothing on the main thread; the fake-sensor recording test passes on
an emulator with one core and about 2 GB, under CPU and storage load from `adb shell` and with the
monitor replaying at 8×; a low-end phone has recorded a night whose `t_ns` has no hole outside a
gap record; no run's exit records (`adb shell dumpsys activity exit-info com.benwrk.jabjotjai`)
show an ANR; and whether capture moves to its own process has been decided from those results.

## Decide how far back a resumed recording's timeline reaches

`docs/spec.md` 0.6 item 4 says the timeline runs from the start of a resumed recording's first
segment. While it runs, the code follows the chain back only until a segment started more than
6 h before the current one (`TREND_HISTORY_NS`), or 200 segments, so a night resumed in its first
hour and again after six loses its start until it has stopped; viewed once finished, it is read
whole (`readRecordingTrends`). The bound exists because every resume reads the earlier segments
again: 60 to 70 MB a second on the test phone, so six hours, about 220 MB, takes 3 to 4 s. Whether
a restart came between two segments is guessed from their clocks differing by more than 60 s, so
setting the device's clock by more than that without a restart would misplace an earlier segment.
A boot counter in the header would replace the guess; whether `Settings.Global.BOOT_COUNT` serves
is unverified.
None of this is in a decision. A test pins the 6 h bound for a running recording and its absence
for a finished one (`EarlierTrendsTest`); none pins the restart test's 60 s.

Done when the owner has chosen, the spec and code agree, a decision records the bound and the
restart test with their rejected options, and tests pin both.

## Record the decision to publish the owner's recordings as test references

`app/src/test/resources/raw-reference/` holds the owner's own ECG, heart rate and motion with
their times, published with the source, with the sensor's and the test phone's identifiers
replaced; the owner chose this on 2026-11-27, and only that folder's README says so.
`AGENTS.md` says nothing personal goes in committed files, with the `LICENSE` copyright line as
the one exception (decision `0014`). Publishing cannot be undone. Done when a decision records
what is kept, what was replaced and the rejected options (synthetic files, keeping them out of the
repository), and `AGENTS.md` names it as a second exception.

## Keep the treadmill run of 28 November as a reference for detectors and running dynamics

Recording `20261128T151143Z-88c6` holds a 21.1 km treadmill run at 1% incline, from 15:12:56 to
16:46:55 UTC, and the owner keeps the watch's FIT file of the same run, recorded with the RD Pod
worn. Read together on 2026-11-30:

- The recording is whole: 787,378 ECG samples at 130.009 Hz and 1,218,060 accelerometer samples at
  201.135 Hz by the sensor's own timestamps, with no gaps. The sensor's clock ran 34 ppm fast
  against the phone's monotonic clock.
- The watch took its heart rate from the same H10 over ANT+: the two agree within 0.19 bpm on
  average, with no offset between the clocks.
- The H10 reported 64 intervals about twice their neighbours. At every one the ECG shows a beat in
  the middle, in a noisy stretch, so the H10 missed it. The watch's intervals have those 64 and
  about 70 more that the app's Bluetooth stream has whole.
- No interval showed an early beat followed by a pause.
- Through the steady run, DFA alpha1 over two-minute windows stayed between 0.22 and 0.35, with
  RMSSD 4 to 5 ms, at 163 to 170 bpm. Heart rate fell from 175 to 154 in the first minute after
  stopping. Its fall from about 170 to 164 from lap 12 on, at the same pace, was most likely the
  room's air conditioning getting colder, as the owner remembers it.
- The FIT holds the RD Pod's running dynamics every second: on average vertical oscillation 74 mm,
  ground contact time 208 ms, vertical ratio 5.9%, ground contact balance 47.3% left, step length
  1.21 m; cadence about 198 steps a minute, which the H10's accelerometer also gives.

So it serves two things the spec lists for later: an R-peak detector, with the 64 beats the H10
missed as ground truth, since the ECG shows each; and running dynamics from the H10's
accelerometer, with the RD Pod's measures to compare against, which are estimates too (below).

A first, rough try at the running dynamics, on one minute from each lap (2026-11-30):

- Cadence, from the step period in the vertical acceleration: within about half a step a minute
  of the watch's, lap by lap.
- Vertical oscillation, from the harmonics of the step frequency: 64 to 80 mm on most laps
  against the RD Pod's 70 to 77, but not following its rise from lap 14 (correlation about 0);
  two laps' windows failed outright.
- Ground contact time, from the time the total acceleration reads below 400 mG, as in free fall:
  257 to 269 ms against the RD Pod's 205 to 212, about 60 ms long, and not following it
  (correlation 0.2).
- Step length needs the running speed, which the sensor does not give: on a treadmill, the belt's
  speed, which its display may not give truly (below). Left and right balance needs left and right
  steps told apart.

The watch's own numbers are not ground truth either. Its session distance, 21.11 km, is the
treadmill's display, which the owner enters by hand at the end of every treadmill run; only the
session's total takes it. The treadmill was a Matrix commercial one, model not noted. Matrix's
service manuals, as found on 2026-11-30 in unofficial copies, describe an optical speed sensor on
the drive (https://www.manualslib.com/manual/953926/Matrix-C5x-05.html?page=35), an error for
"Speed Sensor Feedback Missing" (https://www.scribd.com/document/619220330/Matrix-T5x-Error-codes)
and an auto-calibration routine
(https://manualmachine.com/matrix/t7xi01/20867591-service-manual): its belt speed is measured and
controlled, not set open loop. Its displayed distance, though, appears to be the set speed times
the time: set to 4:00/km from a standstill, it reads 0.99 to 1.00 km after 4 minutes almost every
time, as the owner has seen, although the belt takes more than 15 s to reach speed, which would
cost about 30 m, a reading of about 0.97 km, if the distance followed the belt. Reading the
distance after exactly 60 s from a standstill at 15 km/h would tell: 0.25 km if it counts the set
speed, about 0.22 km if it follows the belt. Each start costs about 0.15% of a run this long, so
what matters is whether the belt's steady speed equals the set speed; whether this one was
calibrated lately is not known, and a sensor on the drive does not see a belt slipping. The owner
still takes its distance as the most reliable available, ahead of the watch's estimate from
strides. The
per-second records keep the watch's own estimate: their running distance ends at 22,481 m, and
their speed integrated over time gives 22,477 m, 6.5% more than the treadmill's. So the FIT's
1 km laps are the watch's kilometres, 22 of them and 481 m; its pace in the middle half of the run
reads 4:06 to 4:14/km, smooth from second to second, where the treadmill's distance gives 4:27/km
on average (21.11 km in 1:33:59); and its step length, 1.21 m on average, compares with about
1.13 m from the treadmill's distance over some 18,600 steps. Step length times cadence matching
its speed is the watch agreeing with itself.

Published work, from a web search on 2026-11-30 (read as the search summarised the papers, not in
full):

- Garmin's running dynamics against references: the RD Pod's ground contact time was 81.5 ms
  short of a force plate's, though while running in place rather than running
  (https://pmc.ncbi.nlm.nih.gov/articles/PMC10459607/); a Forerunner 735XT with an HRM-Run
  overstated vertical oscillation and understated ground contact time against inertial sensors,
  in a student thesis
  (https://projekter.aau.dk/projekter/files/259997625/Reliability_and_Validity_of_Garmin_Forerunner_735XT_for_Measuring_Running_Dynamics_In_field.pdf);
  the HRM-Pro was judged valid against video, a reference its reviewer disputed
  (https://pmc.ncbi.nlm.nih.gov/articles/PMC12431186). No study of loose clothing was found;
  sensor placement drifting is a known source of error
  (https://www.mdpi.com/1424-8220/24/2/656/review_report). So the RD Pod measures agreement, not
  accuracy: a true reference would be slow-motion video of the feet, 240 frames a second timing
  contact to about 4 ms, and, for step length, the belt's speed measured rather than read off its
  display: the belt's length, marked, times its turns in a timed minute at the set speed.
- Methods: foot strike and push-off from a low-back accelerometer, freely available and checked
  against force plates (Benson et al. 2019, https://pmc.ncbi.nlm.nih.gov/articles/PMC6480623);
  18 such methods compared for a shank or sacrum sensor (Kiernan et al. 2023,
  https://pmc.ncbi.nlm.nih.gov/articles/PMC10255839); a torso sensor tracks the torso's vertical
  oscillation but overstates the centre of mass's (https://www.pubmed.gov/26695636/). None is for
  a chest strap.
- Code: sensormotion (https://pypi.org/project/sensormotion/1.0.1) and GaitPy
  (https://joss.theoj.org/papers/10.21105/joss.01778.pdf, built for the low back) for gait from an
  accelerometer, neither tested on the H10; nothing was found doing running dynamics from the
  H10. FatMaxxer (https://github.com/IanPeake/FatMaxxer/) computes DFA alpha1 live from an H10,
  open source; its licence is to be checked before borrowing from it. NeuroKit's R-peak
  benchmark includes treadmill running
  (https://neuropsychology.github.io/NeuroKit/studies/ecg_benchmark.html).
- The H10 itself: 99.4% of its beat-to-beat intervals correct in high-intensity exercise, where a
  Holter recorder managed 89.8% (Gilgen-Ammann et al. 2019,
  https://pubmed.ncbi.nlm.nih.gov/31004219/), as this run's 64 missed of about 16,400, 99.6%,
  agrees; and close to a 12-lead ECG for linear heart-rate variability but less so for DFA alpha1
  at higher intensities (https://www.ncbi.nlm.nih.gov/pmc/articles/PMC9459793/), so this run's
  alpha1 of 0.22 to 0.35 is approximate.

Done when the detector and the running dynamics are checked against it, from a copy tests can
read: in the repository only once the decision above is recorded and the owner agrees to publish
this recording, otherwise from a folder of the owner's own.

## Decide how accurate running dynamics and distance must be before the app shows them

The spec lists for later running dynamics from the sensor's accelerometer, and a watch's record of
a workout on the recording's timeline. Each needs a target for accuracy, and something to check
it against, before it is built. The treadmill run above has no ground truth for either: Garmin's
running dynamics are off independent references in published work, and its treadmill distance is
off by enough that the owner corrects it by hand after every run, yet Garmin's numbers are widely
accepted by runners; the treadmill's own distance appears to be set speed times time, of unknown
calibration. Finer effects, such as a treadmill's speed ramps moving distance between an
interval's work and its recovery, are far smaller than these errors and not worth pursuing first.

The options, which may differ by measure (cadence may already meet any of them):

- **As good as Garmin's**: agree with a Garmin device about as well as Garmin's devices agree with
  each other and with published references. Cheapest to check; accepts Garmin's errors as the bar.
- **Against a true reference**: checked to a stated tolerance against something that measures the
  thing itself, such as slow-motion video of the feet, the belt's measured speed or a force plate.
- **Shown with its uncertainty**: shown as an estimate, its spread against a reference stated
  beside it, with no fixed threshold.
- **Not shown**: a measure no target can reach from a chest strap, such as ground contact time or
  its left and right balance, is left out.

Done when the owner has chosen, per measure, before either is built.

## Decide whether the notification shows the time since the start

`docs/spec.md` 0.1 item 4 lists it; 0.3 item 9 and the code leave it out, and a comment in
`CaptureService` ("The elapsed time is part of the text") still describes it. The spec also does
not say that heart rate and RR leave the notification while the screen is off
(`NotificationContent.of`). Done when the owner has chosen, and the spec, the code and its
comments agree.

## Decide whether releases carry the debug APK

Each release carries `jabjotjai-<version>-debug.apk` beside the release build, signed with the
same key and with the same application id, so it installs over the release build. A debuggable
app's private files, the recordings included, can be read over USB with `adb run-as`, which is how
recordings have been copied off the test phone so far. That may be the intended way out until the
app can export (decision `0008` is open on moving recordings), but the release notes do not say
so. Done when the owner has chosen, and the notes say why it is there, or it is gone.

## Decide the notification channel's importance

The channel is `IMPORTANCE_LOW`, which Android documents as showing "potentially in the status
bar (see shouldHideSilentStatusBarIcons())" (`NotificationManager.java`, SDK 37 source, read
2026-11-28), so a user who hides silent notifications' icons does not get the status-bar heart
that `docs/spec.md` 0.1 item 4 promises. A higher importance may make a sound or a heads-up
notification. Done when both have been seen on the test phone with silent icons hidden, and the
owner has chosen.

## Harden what the build downloads

- There is no `gradle/verification-metadata.xml`, so no artifact's checksum is checked. JitPack
  is now an exclusive repository for Polar's group.
- Polar's SDK brings in old versions with published advisories (OSV, 2026-11-28): gson 2.8.5,
  okhttp 3.14.9, okio 1.17.2, commons-io 2.11.0, protobuf-javalite 3.20.0. Without the INTERNET
  permission the HTTP stack is inert; protobuf parses what the sensor sends.

Done when verification metadata covers every artifact, and each advisory is either resolved by a
newer version or recorded as not reachable.

## Close smaller gaps in CI and the repository

- `THIRD_PARTY_NOTICES.md` does not list the Material Icons that several drawables come from
  (`ic_settings`, `ic_pause`, `ic_heart`, `ic_volume_on`, `ic_battery_alert`,
  `ic_link_connected`, matched against google/material-design-icons, Apache 2.0); the others and
  the launcher icon, still Android Studio's, are not checked.
- The version is in `app/build.gradle.kts`, which is part of CI's cache key, so every release
  builds from an empty cache, and setup-gradle saves a cache after a failed build too.
- `AGENTS.md` says the hook and CI reject a commit message with a body; both check only the
  subject. The hook also lets any subject starting "Merge " through, and its attribution pattern
  is not anchored, so a subject containing it is deleted.
- R8's `packageScope` and the foojay plugin are kept from the template without a reason given;
  `signers_of` in `ci.yml` checks output, not exit status.

Done when each is fixed or recorded as intended.

## Read raw files through one reader

Four readers handle raw lines differently: `RawTail` (bytes, holds back a torn last line, decodes
by the header's schema), `readSegments` in `EarlierTrends.kt` (characters, picks lines by their
opening text), `earlierLines` (seeks without finding the next line's start) and
`RawFileEnd.lastLineTexts` (reads only a file's last part, for recovery and the list of
recordings). The running segment's timeline and state are built from `MonitorModel` snapshots in
`CaptureService`, while an earlier segment's, and every segment of a finished recording being
viewed, are built by separate code in `readSegments` that repeats the model's rules for
connection, battery and gaps; a change to one and not the other makes rewinding into an earlier
segment, or viewing a finished recording, disagree with the running one. An export or a detector
would each add another reader. Done when there is one reader in `raw`, with a mode for a finished
file and a filter by type; one indexer of time, state and trends, used for the running segment and
the others alike; and a test per record type that the quick filter matches `RawCodec.encode`.

## Take the past reader out of the monitor's view model and test it

The running recording's past and a finished recording being viewed (`docs/spec.md` 0.8 item 11)
are played by one reader in `MonitorViewModel` (`replay`, `readMoment`, `readFrom`, `linesFrom`),
which crosses from segment to segment. A running recording's segments come from the capture
service (`Capture.live`, `Capture.earlierTrends`), a finished one's from `readRecordingTrends`.
`Playback`, with a finished recording's end, and the reading of segments are unit-tested; the
reader is not, since the view model reads `SystemClock`, hard-codes `Dispatchers.IO` and, for the
running recording, reads process-wide state, and the project has no `kotlinx-coroutines-test`. It
was seen working on an emulator only. Done when a plain Kotlin player over a description of a
recording's segments (each segment, its clock shift, start and timeline, and whether it is still
growing), given its clock and dispatcher, serves both, with tests for scrubbing, crossing segments
and playing to a finished recording's end.

## Split CaptureService and narrow Capture

`CaptureService` (514 lines) holds the service's life and wake lock, the header, the live reader
and the earlier-file reader, the notification and the beep, and loads display settings before
`startForeground`. `Capture` carries monitor types (`MonitorSnapshot`, a mutable
`CaptureTimeline`), and the screen writes into it for the service to read (monitor visibility,
replay beats), so `capture` and `monitor` depend on each other. The service reaches the sensor
through `SensorApi`, which the `Application` supplies, so tests give it a fake sensor (decision
`0021`). The segment-to-file-name mapping is written in four places.
`UpdateReceiver` and `onStartCommand` read files and the operating system's exit records on the
main thread,
and `onDestroy` waits for the capture thread with no time limit. Done when the service composes a
live reader, a notifier and a beep loop, each plain Kotlin and tested; `Capture` holds only the
capture's state and live reading, with no dependency back from `capture` to `monitor`; one class
names the raw directory's files; the SDK is supplied from outside the service (a decision says
how, under `AGENTS.md`'s rule against switches in shipped builds); and that main-thread work
moves off it.

## Shape how recordings are stored and described, reach the user's own cloud, and stream live

Not decided; taking shape in discussion since 2026-11-28. The owner wants recordings to reach cloud
storage later, a recording to be watchable live through a tunnel, rewindable the way a live video
stream is, and recordings to carry more about themselves, such as who they are of. The storage is
the user's own: users bring their own cloud and carry its risks, where a store the project ran
would make the project a provider holding health data. Whether that keeps the project clear of
those liabilities is a legal question not answered here. Space is at a premium.

The direction so far:

- **Writing stays as it is**: plain `.jsonl`, written through, so a crash costs seconds and the
  monitor reads the file being written (decision `0004`).
- **A segment is cut into one-minute chunks** (decision `0022`), chained as a resumed recording's
  segments are today, so the past reader and rewinding already know how to follow them.
- **Each closed chunk is compressed** with zstd -19, checked to decompress to the same bytes, and
  only then is its `.jsonl` deleted.
- **Closed chunks upload to storage the user brings**, each a small file that can be retried on its
  own. Nothing is stored on anything the project runs.
- **Live is the device serving its own files** through the tunnel, with byte ranges: closed chunks
  are the pieces a viewer rewinds through, and the chunk being written is the live edge, seconds
  old. The cloud can serve closed chunks when the device cannot be reached, about a minute behind.
  A viewer reads the same bytes with the same reader as the app, so live stays a reader of the raw
  file.

Measured on the recording of 2026-11-28, 04:51 to 13:23 (313,226,102 bytes, schema 1.2; the
accelerometer records are 67.9% of the bytes, ECG 30.1%, heart rate 1.9%), on a desktop PC (Ubuntu
22.04 under WSL; gzip 1.10, zstd 1.4.8, bgzip from htslib 1.13, xz 5.2.5), not on the test phone:

| How                                     | Bytes      | Time on the PC                 |
| --------------------------------------- | ---------- | ------------------------------ |
| gzip -6, whole file                     | 87,649,046 | 14 s                           |
| gzip -6, independent 16 KB blocks       | 95,757,429 |                                |
| bgzip (64 KB blocks)                    | 84,151,702 |                                |
| xz -1, whole file                       | 78,009,104 |                                |
| zstd -3, whole file                     | 93,110,809 | 1.8 s, all cores               |
| zstd -19, whole file                    | 64,699,950 | 70 s, all cores                |
| gzip -6, 52 chunks of 10 minutes        | 87,688,500 | 0.18 s a chunk, one thread     |
| zstd -19, 52 chunks of 10 minutes       | 65,581,523 | 2.45 s a chunk, one thread     |
| gzip -6, 515 chunks of 1 minute         | 88,044,140 | 0.02 s a chunk, one thread     |
| zstd -19, 515 chunks of 1 minute        | 67,635,788 | 0.13 s a chunk, one thread     |

Ruled out so far:

- **WFDB as the raw format.** A record has one sampling frequency, and other signals only at whole
  multiples of it: "non-integer multiples of the base sampling frequency are not supported"
  (physionet.org/physiotools/wag/header-5.htm, read 2026-11-28). The sensor's 130 Hz ECG and
  200 Hz accelerometer cannot share a record, sample times follow from the frequency instead of
  being stored as delivered, a dropout becomes a separate WFDB segment, and signal files are binary
  (physionet.org/physiotools/wag/signal-5.htm). It may still be worth generating as an export.
- **bgzip or seekable zstd as the format written during a recording.** Data waits in the
  compressor until its block closes, so a crash loses the open block and a live reader sees only
  closed blocks; small blocks to avoid that cost compression (16 KB blocks above).
- **Compressing a whole recording only when it ends.** A night would upload only once it was over.
- **A store the project runs.** The project would become a provider holding health data.

Who a recording is of, and other notes about it, such as a tag for sleep or exercise (`AGENTS.md`:
the recording type is a tag, not a mode), can go in one of two places, and sharing a recording
with another user of the app will need it:

- **The header, written at Start.** The raw file stays self-describing, but what it says cannot be
  corrected, or added to recordings already made, without rewriting the file, which `AGENTS.md`
  rules out: one correction rewrites the whole file, 313 MB for one night, with that much space
  free while it is swapped in, and changes the file's checksum, so a copy already shared or
  uploaded can no longer be checked against it. With one-minute chunks, every chunk's header
  would repeat it.
- **A file of its own beside the recording**, only ever added to, the newest entry for each field
  counting. It can be corrected, and can describe recordings already on the device, but it has to
  travel with the raw files wherever they go.

Still open: who a recording is of, and where that is stored; zstd, which would bring a native
library into the app (whether Android's public API offers zstd has not been checked), or gzip,
which needs nothing added; where live comes from, and through what kind of tunnel; whether chunks
are one minute or ten, which would do if live always comes from the device; deleting a `.jsonl`
once its compressed copy is verified, which `AGENTS.md`'s rule that a written file is never
changed should then allow in words; the internet permission and the README's "No internet
access"; and encrypting chunks before they leave the device. Done when the owner has settled these
and a decision records them.

## Choose the time base for derived output before the first detector

The mapping from a record to a time (`timeMonoNs`, and `receivedAt` in `RawFileEnd`), the shift
between segments (`clockShiftNs`) and the mapping from the sensor's clock to the device's
(`ArrivalDelay` in `MonitorModel`) are each written where the monitor needed them. A detector
works on the sensor's clock, while the beep and the heart's flash run on the device's
(decision `0009`), so without one shared mapping a detector-driven beep would need a second one.
Done when one module in `raw` holds these mappings, with tests, and a decision says which clock
derived overlays are stamped in.

## Make the tests able to fail

- No reference recording contains a gap, a disconnection, a `stream_error` or open gaps, so the gap
  path has never been checked against a file the real SDK produced. The test phone's
  `20261128T121407Z-ea1f.jsonl` has all but open gaps, from Bluetooth switched off for 6 s: a
  `ble_power` off and on, `stream_error` on ECG and motion, `disconnected`, and a `gap` per stream.
- `ReferenceRecordingsTest` checks that every line decodes, not that it encodes back the same, so
  a field dropped from a record class would pass, hidden by `ignoreUnknownKeys`.
- `CaptureRecovery` and `PolarH10Link` have no tests: a missing file, a note reused, `end` found,
  a stale stream, a restart after reconnecting.
- Untested: the order of several earlier segments, the 6 h bound and `unreadable` above zero;
  `ArrivalDelay` letting frames older than 30 s go; `SampleSeries` growing after a trim.

Done when a reference recording with a disconnection and a gap is in `raw-reference` (identifiers
replaced), and each listed case has a test that fails when the code is broken on purpose.

## Tidy the comments, docs and leftovers

- Claims about other systems without a source, version and date: the permission dialog stopping
  after two refusals (`PermissionGate`), how H10s advertise (`ScanViewModel`), the sensor's epoch
  (`RawRecords.kt`, `docs/raw-format.md`), the sensor's clock going back on reconnecting
  (`MonitorModel`), network time corrections being far below 60 s (`EarlierTrends`), the status
  bar's battery warning and its 15 % (`MonitorTopBar`), the H10's highest accelerometer range
  (`PolarH10Link`), the back-gesture observation in `PlaybackBar` without a date, the sensor
  sending no time per RR interval (`Trend.kt`), and Doze not starting while charging (this
  file).
- Comments describing what is gone: two orphaned doc comments (`CaptureService` above
  `readEarlierTrendsOf`, `MonitorScreen` above a function that no longer exists), "Landscape puts
  the numerics on the right" and "the two layouts" in `MonitorScreen`, "(0.6)" used as shorthand
  in comments.
- Template leftovers: `Theme.kt`'s purple schemes and dynamic colour, which colour the Stop
  dialog's button and the sheet's chips.
- Calls Material 3 1.5 deprecates: `rememberModalBottomSheetState` in `DisplaySheet` and the
  `ListItem` taking `headlineContent` in `DevicePickerScreen`; both still work.
- Names: `raf`, `prefs`, `dir`, `mid` (`AGENTS.md`: whole words).
- `docs/raw-format.md` does not list the values of `end.reason` (`user_stop`, `error`,
  `service_destroyed`).
- `docs/spec.md` 0.3's header names one exception where this file lists three, and `README.md`
  says an update resumes the recording by itself without saying it does not while the app is on
  screen.
- `AGENTS.md`'s rules table covers `.claude/`, but its pointer matches only `.claude/rules/`; the
  raw-format pointer lists `main` and `test` where the table says any source set.
- Decisions not recorded: timing the sweep by the least arrival delay, and folding a cascade into
  one sweep, each with the option it replaced.

Done when each is fixed, sourced or removed.
