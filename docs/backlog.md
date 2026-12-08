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

## See CI build a pull request with a key made for its run, on GitHub

Every pull request, whether or not its run can read the signing secrets, is built, tested and
linted with a key made for that run, keeps no APK, and fails if an APK carries the stable key
(decisions `0059` and `0073`). Not yet run on GitHub. Done when a pull request, such as one of
Dependabot's, has been built so there, its APKs checked and none kept.

## See R8's mapping attached to a release on GitHub

The release build's R8 mapping, compressed, is attached to the draft release at the next version
tag; nothing has tagged since it was added. The other checks added with it ran green on GitHub on
2026-12-08, the emulator job driving the release build through `scripts/interruptions.sh`, restart
included, in 14 minutes (decision `0060`). Done when the next tag's draft release carries it.

## Get ready to release 0.13

- **The README's monitor screenshots** no longer match: the playback bar takes two rows on a phone
  held upright (`docs/spec.md` 0.13 item 23), the device's battery stands at the top bar's end
  beside Stop even at live (0.13 item 46), and the timeline draws its gaps in dim grey (0.13 item 58).
  The viewer's playback bar has the beep's speaker and volume, and its beep is not in the README's
  features (0.13 item 67).
- **The README says "gaps" for the count on the monitor and in the notification**, which is the
  recording's dropouts and says "Dropouts" since 0.13 item 49, and does not say that the notification
  shows how long the recording has run, which it does since 0.13 item 61, or that it has Mute beep or
  Unmute beep beside Stop, which it has since 0.13 item 68.
- **The README's screenshots of Main and a recording's page give lengths in two units**, where they are
  written in three since 0.13 item 60.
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

## Move the raw format to schema 3.0: the time zone and the build in the header, and gap renamed dropout

One major version, so the format changes once (decision `0079`):

- **The time zone in each segment's header** (decision `0069`): the zone the device was in when the
  segment started, as the zone's id only, while every time in the file stays UTC and the app keeps
  showing times in the device's current zone. Every recording made until it is built stays without
  its zone. Still open in `0069`: whether a change of zone during a segment gets a record of its own.
- **The build that wrote the segment in its header**, beside `app`, which goes on naming the version:
  a field `build` holding `commit`, the commit it was built from, taken from git when it is built, and
  `uncommitted_changes`, true when the tree had changes not committed. A build made outside a git
  checkout leaves `build` out. A segment written between two releases then no longer passes for the
  earlier release's.
- **The `gap` record renamed `dropout`, and the `end` record's `open_gaps` renamed `open_dropouts`**,
  their fields as they are, so the format says what the screens say. A 3.0 reader renames them in 1.x
  and 2.x files as it reads them (decision `0006`).

Not built yet. It takes a section in `docs/raw-format.md`, the decoders that upgrade older files,
`RawCodecTest` and a 3.0 reference recording (`docs/rules/raw-format.md`), and the code that mirrors the
schema's names, such as `GapRecord`, takes the new ones; the build reads the commit and the state of the
tree from git. Done when 3.0 is written and read, and `0069`'s open question is answered.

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
  than saying the resume failed; its Resume still works. New recording that cannot make its file is
  said apart from it: as ended, with nothing to resume (`EndedNotice`).
- **The start sent as the app comes on screen** (decision `0056`) can reach a service already
  destroyed in the same process just after a recording an error ended, and then says that stop
  again, as the operating system re-creating the service would.

Done when each is fixed or shown not to matter.

## See the sensor link's recoveries on a phone

Since decision `0057` the app keeps the sensor connected itself, and since decision `0080` connects it
again for a stream that fails or falls silent (`docs/spec.md` 0.13 items 4 to 8 and 63), all tested
against the SDK's own connection handling or the fake sensor. Seen on the test phone on 2026-12-08
(`docs/observations/the-0.13-build-on-the-test-phone.md`): a sensor asleep for over 2 minutes of a
recording connected once put on, and New recording 4 s after Stop had ECG 6 s after its start, as
any start does. Still open:

