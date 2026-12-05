# Backlog

Work that is known to be outstanding. **Curated, not accumulated**: delete an entry when it is
done or stops being true (git keeps the history), so every entry here is still true.

An entry says what is missing, why it matters, and what done looks like. A question whose options
are already known is an entry titled "Decide …", its options written out, until the owner has
chosen; work that waits on one links to it, and the decision that answers it is written then. A
design still taking shape stays here, where it can change in place, until it is decided.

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

## Decide whether CI signs Dependabot's pull requests with a key made for the run

Decision `0059`, Proposed, amends `0010` and `0011`: a pull request without the signing secrets, as
Dependabot's are, is built with a key made for that run, and its APK is not kept, so Dependabot's
pull requests can pass CI; Dependabot's commits are checked again once on master. Not yet run on
GitHub. The options:

- **Accept it.**
- **Store the signing key as Dependabot secrets too**, which hands it to updates no one has
  reviewed.
- **Leave Dependabot's pull requests red.**

Whichever is chosen, a Dependabot pull request is merged with Squash and merge and its description
deleted, and an update to a library the app ships still fails until `THIRD_PARTY_NOTICES.md` is
regenerated. Done when the owner has chosen, and `0059` says Accepted or a new entry replaces it.

## Decide whether to rewrite history to take out the test sensor's real identifiers

The tree now names the test sensor only by placeholders (`AGENTS.md`), but git history, the tags
and any clone keep its real id and Bluetooth addresses, and the id gives the address away. The
options: accept that, or rewrite the history, which means force-pushing and every clone being made
again. Done when the owner has chosen.

## See CI's new checks run on GitHub

Each was checked on the development machine only, and takes effect once pushed:

- **The emulator job** builds the release APK and drives it through `scripts/interruptions.sh`
  (decision `0060`, Proposed), with lint's check of the release build left to the build job. Its
  first run is the first of the release build there, of `adb reboot` on the runner's emulator, and
  of the job's time against its 45-minute limit. It is also the first connected run under the guard
  that lets connected and uninstall tasks run only where `ANDROID_SERIAL` names emulators, which the
  job sets to its emulator's serial.
- **The permission check** fails CI when either APK asks for a permission not listed in `ci.yml`.
- **R8's mapping**, compressed, is attached to the draft release at the next version tag.

Done when each has run on GitHub, and the owner has accepted decision `0060` or replaced it.

## Get ready to release 0.13

- **The README's monitor screenshots** no longer match: the playback bar takes two rows on a phone
  held upright (`docs/spec.md` 0.13 item 23).
- **The README says uninstalling deletes every recording.** From Android 15 the operating system
  offers to keep the app's data (0.13 item 17), so it should say Android 15 and later.
- **Record briefly on the test phone with the release build, the sensor worn.** No sensor sends
  frames on the emulator, so nothing else shows what R8's rewritten libraries do with real frames.
  Installing the release build over the debug one stops `adb run-as` working until the debug build
  goes back on.

Done when 0.13 is released with each done.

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
  The silence check counts from each frame's arrival, not its write, so such a wait does not
  write a stream silent (decision `0028`). Nothing in `docs/raw-format.md` promises lines in time
  order, and `CaptureTimeline` already allows for it.
- In SDK 9.0.0 only the last sample of a frame carries the sensor's own time; the others are
  computed from it in `double` and rounded, and on the first frame of a stream from the nominal
  rate (`PmdTimeStampUtils.getTimeStamps`, read from the SDK's bytecode on 2026-11-28, not
  checked again since).

Done when how long a write and a sync take on the test phone has been measured, which bounds how
late an earlier build's frames may be stamped, and `docs/raw-format.md` says, in its "Notes for a
reader", which of `t_ns` is measured, that frames from builds before the intake thread may be
stamped late, and that lines of different streams need not be in `mono_ns` order, leaving the 1.0
section as written (`docs/rules/raw-format.md`).

## Find why an update sometimes leaves a recording stopped with the app not in front

An update during a recording is meant to resume it by itself (decision `0013`). With the app in
front, One UI sometimes skips telling the updated app, which `docs/spec.md` 0.12 item 3 handles.
With the app not in front, twice on 2026-11-28 the operating system started nothing after the
update, and the recording stayed stopped until the app was opened. Since `docs/spec.md` 0.12 item 7
the watchdog resumes such a recording where the app runs unrestricted, or says it stopped, 5 to
about 9 minutes later. Why the app was not told is unconfirmed, and reinstalling with the launcher
or Settings in front, or with the phone locked and its screen off, did not do it again. The cases
and their logs:
`docs/observations/updates-during-a-recording.md`.