- **A long wait on the test phone**, where the app now makes a 10 s direct attempt each minute, and
  what those attempts cost in battery overnight, which decision `0057` left unmeasured when it
  rejected longer pauses.
- **A missing stream got back by connecting again**, if one ever fails or falls silent alone, and
  whether the next connection's ECG and motion then wait for a stop command the SDK sent as the failed
  stream ended.
- **Streaming the SDK finds unavailable**, which has never been seen to happen.

Read from the SDK, not run: if a dropout cuts off a settings or start command, the SDK still holds
its lock for up to 30 s, and ECG and motion wait for it after the reconnection, which the app cannot
shorten. The link lets out no failure of a request to connect again, so none is recorded; in
practice the SDK has nothing to throw there. After disconnecting the sensor itself for a missing
stream, it relies on the SDK reporting the disconnection before it asks to connect again; the SDK's
state flow holds 65 reports before it can drop one. Done when each case has been seen on a phone, or
shown not to happen.

## Say plainly while a recording waits for its sensor

Built (`docs/spec.md` 0.13 item 1, decision `0052`) and seen on an emulator with a fake sensor on
2026-12-05. Still open:

- **Seen on the test phone** on 2026-12-08
  (`docs/observations/the-0.13-build-on-the-test-phone.md`): the H10 asleep from the start of a
  recording, until the notice a minute later (`docs/spec.md` 0.13 item 54, decision `0071`); and the
  strap taken off during one, which the H10 answers by sending on without skin contact: the monitor
  and the notification showed dashes for the heart rate, the notice of no skin contact came a minute
  later, and it went once the strap was on again (0.13 item 55, decision `0072`). Not noted there:
  Main's card, the beep and the heart's flash while the sensor reported no skin contact.
- **Seen on the test phone with the device's Bluetooth off**: the request to turn Bluetooth on
  before New recording, and the card, the monitor, the notification and the notice after a minute
  while it is off (`docs/spec.md` 0.13 item 32, decision `0061`), each seen on an emulator only.
  Main's card after Bluetooth comes back on was not looked at there either. The notice was seen on
  the test phone on 2026-12-08, while it still came after 5 minutes (decision `0071`).
- **The notice that nothing is received keeps the cause it was posted with**: switching Bluetooth on
  (or off) while it shows leaves it saying the old cause until something is received, as it already
  does for whether the sensor is connected. So does the notice of no skin contact through a dropout,
  or Bluetooth turned off, that follows it (decision `0072`). Saying the new cause in place would
  need the notice posted again with `setOnlyAlertOnce`, and only while it is still shown, as it is
  already said again when the streams missing change (decision `0095`).
- **Main's "You won't be told if a recording stops"**, shown while notices are off, does not say
  that the notices that nothing is received, or that there is no skin contact, are lost too.

Done when each case has been seen on the test phone, and what the screen says with notices off has
been settled.

## Decide whether to accept decision 0066 on the notification's channel

Decision `0066` is Proposed: it keeps the notification's channel at low importance, with no sound
(`docs/spec.md` 0.1 item 4), built, and seen in tests or on an emulator only. Still to see on a
device that can hide silent notifications' icons, such as a Pixel: whether a promoted notification
keeps its heart with them hidden, as AOSP's source reads, and whether an unpromoted one loses it.
Decision `0065`, which keeps the notification on Android's template with no icons so it can stay a
Live Update, is accepted; what promotion does on devices other than the test phone is still not
known.

Tried and not committed: a new channel at `IMPORTANCE_DEFAULT` with no sound or vibration, each post
silenced as AndroidX's `NotificationCompat.Builder.setSilent(true)` silences it (the group `silent`,
alerting only through a summary). On emulators started for it on 2026-12-08, an API 37 image
(`CE2A.260420.051.A3`) and an API 36 image (`BE2A.250530.026.D1`), the notification logged
`notification_alert` with buzz, beep and blink 0, peeked on neither ("PEEK suppressed: importance <
HIGH"), showed on the lock screen with silent notifications hidden, kept its icon with silent icons
hidden, and stayed promoted on API 37; neither image can pulse. But on the API 36 image the notice
that nothing is received, posted while it showed, was made silent: it gained the flag `SILENT`, which
the app does not set, logged beep 0 with mute reason 2048, `MUTE_REASON_FLAG_SILENT`
(`NotificationAttentionHelper`, android16-release, read 2026-12-08), and was grouped with the
recording's notification under `g:Aggregate_AlertingSection`. With the channel lowered to Silent in the
settings, the same notice beeped, beep 1 and mute reason 0, and was not grouped; with the notification
in a group of its own, `recording`, it was still silenced. On the API 37 image the notice beeped though
grouped. Mechanism unconfirmed: Android 16 groups an app's notifications by section (`GroupHelper`), and
where the notice's flag is set was not found in the source read.

Done when the owner has accepted `0066` or chosen a way to keep the icon that leaves the notices
heard on Android 16, and it says Accepted or a new entry replaces it.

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

Built (`docs/spec.md` 0.13 item 24). On the test phone on 2026-12-08 the monitor and the viewer
fitted in portrait and landscape at 1.0 and 2.0, in British and US English, Stop and the lock whole
(`docs/observations/the-0.13-build-on-the-test-phone.md`); a tall trace crossing its label is left
as it is (`docs/wont-fix.md`). Still open:

- **The top bar with the beep failing**, whose warning takes room there, has not been seen, since
  the beep cannot be made to fail from outside the app.
- **An RR scale end of five digits** stands one digit into the trace. It takes an automatic range
  of 10,000 ms or more, as when values sent without skin contact are shown.

Done when each is settled, and the top bar has been seen with the beep failing.

## See dropouts counted and said stream by stream on the test phone

Decision `0064` makes the count the recording's dropouts, and decision `0078` settles what it left
open: a minute without any one stream is said in the heard notice, naming it, and shown on the
monitor, Main's card and the notification; the wait for a stream's first frame counts in full as a
dropout once it passes a minute, after Start as after a resume, and an interruption ends at the
resumed segment's start again; a silence that ends by itself does not count. Seen in tests only.

On the test phone on 2026-12-08, before `0078`, Bluetooth switched off during a recording showed one
dropout on the monitor and "dropped out 1 time, 2 minutes 28 seconds not recorded" on Main's row,
and the timeline's gap grew (`docs/observations/the-0.13-build-on-the-test-phone.md`). Still to see
there:

- **The H10 asleep at Start for over a minute**: one dropout from the start, counted at the minute,
  on the monitor's count, the notification, Main's card and row, the recording's page and the
  timeline.
- **A resume**: the interruption on Main's row ending at the resumed segment's start, where the build
  tried counted the wait for its first frame too (8 s after the update on 2026-12-08).
- **A stream missing while the others come**, if one can be made to: the notice naming it, and the
  monitor, Main's card and the notification saying which.
- **The recording's page** with dropouts.

Done when each has been seen there, and the words for a missing stream judged (`0078`, "Open").

## Close the smaller faults left in counting dropouts and in the bin

Each read from the code on 2026-12-05, not seen; none loses or misreports a recording:

- **Counting a file's dropouts cannot stop part-way through it** (`DropoutCounts`). A count that a
  newer listing cancels finishes its file, so a file can be read twice at once, and the capture
  service's count of a resumed recording's earlier segments goes on reading after the recording
  ends. The first time Main opens with counting in place, every finished segment is read once in
  the background, about 310 MB a night. It wastes time only.
- **The count files of recordings deleted permanently stay in the app's cache.**
- **A chain of more than 200 segments** still undercounts its dropouts without saying so.
- **A restore that leaves a file behind in the bin deletes the bin's note first**, so the leftover's
  30 days start again. Nothing is lost.

Done when each is fixed or shown not to matter.

## Confirm the `SessionStart` hook in a fresh Claude Code session

It can only fire at session start, so it has not been observed working. Run
`git config --unset core.hooksPath`, start a session, and check that `git config core.hooksPath`
prints `.githooks` again (decision `0002`). Done when seen working; if it fails, record what was
observed.

The other mechanism this entry used to track, the path-scoped pointer, was seen working on
2026-11-27: writing a file under `docs/decisions/` brought the pointer from
`.claude/rules/decisions.md` into the session (decision `0001`).

## Find why the ECG's gain changes within a gap at live but not when it is replayed

Seen on the test phone with the 0.13 build: at live, about 7 s into a gap, the ECG row's automatic
gain went from ×0.25 to ×0.5, and the trace already drawn before the gap was drawn again at double
the height. Replaying the same gap, the gain did not change. The same moment should be drawn at the
same gain, live or replayed. Mechanism unconfirmed. A lead, not a finding: `AutoScale` takes a larger
step once one has fitted for 8 s (`RAISE_AFTER_NS`), judged from the last 8 s of samples by each
trace's own newest, and is updated by the screen's own clock, so what it is given during a gap may
differ between a trace that stops growing at live and one read up to a playhead. Done when the cause
is known and a gap is drawn at the same gain at live and replayed, with a test.

## Find why the first ECG after a reconnection starts far above the baseline

Seen on the test phone with the 0.13 build: after a reconnection, the ECG's first samples start far
above the baseline and settle onto it over about 1.5 s. The monitor draws that stretch clipped, as a
white line along the top edge of the ECG row, through the row's label (`MonitorColors.Clipped`).
Mechanism unconfirmed: it may be the sensor settling as its stream starts again. Done when the
samples of such a stretch have been read from a kept recording's raw file, it is known whether the
sensor sends them so, and whether the monitor should draw that stretch differently has been decided.

## Measure the monitor's work and take it off the main thread

Found by reading, not measured:

- The monitor's readers fold every line and copy the whole kept waveform window on the main
  thread, about 350 KB a line for one 40 s sweep by arithmetic; replay at 8× and a cascade of
  several rows multiply that. Only reading and decoding run elsewhere (`flowOn(Dispatchers.IO)`).
  The service's own reader folds on the main thread too.
- Opening the monitor runs two reads of the file's end, of what the traces show and of all that is
  kept, both folded on the main thread.
- Each frame, each trace allocates two `Path`s and a list of runs. Each heart-rate or RR trace works
  its automatic scale out once for all its rows, and only when a value arrives, leaves or enters,
  no longer per row per frame (`TrendScaleHold`), but drawing each row still walks every point of
  the trace's history, earlier segments included, at every frame, although at 15 to 60 minutes a
  row moves about a pixel every few seconds. The review's figures (1.3 ms a row, 6.5 ms a frame for
  5 rows of 60 min with 40,000 RR values, on a desktop JVM) were for the scale and no longer apply.