To tell the next occurrence apart, record for each install during a recording: the time; whether
the device was locked and its screen on (`dumpsys window`, `isKeyguardShowing`; `dumpsys power`,
`mWakefulness`); whether the app was in front; `dumpsys activity broadcasts history` around
`MY_PACKAGE_REPLACED`; the event log (`logcat -b events`) for the package's `am_kill` and
`am_proc_start`; and logcat's `CorePackageUpdate` lines. Done when the cause is known, and either
every update resumes the recording, by the broadcast or another way, such as the watchdog, or the
app and README say when it does not.

## Decide whether to accept decision 0058 on resuming

Decision `0058` is Proposed. What rests on it, built and tested, seen on an emulator only:

- **Only a stop an update made within the last hour resumes by itself** after the update
  (`RESUME_AFTER_UPDATE_MS`, `docs/spec.md` 0.13 item 11); any older one is offered. The hour leaves
  room for an update whose broadcast never came and an app opened soon after; it was not the
  owner's choice.
- **A stop for breaking one of Android 17's resource anomaly rules resumes by itself** (0.13
  item 10), as the existing treatment of excessive resource use does, which no decision records.
  The owner may want an anomaly offered rather than resumed, since it could come again.
- **Every end by an error, or by the operating system stopping the service, is offered** (0.13
  item 13), so New recording waits for that offer to be answered (0.11 item 6).

Done when the owner has accepted `0058` or chosen otherwise, and the code and spec agree.

## Decide what happens after a write or a sync fails

Today a recording ended by a failed write or sync stays remembered and is offered on Main and in
its notice (`docs/spec.md` 0.13 item 13). The options:

- **As now**: the recording ends and is offered.
- **Keep trying in the same file for a while**, then end it.
- **End the segment and start one that continues it**, after a pause that grows, deleting any file
  that never got its header.

Also open, whichever is chosen: if a full device keeps the `end` record out of the file, the
recording's row says "cause unknown" while the offer and the notice say an error ended it; and
while the device is still full, the notice's Resume only dismisses it, because recovery cannot yet
tell. A write was never made to fail during a real recording. Done when the owner has chosen and it
is built.

## Close the smaller gaps left in resuming

Each read from the code or reasoned out when resuming was reworked on 2026-12-05, not seen:

- **A process killed between remembering a new segment and writing its first line** still loses
  the earlier recording's offer, or offers an empty file.
- **A segment remembered by 0.12**, which has no start-up count, can be announced once more by the
  broadcast that comes when the app is reopened after a force-stop, while the offer shows too.
- **A device too full to save the app's preferences** cannot keep the mark that a recording that
  may have stopped was said, so the notice can repeat each time the app is reopened after a
  force-stop.
- **A recording that ends with nothing recorded** is released for offering just before it goes to
  the bin, so a look at that moment could offer it; Main looks only after the state is published,
  so it is not normally reached. Moving the bin step ahead of the release would close it, with a
  `try`/`finally` so an exception cannot hold recovery off.
- **When a resume cannot make its file**, the notice repeats the earlier stop's why and when rather
  than saying the resume failed; its Resume still works.
- **The start sent as the app comes on screen** (decision `0056`) can reach a service already
  destroyed in the same process just after a recording an error ended, and then says that stop
  again, as the operating system re-creating the service would.

Done when each is fixed or shown not to matter.

## See the sensor link's recoveries on a phone

Since decision `0057` the app keeps the sensor connected itself, and restarts streams that fail or
fall silent (`docs/spec.md` 0.13 items 4 to 8), all tested against the SDK's own connection
handling or the fake sensor, none seen on a phone:

- **A sensor that takes more than 30 s to appear** connects on a phone that gives an attempt 30 s.
- **A long wait on the test phone**, where the app now makes a 10 s direct attempt each minute, and
  what those attempts cost in battery overnight, which decision `0057` left unmeasured when it
  rejected longer pauses.
- **Stop, then New recording within 10 s**, with ECG starting within a couple of seconds.
- **A silent stream started again**, if one ever falls silent again.
- **Streaming the SDK finds unavailable**, which has never been seen to happen.