- The playback bar is composed again whenever the monitor is, about once a second, since the
  timeline's gaps arrive as a new list each time (`docs/spec.md` 0.13 item 47). Not measured.
- Reading a recording to view it, and a resumed recording's earlier segments, checks each waveform
  frame's text with `isWholeObject`, so a damaged line is counted rather than left as a silent
  blank (0.13 item 44). On a desktop JVM that check took about as long as the rest of the read: 114
  to 190 ms against 85 to 100 ms for 89 MB, about 2.3 h of recording (2026-12-05), so it roughly
  doubles the wait before a night plays in the viewer. Checking only the braces and for a zero byte
  with `String.indexOf` took about 10 ms. It still catches zero bytes, two lines run together, a
  line cut short and an object closed early, but misses the start of one frame spliced to the end
  of another and a string left open. Time both on the test phone before choosing.

Nothing is read for the monitor while it is not on screen any more (`docs/spec.md` 0.13 item 22).
One version of that work folded on `Dispatchers.IO` with `conflate`, and the traces filled 352 to
498 ms after opening on an emulator, against 160 to 810 ms with folding left on the main thread
(measured while it was built, 2026-12-05, and not since). Done when an allocation and CPU trace of the
monitor on the test phone, live and replaying, has been recorded before and after, and folding and
copying happen off the main thread, at most once per frame.

## Prove a recording holds up on a constrained emulator, and keep a frozen screen from ending it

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
- **Nothing has run on a slow device.** The test phone is a flagship, and no real low-end phone will
  be tried (`docs/wont-fix.md`), so constrained emulators stand in for one.