Read from the SDK, not run: if a dropout cuts off a settings or start command, the SDK still holds
its lock for up to 30 s, and ECG and motion wait for it after the reconnection, which the app cannot
shorten. The link lets out no failure of a request to connect again, so none is recorded; in
practice the SDK has nothing to throw there. After disconnecting the sensor itself for streaming
found unavailable, it relies on the SDK reporting the disconnection before it asks to connect
again; the SDK's state flow holds 65 reports before it can drop one. Done when each case has been
seen on a phone, or shown not to happen.

## Say plainly while a recording waits for its sensor

Built (`docs/spec.md` 0.13 item 1, decision `0052`) and seen on an emulator with a fake sensor on
2026-12-05. Still open:

- **Seen on the test phone**: the H10 asleep from the start of a recording, and the strap taken off
  during one, each until the notice 5 minutes later.
- **With the device's Bluetooth off**, the card, the notification and the notice still say to put
  the strap on, though nothing can connect (read from the code, not tried). Bluetooth being off is
  written to the raw file (`ble_power`), but nothing on screen reads it.
- **Main's "You won't be told if a recording stops"**, shown while notices are off, does not say
  that the notice that nothing is received is lost too.

Done when both cases have been seen on the test phone, and what the screen says with Bluetooth off
and with notices off has been settled.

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

## Walk the user through exempting the app from battery management

`AGENTS.md` ("Capture") requires it: vendor battery management can end a recording silently, so
the app has to guide the user through exempting it, with the settings paths verified on the
actual device. Main suggests running unrestricted (`docs/spec.md` 0.11 item 5, decisions `0040`
and `0041`), and warns while Restricted, Sleeping apps or Deep sleeping apps would end a recording,
naming a stop deep sleep made (`docs/spec.md` 0.12 item 11, decision `0047`). What each of One UI
9's battery settings did to a recording on the test phone, where each is and the ways out of each
are in decision `0047`'s Evidence.

Still open:

- **How long unused puts an app to sleep or deep sleep by itself** has not been tried.
- **A restart of only Android's system process is still put down to battery optimisation**, read
  from the code when the two changes were put together on 2026-12-05, not tried. Main's suggestion
  and the offer to resume tell a restart by the device's uptime (`EndingNote.batteryMayBeWhy`),
  which such a restart leaves running on, while resuming tells it by Android's count of start-ups
  (`StartUp`, decision `0058`). Its stop leaves no record of the process's exit, so it counts as one
  of unknown cause, which the suggestion follows.

Done when the first has been tried on the test phone, and the second is told apart as resuming
tells it.

## Fit the monitor at the default text size and larger

Built (`docs/spec.md` 0.13 item 24) and seen on an emulator on 2026-12-05 with a reference
recording in the viewer, in portrait at 1.0 and 2.0 and in landscape at 2.0. What was seen on the
test phone before, on 2026-12-01: `docs/observations/the-monitor-at-larger-text-sizes.md`. Still
open:

- **What the viewer's top bar shows** (see "Make it plain what on the monitor is live and what is
  past").
- **Text held at 1.3 times the default on a screen lower than 480 dp** rests on decision `0054`
  (see "Decide on decision 0054's proposals for the monitor").
- **An RR scale end of five digits** stands one digit into the trace. It takes an automatic range
  of 10,000 ms or more, as when values sent without skin contact are shown.

Done when the monitor and the viewer have been seen in portrait and landscape on the test phone at
the default and the largest font scale, and in US English, with the beep failing and battery
optimisation on: nothing cut off, nothing overlapping, and Stop and the lock always whole.

## Decide on decision 0054's proposals for the monitor

Decision `0054` is Proposed. Built on it and seen on an emulator only (`docs/spec.md` 0.13 items 23,
24 and 28):

- **Neighbouring top-bar icons share one target and one tip**, or each gets a target of its own,
  which costs about 96 dp of chart height. The shared tip takes the connection's colour for the
  whole tip, so the sensor's name is drawn green, amber or red with it.
- **The timeline takes touches 24 dp over the foot of the chart**, so a tap there seeks and leaves
  live where it used to read the chart under the finger; or it takes touches only within the bar,
  which takes 24 dp more from the traces.
- **Text grows no larger than 1.3 times the default on a screen lower than 480 dp**; or the largest
  text there too; or a cap however the phone is held.
- **The monitor runs left to right and writes its numbers in 0 to 9 in every language**; or the
  language's own digits, in another font, with digits that shift; or the traces mirrored too; or a
  monospaced font that has those digits too, which `0054` does not list and would mean finding one
  for each script, and its licence.

Done when the owner has chosen, and `0054` says Accepted or a new entry replaces it.

## Decide what the gap count counts

The gap count on the monitor's top bar, in the notification and on Main's card for the running
recording ("Gaps N", or the count beside the gap icon) is the number of `gap` records in the
segment being written, kept by `CaptureStateTracker` (`CaptureTimeline.kt`), which says less than it
seems to:

- A record is one stream, so one disconnection adds up to three, for ECG, motion and heart rate
  (`CaptureSession.disconnected`).
- A record is written when its stream resumes, so the count does not move during an outage, and
  a dropout still open at Stop is only in the end record's `open_gaps`, never counted.
- It starts again at 0 in each segment of a resumed recording, though the tip says it counts the
  whole recording's gaps, and it does not count interruptions.
- Samples lost while a stream stayed connected are not recorded as gaps (`docs/raw-format.md`),
  and a stream that goes silent while connected is written as a `stream_silent` event, not a gap
  (decision `0028`), so a count of 0 does not mean nothing was lost.
- A record's `reason` is whichever the SDK reported first for that stream, not what caused the
  dropout: a stream's gap keeps the reason it was opened with (`SegmentCapture.openGap`). In
  `raw-reference/2.1/20261130T160236Z-f075.jsonl` (2026-11-30) the device's Bluetooth was switched
  off twice. The first time ECG and motion failed about 23 ms before the disconnection was
  reported, so their gaps give `stream_error` and heart rate's `disconnected`; the second time the
  disconnection came first, and all three give `disconnected`. Seen in that one recording; why the
  SDK's order varies is unconfirmed. So counting a disconnection once means grouping the gaps that
  overlap in time, not counting those whose reason is `disconnected`.

Candidates are the number of dropouts, counting a disconnection once, and the time they lost,
each across every segment of the recording and counted from the moment a dropout begins. This is
read from the code, 2026-11-28, and was seen on the test phone the same day: Bluetooth switched off
for 6 s at 19:23:25 lost about 12 s of each stream and moved the count from 0 to 3, one `gap`
record per stream, and only once the streams resumed; replayed from inside the gap, it read 0.
On 2026-12-01 a test recording resumed into seven segments, after a force-stop and five installs,
was "interrupted 6 times, 20s not recorded" on Main while the card and the monitor both showed a
gap count of 0.
Done when the owner has chosen what it shows, and the top bar, the notification, Main's card, the
tip and `docs/spec.md` agree.

## Decide how the monitor shows an interruption between segments in the past

Playing a finished recording, or the running one's past, through the time between two of its
segments, the waveform rows go blank as it passes (decision `0053`), but the top bar's connection
icon still shows Connected, and the waveform readout gives only a time there, not "gap". Setting
the connection to unknown would show "Waiting for the sensor" in amber, which is wrong for a
recording that is over, so an interruption needs a wording, an icon and a colour of its own. The
options:

- **A connection state of its own**, such as "Not recording" or "Interrupted", with an icon and a
  colour chosen under decision `0043`, where amber is for warnings and faults.
- **No connection icon at all** over an interruption.
- **The last state, greyed out.**

Under any of these, the waveform readout would say "gap" over the interruption, as the heart-rate
row does. Whether the gap count includes interruptions stays with "Decide what the gap count
counts". Done when the owner has chosen and it is built.

## Confirm the `SessionStart` hook in a fresh Claude Code session

It can only fire at session start, so it has not been observed working. Run
`git config --unset core.hooksPath`, start a session, and check that `git config core.hooksPath`
prints `.githooks` again (decision `0002`). Done when seen working; if it fails, record what was
observed.

The other mechanism this entry used to track, the path-scoped pointer, was seen working on
2026-11-27: writing a file under `docs/decisions/` brought the pointer from
`.claude/rules/decisions.md` into the session (decision `0001`).

## Make scrubbing hold up when interrupted

Fixed (`docs/spec.md` 0.13 item 18), with tests, and seen on an emulator only. Done when each case
in `docs/observations/scrubbing-the-monitor-on-the-test-phone.md` has been tried again on the test
phone, none leaving the monitor stuck or showing another moment: a drag cut short by turning the
device, scrubbing near now with Bluetooth off, and a quick drag from live; and letting go of the
timeline inside a dropout that is still going on.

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
device's battery show now (`readDeviceStatus` in `MonitorTopBar.kt`), in the same style beside
them. The only sign of being in the past is the grey LIVE at the bottom. A sweeping row adds to it:
even live, the part right of the cursor is the sweep before.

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

## Keep the monitor's indicators current