Done when the service runs nothing on the main thread; the fake-sensor recording test passes on an
emulator with one core and about 2 GB, under CPU and storage load from `adb shell` and with the
monitor replaying at 8×, including a dropout while the main thread is busy; such an emulator has
recorded a night with the fake sensor whose `t_ns` has no hole outside a gap record; no run's exit
records (`adb shell dumpsys activity exit-info com.benwrk.jabjotjai`) show an ANR; and whether
capture moves to its own process has been decided from those results.

## Read a running recording's earlier segments as they are needed, if a budget phone reads them too slowly

A running recording's timeline and its heart-rate and RR rows reach back only to the first earlier
segment that started more than 6 hours before the running one, or 200 segments, since every resume
reads the earlier segments again: 60 to 70 MB a second on the test phone, so six hours, about 220 MB,
takes 3 to 4 s (decision `0089`). The replacement planned is to read them as they are needed, newest
first in the background and at once when the timeline is scrubbed into one not yet read, for the
running recording's monitor and the viewer alike. Opening a 494 MB night took about 14 s on an
emulator limited to a budget phone's resources, from which a budget phone is estimated to take 72 to
99 s. This waits, with the rest of the work for cheap phones, until the owner has discussed it. Done
when either reading is judged fast enough and this entry is closed, or the replacement is built.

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

## Keep the beat beep heard in the background as Android tightens it

Android 17 silences what an app plays in the background unless its foreground service was started
by the user or while the app was on screen (developer.android.com/about/versions/17/changes/bg-audio,
read 2026-12-05), and the app starts the capture service again whenever it comes on screen during a
recording (`docs/spec.md` 0.13 item 16, decision `0056`). On the test phone (Android 17, One UI 9) on
2026-12-08 the beep was heard in the background after a start from the app, and after an update and
a restart before the app was opened, while the audio service logged that it "would be muted"
(`docs/observations/the-0.13-build-on-the-test-phone.md`): One UI did not enforce the rule there.
Still open: Android's source notes that background audio may later be limited to certain foreground
service types, and the capture service's type, `connectedDevice`, may then stop being enough. Done
when the beep has been heard in the background on a device that enforces the rule, such as Google's
own image, or the rule's later form has been read and the service's type checked against it.

## Find why a beep lowered by the slider sounds uneven

With the beep slider below full, the beep sounds every few beats a little louder or quieter. On the
test phone it was heard so through a Sudio C8 on 2026-12-01, the tone 10 to 31 dB lower, as much
from WAV files played by Files by Google as from the app, and on 2026-12-08 through the phone's
speaker and through Shokz OpenRun Pro 2 headphones too; at full level it was even each time. So it is
not the C8 or Bluetooth alone, which is why it left `docs/wont-fix.md`. The slider lowers the tone's
own level, the track's gain being the slider's value squared. Mechanism unconfirmed. To tell where
it lies: record the phone's output at a lowered level, through the speaker into a microphone or
through a wired output, and look at the beeps' peaks; and try lowering the media volume instead of
the tone. Another lead to try: something kept playing through the silence between beeps. The
track already streams digital silence between them (`BeatBeeper`, `MODE_STREAM`), but an output
path can treat exact zeros as nothing playing and ramp its gain or power down and up around each
beep, which a quiet beep would show most; a signal far below hearing in place of the zeros, such as
dither or a faint tone, would keep the path running. Done when the cause is known and the beep is
even at every level, or the slider changes what it lowers.

## See the data kept through uninstalling come back on the test phone

One UI's uninstall dialog offers Keep app data, unticked, as seen on the test phone (decision `0088`),
and on an API 37 emulator the data kept was there once the app was installed again (`docs/spec.md`
0.13 item 17). Not seen on the test phone: the data kept coming back once the app is installed again,
and an uninstall during a recording, kept and installed again, which by the code offers that recording
rather than resuming it. Try both in the Dual Messenger copy, apart from the recordings
(`docs/memories/a-dual-messenger-copy-cannot-ask-for-permissions.md`): data kept needs a reinstall
signed with the same key and not an older version, `adb uninstall` does not ask, and Clear data still
deletes everything. Done when both have been seen there.