Both fixed (`docs/spec.md` 0.13 item 27), with tests, and seen on an emulator only. Done when each
has been tried on the test phone, as in
`docs/observations/the-monitors-indicators-on-the-test-phone.md`: the clock's 12- or 24-hour format
and the time zone changed in Settings while the monitor shows, and a stop question opened from the
notification left unanswered before a new recording.

## Fix smaller inconsistencies in the monitor

The four found are fixed (`docs/spec.md` 0.13 items 19 to 21, decision `0053`), with tests, and
seen on an emulator only. Done when a waveform row has been watched playing through a gap on the
test phone, at live and in the past, and the monitor opened there with a trace of five rows draws
at once.

## Give every control on the monitor's playback bar a 48 dp target

Built (`docs/spec.md` 0.13 item 23): on an emulator, with a reference recording in the viewer in
landscape at a font scale of 2.0, every clickable node took at least 48 by 48 dp (uiautomator,
2026-12-05). Sharing a target between neighbouring icons, and the timeline's reach over the chart,
rest on decision `0054` (see "Decide on decision 0054's proposals for the monitor"). Done when every
control on the live monitor's and the viewer's bars takes at least 48 by 48 dp in portrait and
landscape at the default and the largest font scale, read with uiautomator on the test phone.

## Make the monitor usable with TalkBack and readable in low light

Built (`docs/spec.md` 0.13 items 25 and 26), with tests; not tried with TalkBack anywhere. Done when
TalkBack reaches and names every control of the live monitor and the viewer on the test phone.

## Smaller fixes on the picker and resume screens

All three seen on the test phone on 2026-12-01
(`docs/observations/the-picker-and-a-right-to-left-locale-on-the-test-phone.md`) are fixed, and
each seen on an emulator only: the picker goes on once Bluetooth is allowed in Settings and keeps
its scan as the device is turned (`docs/spec.md` 0.13 item 31), and in a right-to-left language
with other digits the monitor runs left to right with 0 to 9 (0.13 item 28), which rests on
decision `0054`. Done when tried on the test phone: Bluetooth granted in Settings, the device
turned with an H10 listed, and, in Arabic (Egypt), the live monitor's top bar, playback bar,
timeline and heart-rate label.

## Measure the monitor's work and take it off the main thread

Found by reading, not measured:

- The monitor's readers fold every line and copy the whole kept waveform window on the main
  thread, about 350 KB a line for one 40 s sweep by arithmetic; replay at 8× and a cascade of
  several rows multiply that. Only reading and decoding run elsewhere (`flowOn(Dispatchers.IO)`).
  The service's own reader folds on the main thread too.
- Opening the monitor runs two reads of the file's end, of what the traces show and of all that is
  kept, both folded on the main thread.
- Each frame, each trace allocates two `Path`s and a list of runs, and each trend row scans its
  whole history, earlier segments included, although at 15 to 60 minutes a row moves about a pixel
  every few seconds.

Nothing is read for the monitor while it is not on screen any more (`docs/spec.md` 0.13 item 22).
One version of that work folded on `Dispatchers.IO` with `conflate`, and the traces filled 352 to
498 ms after opening on an emulator, against 160 to 810 ms with folding left on the main thread
(measured while it was built, 2026-12-05, and not since). Done when an allocation and CPU trace of the
monitor on the test phone, live and replaying, has been recorded before and after, and folding and
copying happen off the main thread, at most once per frame.

## Prove a recording holds up on a low-end phone, and keep a frozen screen from ending it

On a slow phone the screen should lag before the recording does. Capture writes on its own
thread and the screens only read the file, so a slow screen does not hold up a write, and the
load is light: about 8 lines and 10 KB a second. Not measured, and three risks remain:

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
- **A busy main thread holds up reconnecting.** SDK 9.0.0 calls `deviceConnecting`,
  `deviceConnected` and `deviceDisconnected` on the main thread, and checks the features that start
  the streams only once `deviceConnected` has returned there (`BDBleApiImpl.startDevicesStateMonitor`,
  read from its bytecode, review of 2026-12-05). So a main thread stalled at the moment the sensor
  connects or reconnects delays ECG, motion and heart rate by as long, and the connection is stamped
  that late, since the link stamps a callback on the thread that calls it. The gap record still
  covers the stretch, and frames already streaming arrive on Bluetooth's own thread, unaffected. How
  long the main thread stalls on a slow phone is not measured. Capture in its own process would
  remove this; moving the service's readers off the main thread only lessens it.
- **Nothing has run on a low-end phone.** The test phone is a flagship.