## Shape the app for more sources than the H10, live and imported afterwards

An idea for the distant future, to discuss before anything is built: the H10 as one source among
several. Live sources, such as another strap, a power meter, a foot pod or the phone's own satellite
position and motion, would be further streams in the one capture path, each named with its device.
Sources brought in afterwards, such as a watch's FIT file, would be kept byte for byte as delivered,
beside the recording, with where they came from, when and a checksum, never converted in place; how
each lines up with the recording, the clock offset found, how and how surely, would be derived output,
versioned, so a better method later changes nothing kept. The gym session of 2026-12-08 was a small
case of it (`docs/observations/the-gym-session-of-8-december-against-the-watch.md`), and decision
`0108` proposes the one mapping between clocks it needs. Open then: whether each device has a file of
its own per segment or they share one; who a recording is of ("Shape how recordings are stored and
described", below); and how imported files travel with a recording to the bin, a backup or a cloud.
Schema 3.0 keeps its single sensor in the header: the shape is not known yet, and a new source can
come as a new stream, an additive change, or a later major once it is. Done when the owner has chosen
the first source beyond the H10 and how it is stored.

## Decide whether the app logs the phone's satellite position during a recording

An idea to discuss before anything is built. While recording, the phone is with the wearer, since the
sensor reaches it only within Bluetooth range, so the phone's satellite position could give pace,
distance, elevation and the route outdoors, beside the heart in the same file: speed per heartbeat,
aerobic decoupling and the pace at the aerobic threshold without a watch. Indoors, as on a treadmill,
there is no fix, and pace would have to come from the chest's accelerometer, cadence times a step
length calibrated on runs outdoors, or from a treadmill speed typed in.

To settle first: the platform's current rules for location while recording in the background (the
permissions, including background location, and whether the foreground service needs a location type
beside its connected-device one), read with receipts before designing; the battery it costs, which
suits a run and not a night; that a raw file holding where someone went is sensitive, which matters
once recordings are shared or reach a cloud; and the format, a stream of its own with each fix's own
time beside the receive times, an additive minor version after 3.0. The options: logged whenever
recording, chosen for each recording, or not at all, leaving pace to a watch's file. Done when the
owner has chosen.

## Decide how the recording shows outside the app: a widget, picture-in-picture, or over other apps

Ideas to discuss together before anything is built.

**Picture-in-picture**: the live monitor shrunk to a small window that stays on top while other
apps are used, entered on leaving the app, the platform's own way for a screen that plays on. It
needs no permission; the window is small, takes few touches, and the monitor keeps drawing while
it shows. **Drawing over other apps** instead would let the app place its own floating view
anywhere, but needs the special "display over other apps" permission granted in Settings, and is
the more intrusive of the two. Neither has been tried.

**A home-screen widget**: the card at the top of Main as a widget. Not
recording, it would offer Start, opening the app's own start flow with its permission and
Bluetooth steps. Recording, it would show the heart rate, the connection and contact, how long it
has run and the dropouts, with a tap opening the live monitor. A live ECG trace is left out: a
widget is drawn by the launcher from what the app sends it, so a moving trace would mean several
updates a second, sent whether or not the widget is on screen; a heart-rate trend updated about
once a minute would give the glance instead. Starting a recording from the widget without opening
the app depends on whether a widget's tap lets an app start a foreground service from the
background, which has not been checked. On Android 16 and later the recording's Live Update
already shows the heart rate in the status bar and on the lock screen, so the widget's own gain is
Start and one tap to the monitor. Done when the owner has chosen.

## Replace the placeholder launcher icon with a designed one

Since 0.10 the launcher icon is the app's own drawing, but a placeholder: a lowercase j drawn as a
heartbeat, its dot the live mark (`ic_launcher_foreground.xml`, also its themed, single-colour
layer). The template's bitmap icons are still in `res/mipmap-*dpi`, their licence not checked: with
a minimum SDK of 33 the adaptive icon in `mipmap-anydpi` is the one drawn, so they look unused, but
they are still packaged. Done when the owner has chosen a designed icon, it reads at the launcher's
small sizes and in a themed launcher, and the template's bitmaps are gone.

## Split CaptureService and narrow Capture

`CaptureService` holds the service's life and wake lock, the header, the live reader and the
earlier-file reader and the notification, and loads display settings before `startForeground`; the
beep left it for `BeatBeep` (decision `0096`). `Capture` carries monitor types (`MonitorSnapshot`, a
mutable `CaptureTimeline`), and the screen writes into it for the beep to read (monitor visibility),
so `capture` and `monitor` depend on each other. The service reaches the sensor
through `SensorApi`, which the `Application` supplies, so tests give it a fake sensor (decision
`0021`). The segment-to-file-name mapping is written in four places.
`UpdateReceiver` and `onStartCommand` read files and the operating system's exit records on the
main thread,
and `onDestroy` waits for the capture thread with no time limit. The watchdog's alarm is moved on
from the capture thread, and `AlarmManager` waits on Android's system process, which can hang for a
minute before it is restarted, as one did on an emulator on 2026-12-05; the minute's note that the
segment is still captured is written first, but the alarm call belongs off the capture thread.
Nothing tests that a second Stop leaves the first to finish (`CaptureService.stopping`). Done when
the service composes a live reader and a notifier, each plain Kotlin and tested;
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

Not decided; taking shape in discussion. The aim is for recordings to reach cloud storage later, a
recording to be watchable live through a tunnel, rewindable the way a live video stream is, and
recordings to carry more about themselves, such as who they are of. The storage is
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
  travel with the raw files wherever they go. Named `<segment>.<kind>.<ext>` beside a segment, as
  kept derived output is (decision `0087`), it moves with the segment to the bin and in a transfer.

Still open: who a recording is of, and where that is stored; zstd, which would bring a native
library into the app (whether Android's public API offers zstd has not been checked), or gzip,
which needs nothing added; where live comes from, and through what kind of tunnel; whether chunks
are one minute or ten, which would do if live always comes from the device, or whether there are
chunks at all; deleting a `.jsonl` once its compressed copy is verified, which `AGENTS.md`'s rule
that a written file is never changed should then allow in words; the internet permission and the
README's "No internet access"; and encrypting chunks before they leave the device. Done when the
owner has settled these and a decision records them.

## Choose the time base for derived output before the first detector

Decision `0108`, proposed and not yet accepted, sets out the options: the sensor's clock per stretch
of it staying on, the device's monotonic clock per segment, the wall clock, or one timeline for the
recording, each across every kind of break and at its cost to the beep and the monitor, and what one
writer per segment needs. It recommends the segment's monotonic clock, with the sample's `t_ns` kept
beside it, and what is left to choose is under its Open.

The mapping from a record to a time (`timeMonoNs` in `CaptureTimeline.kt`, a copy of it in
`Dropouts.kt`, and `receivedAt` in `RawReader.kt`), the shift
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

## Decide what the app works out from the H10's own data first

Ideas, not decided: what the app could work out from what the H10 records alone, before any other
source (`docs/spec.md`, "Later", has the detectors, DFA alpha1, heart-rate recovery, drift against pace
and running dynamics already). Our own beats from the ECG come first, since the sensor's own detection
misses beats in movement and noise (`docs/observations/the-h10-misses-beats-after-movement-and-in-noise.md`)
and every measure below is built on beats:

- **Measures of the night**: the lowest heart rate and heart-rate variability (RMSSD) through sleep, and
  their trend from night to night, leaving out time without skin contact.
- **Breathing rate** at rest and asleep, from the ECG and from the chest's movement.
- **Sleep from the accelerometer**: position and movement through the night.
- **Time in heart-rate zones and a training load** for each recording; how the zones' bounds are set is
  open.

Each needs the time base for derived output settled first (above, and decision `0108`). Done when the
owner has chosen which come first, and each chosen one is specified in `docs/spec.md`.