Done when the service runs nothing on the main thread; the fake-sensor recording test passes on
an emulator with one core and about 2 GB, under CPU and storage load from `adb shell` and with the
monitor replaying at 8×, including a dropout while the main thread is busy; a low-end phone has
recorded a night whose `t_ns` has no hole outside a gap record; no run's exit records
(`adb shell dumpsys activity exit-info com.benwrk.jabjotjai`) show an ANR; and whether capture
moves to its own process has been decided from those results.

## Decide how far back a resumed recording's timeline reaches

`docs/spec.md` 0.6 item 4 says the timeline runs from the start of a resumed recording's first
segment. While it runs, the code follows the chain back only until a segment started more than
6 h before the current one (`TREND_HISTORY_NS`), or 200 segments, so a night resumed in its first
hour and again after six loses its start until it has stopped; viewed once finished, it is read
whole (`readRecordingTrends`). The bound exists because every resume reads the earlier segments
again: 60 to 70 MB a second on the test phone, so six hours, about 220 MB, takes 3 to 4 s. Whether
a restart came between two segments is guessed from their clocks differing by more than 60 s, so
setting the device's clock by more than that without a restart would misplace an earlier segment.
A count of start-ups in the header would replace the guess. `Settings.Global.BOOT_COUNT` counted a
restart of only the system process as well on an API 37 emulator, and the app now keeps it beside
the segment it remembers, not in the header (`StartUp`, decision `0058`).
None of this is in a decision. A test pins the 6 h bound for a running recording and its absence
for a finished one (`EarlierTrendsTest`); none pins the restart test's 60 s.

Done when the owner has chosen, the spec and code agree, a decision records the bound and the
restart test with their rejected options, and tests pin both.

## Decide how accurate running dynamics and distance must be before the app shows them

The spec lists for later running dynamics from the sensor's accelerometer, and a watch's record of
a workout on the recording's timeline. Each needs a target for accuracy, and something to check
it against, before it is built. The treadmill run of 28 November
(`docs/observations/the-treadmill-run-of-28-november.md`) has no ground truth for either: Garmin's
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
`CaptureService` ("The elapsed time is part of the text") still describes it. Only with the heart
rate hidden on the lock screen (0.13 item 2) does the notification say how long the recording has
run, "Recording for 2h15m", and only while the device is locked or its screen off. The spec also
does not say that heart rate and RR leave the notification while the screen is off
(`NotificationContent.of`). Done when the owner has chosen, and the spec, the code and its
comments agree.

## Check the battery request against Google Play's policy before publishing there

The app asks the operating system to let it run unrestricted with
`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, under the `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
permission (decisions `0017` and `0040`). Android's page on Doze states Google Play's rule: "Google
Play policies prohibit apps from requesting direct exemption from Power Management features ...
unless the core function of the app is adversely affected" (developer.android.com/training/
monitoring-device-state/doze-standby, "Support for other use cases", read 2026-12-01). Its table of
acceptable uses has no row for recording health data; the nearest, a companion app keeping a
connection to a device, is for "providing the peripheral device internet access". No Play policy
page of its own was found. On the test phone a night held with battery optimisation on
(`docs/spec.md` 0.1), which argues against Doze breaking the app's core function there. The other
way in, `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, opens the list of apps and needs no
permission, and the page does not restrict it. Done when the app is published on Google Play with
either that list in place of the request and the permission dropped, or the request accepted by
Play's review; nothing is needed while it is released only on GitHub.

## Hear the beat beep in the background on Android 17

Android 17 silences what an app plays in the background unless its foreground service was started
by the user or while the app was on screen (developer.android.com/about/versions/17/changes/bg-audio,
read 2026-12-05). The app now starts the capture service again whenever it comes on screen during a
recording (`docs/spec.md` 0.13 item 16, decision `0056`), and on an emulator Android stopped muting
the beep's track once the app had been opened; no sensor was attached, so nothing was heard.
Still open:

- **Heard on the test phone** (Android 17, One UI 9), which may differ from Google's emulator
  image: a recording started from the app, and one that resumed by itself after an update, after
  opening the app once and leaving it; and whether one resumed after a restart of the device beeps
  once the app has been opened, since the page says audio from a service started at boot "will be
  suppressed".
- **Android's source notes that background audio may later be limited to certain foreground
  service types**, and the capture service's type, `connectedDevice`, may then stop being enough.

Done when heard so on the test phone.

## Decide whether to say that a resumed recording's beep waits for the app to be opened

A recording that resumed by itself beeps in the background only once the app has been opened
(`docs/spec.md` 0.13 item 16), and nothing says so; the setting's hint
(`display_beep_background_hint`) and 0.1 item 2 say the beep goes on in the background "until the
recording stops". The options:

- **Leave it as it is.**
- **Say so on Android 17 and later**, in the setting's hint, the "Recording resumed" notice, or
  both. An update, or Android re-creating the service, posts no such notice today.
- **Play the beep as an alarm.** Android waives the rule for `USAGE_ALARM` when the app holds the
  exact-alarm permission, so it would sound without the app being opened, but it would follow the
  alarm volume instead of the media volume, against decision `0009`.

Done when the owner has chosen, and the hint and the spec agree with what the app does.

## Decide whether releases carry the debug APK

Each release carries `jabjotjai-<version>-debug.apk` beside the release build, signed with the
same key and with the same application id, so it installs over the release build. A debuggable
app's private files, the recordings included, can be read over USB with `adb run-as`, which is how
recordings have been copied off the test phone so far. That may be the intended way out until the
app can export (decision `0008` is open on moving recordings), but the release notes do not say
so. Done when the owner has chosen, and the notes say why it is there, or it is gone.

## See the offer to keep the app's data on uninstalling, on the test phone

From Android 15 uninstalling offers Keep app data (`docs/spec.md` 0.13 item 17), seen on an API 37
emulator with a backup to restore. Not seen: One UI's uninstall dialog, Android 13 or 14 on a device
(read in AOSP only), and reinstalling after uninstalling during a recording, which by the code
offers that recording rather than resuming it. Try it with a copy of the app that holds no real
recordings: the box starts unticked, `adb uninstall` does not ask, Clear data still deletes
everything, and data kept needs a reinstall signed with the same key and not an older version.
Done when seen on the test phone.

## Decide whether Android 13 and 14 get the offer to keep data

There, installing the app again counts as a new install, and Android clears a new install's data
before restoring its cloud backup, which holds only the display settings, so every recording kept
would go; so the offer is made only from Android 15. Two ways to make it there too, each changing
how backup works:

- **Give the app its own backup agent**, so a restore does not clear its data first.
- **Stop the cloud backup of the display settings** (decision `0019`), so a reinstall has nothing
  to restore.

Done when the owner has chosen, or left it as it is.

## Decide the notification channel's importance

The channel is `IMPORTANCE_LOW`, which Android documents as showing "potentially in the status
bar (see shouldHideSilentStatusBarIcons())" (`NotificationManager.java`, SDK 37 source, read
2026-11-28), so a user who hides silent notifications' icons does not get the status-bar heart
that `docs/spec.md` 0.1 item 4 promises. A higher importance may make a sound or a heads-up
notification. One UI 9 on the test phone has no setting to hide only silent notifications' icons,
so there the heart showed all day
(`docs/observations/the-recordings-status-bar-icon-on-one-ui-9.md`); on a device that has one,
neither importance has been seen. Done when the owner has chosen.

## Replace the placeholder launcher icon with a designed one

Since 0.10 the launcher icon is the app's own drawing, but a placeholder: a lowercase j drawn as a
heartbeat, its dot the live mark (`ic_launcher_foreground.xml`, also its themed, single-colour
layer). The template's bitmap icons are still in `res/mipmap-*dpi`, their licence not checked: with
a minimum SDK of 33 the adaptive icon in `mipmap-anydpi` is the one drawn, so they look unused, but
they are still packaged. Done when the owner has chosen a designed icon, it reads at the launcher's
small sizes and in a themed launcher, and the template's bitmaps are gone.

## Split CaptureService and narrow Capture

`CaptureService` (772 lines) holds the service's life and wake lock, the header, the live reader
and the earlier-file reader, the notification and the beep, and loads display settings before
`startForeground`. `Capture` carries monitor types (`MonitorSnapshot`, a mutable
`CaptureTimeline`), and the screen writes into it for the service to read (monitor visibility,
replay beats), so `capture` and `monitor` depend on each other. The service reaches the sensor
through `SensorApi`, which the `Application` supplies, so tests give it a fake sensor (decision
`0021`). The segment-to-file-name mapping is written in four places.
`UpdateReceiver` and `onStartCommand` read files and the operating system's exit records on the
main thread,
and `onDestroy` waits for the capture thread with no time limit. The watchdog's alarm is moved on
from the capture thread, and `AlarmManager` waits on Android's system process, which can hang for a
minute before it is restarted, as one did on an emulator on 2026-12-05; the minute's note that the
segment is still captured is written first, but the alarm call belongs off the capture thread.
Nothing tests that a second Stop leaves the first to finish (`CaptureService.stopping`). Done when
the service composes a live reader, a notifier and a beep loop, each plain Kotlin and tested;
`Capture` holds only the capture's state and live reading, with no dependency back from `capture`
to `monitor`; one class names the raw directory's files; the SDK is supplied from outside the
service (a decision says how, under `AGENTS.md`'s rule against switches in shipped builds); and
that main-thread and capture-thread work moves off them.

## Let the fake sensor's clock start again on cue

Decision `0021` promises a fake sensor whose clock can restart on cue, as an H10's does whenever it
shuts down (`docs/raw-format.md`, "Three clocks"). The fake sensors can now fail a stream and drop
out, but not that. Done when a test can restart the fake sensor's clock during a recording and
check what the file and the monitor make of it.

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
- **A segment is cut into one-minute chunks** (decision `0022`), which are not yet something the
  app knows. Today one file is one segment, and a boundary between files is an interruption, so
  chunks chained as a resumed recording's segments are would each count as one (review of
  2026-12-05): Main would count every boundary (`Recording.interruptions`), heart-rate and RR rows
  would break at each, a running recording's timeline would reach back only 200 files, each new
  running file would put a rewinding monitor back to live, and each new file's reader would read
  every earlier one again. A connection dropped in a new file before its first frame would get no
  gap record; one already open at a boundary is listed in the old file's `end` record, `open_gaps`,
  but its closing `gap` record would be missing. The past reader does follow chained files, so a
  finished recording would play through. So a chunk would first need to be its own thing: the
  segment's id with a chunk number rather than `continues`, one reader that walks a segment's files
  as one, and gap state carried across the boundary. The other way is to keep one `.jsonl` per
  segment and compress and upload closed ranges of it, which needs no change to the readers.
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
are one minute or ten, which would do if live always comes from the device, or whether there are
chunks at all; deleting a `.jsonl` once its compressed copy is verified, which `AGENTS.md`'s rule
that a written file is never changed should then allow in words; the internet permission and the
README's "No internet access"; and encrypting chunks before they leave the device. Done when the
owner has settled these and a decision records them.

## Choose the time base for derived output before the first detector

The mapping from a record to a time (`timeMonoNs`, and `receivedAt` in `RawReader.kt`), the shift
between segments (`clockShiftNs`) and the mapping from the sensor's clock to the device's
(`ArrivalDelay` in `MonitorModel`) are each written where the monitor needed them. A detector
works on the sensor's clock, while the beep and the heart's flash run on the device's
(decision `0009`), so without one shared mapping a detector-driven beep would need a second one.

None of the clocks runs unbroken through a recording. An H10's clock starts again from its default
whenever the sensor shuts down (`docs/raw-format.md`, "Three clocks"), so sensor time maps onto the
device's clocks only within one stretch of the sensor staying on; `wall_ms` jumps when the device's
clock is set, and `mono_ns` starts again when the device restarts (`clockShiftNs` guesses which).
Whichever clock is chosen, the mapping has to be carried across each of these breaks, or derived
output has to stop at them as analysis stops at a gap.

Where a reader starts changes what it works out, too. Each `MonitorModel` places beats with a
`BeatSchedule` of its own, whose placing of a beat depends on the beats before it, and the capture
service's reader starts at the file's first line, the past reader 40 s before the playhead and a
scrub step 10 s before. Run on the reference recordings, the last beats placed from the first line
and from 10 s back differed by 48, 101 and 129 ms in the three 1.2 files, and after a made-up 1.5 s
stall the reader from the first line was still about 1.2 s late some 500 s later, while one started
48 s before the end was on time (review of 2026-12-05). The effect today is small: the 10 s reader
shows a paused moment, where the heart does not flash and the beep is silent, and decision `0009`
accepts beats staying late after a late report. But a detector added where beats are worked out
today would be one implementation with several answers, its filters and thresholds depending on
where it started. Decision `0009` and `docs/spec.md` ("Later") already make detectors
version-stamped overlays; what is missing is that derived output is worked out once per segment,
from its first line, by one reader that writes the overlay, which every screen then reads, with
detectors kept out of `MonitorModel`.

Done when one module in `raw` holds these mappings, with tests, and a decision says which clock
derived overlays are stamped in, and that each is worked out once per segment, from its first line,
by one writer.
