# Backlog

Work that is known to be outstanding. **Curated, not accumulated**: delete an entry when it is
done or stops being true (git keeps the history), so every entry here is still true.

An entry says what is missing, why it matters, and what done looks like. A question whose options
are already known is an entry titled "Decide …", its options written out, until the owner has
chosen; work that waits on one links to it, and the decision that answers it is written then. A
design for known work still taking shape stays here, where it can change in place, until it is
decided. Something the app might do that has not been chosen is an idea, in `docs/ideas.md`, until
the owner chooses it.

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
linted with a key made for that run, keeps no APK past the day its release APK is held for the
emulator job, and fails if an APK carries the stable key (decisions `0059`, `0073` and `0115`). Not
yet run on GitHub. Done when a pull request, such as one of Dependabot's, has been built so there,
its APKs checked and none kept but that one.

## See R8's mapping attached to a release on GitHub

The release build's R8 mapping, compressed, is attached to the draft release at the next version
tag; nothing has tagged since it was added. The other checks added with it ran green on GitHub on
2026-12-08, the emulator job driving the release build through `scripts/interruptions.sh`, restart
included, in 14 minutes (decision `0060`). Done when the next tag's draft release carries it.

## Find why `MonitorPlaybackTest` misses Main's card on CI's emulator

CI's emulator job failed all three of its tests with "waited 20000 ms for the running recording's
card" in run 48242651549, as in run 48120781953, before the walk of the screen asked for a branch at a
time (`ScreenNodes.kt`); run 48166189159 passed them. Ruled out for 48242651549, from its logcat:

- **The commits before it, on counting dropouts and the bin.** The recording the tests found running
  continued no segment, so the capture service's count of earlier segments returned before the code
  they changed, and Main's count had finished before the recording started.
- **The card not being there.** Main listed the recordings again as it saw the recording running
  (`LaunchedEffect(running?.file)`; nothing else lists them then), and not again until the test
  failed, so the card was composed and stayed.

On a local API 36 emulator made as CI's (two cores, 2 GB), the class passed every time on 2026-12-09:
as it was, held to one host processor, and held to one with a quarter of it kept busy. Held to one
shared half and half with a busy loop, the app failed to start, or its window stopped responding,
before any card was looked for. Mechanism unconfirmed.

Since then a test that fails before its body stops its recording, which on CI had run on into the next
two, and a failed wait says how many walks it made, the longest and the last, how many nodes the last
found and which windows were on screen. Done when a failure on CI has said that and its cause is fixed.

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
- **The README's "Honest data" does not say that each file names the device's time zone and the build
  that wrote it** (0.13 item 73).
- **Record briefly on the test phone with the release build, the sensor worn.** No sensor sends
  frames on the emulator, so nothing else shows what R8's rewritten libraries do with real frames.
  Installing the release build over the debug one stops `adb run-as` working until the debug build
  goes back on. Keep the recording, its identifiers replaced, among the reference recordings: the one
  of schema 3.0 there was written on an emulator with the fake sensor, so none yet holds what a sensor
  sent in 3.0 (`app/src/test/resources/raw-reference/README.md`).

Done when 0.13 is released with each done.

## Measure how long a write and a sync take on the test phone

Up to app 0.8.0 a frame was stamped only when the capture thread took it, after any write or sync
of the file under way, so how late such a frame may be stamped is how long a write and a sync take
on the test phone, which is not measured (`docs/raw-format.md`, "Notes for a reader", which says
what the stored times measure). The longest sync counts most: frames that arrived during it, and
those queued behind it, were all stamped after it. Since 0.9.0 such a hold-up is also about how far
lines of different streams can be out of `mono_ns` order.

The app logs both, at debug level under the tag `CaptureWrites`, once a minute and when a segment
ends: the write calls and the syncs since the line before, each counted, with their mean and the
longest (`CaptureService.logWriteTimes`). Android keeps the line quiet until the tag is turned up.
On an API 37 emulator, a `userdebug` image, on 2026-12-09, recording from the fake sensor, the line
was not logged with the tag at its default level; turned up 20 s into a 150 s recording, it was
logged at the first minute, the second and the end, and the writes it counted, 1,195, were the
file's lines. Its figures are the emulator's, on a machine running other emulators, not the
phone's: writes 0.11 to 0.19 ms on average and 8.4 ms at the longest, syncs 5.9 to 127 ms on
average and 1,152 ms at the longest.

On the test phone, with a build that has the line installed (`adb install -r`, which keeps the
recordings):

1. `adb shell setprop log.tag.CaptureWrites DEBUG`. `adb shell getprop log.tag.CaptureWrites` then
   prints `DEBUG`; that a user build of One UI lets the shell set it is not yet tried. If the
   phone restarts during the measurement, set it again.
2. On the computer, `adb logcat -v threadtime -s CaptureWrites:D > capture-writes.txt`, left
   running.
3. Start a recording with the strap worn, unplug and lock the phone, and leave it for an hour or
   more.
4. Stop the recording, which logs its last line, and then logcat. If the wireless connection
   dropped meanwhile, `adb logcat -d -v threadtime -s CaptureWrites:D > capture-writes-buffer.txt`
   gets what the phone's log still holds.
5. `adb shell setprop log.tag.CaptureWrites INFO` quiets the line again.

Done when the longest write and the longest sync seen, with the mean of each, the phone's
operating system and the date, are in that note in place of "not yet measured".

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

## See Back on Main on the test phone

Back on Main is the operating system's own (decision `0121`): from Android 14 on, AOSP moves the app to
the back only where the home screen opened it, by its icon, and was the last to bring it to the front,
by the icon or Recents, and otherwise, as when a notice opened it or brought it back, closes the
screen, the process living on. Seen on API 36 and 37 emulators on 2026-12-09. Opened from the shell
or by a test, Back always closed it there, which may be how an earlier look found it closing the app
however it was opened. One UI may differ: Android 17's sources add a device setting,
`config_alwaysMoveTaskToBackOnBackPressed`, that moves the app to the back however it was opened.

On the test phone, with `logcat -b events` running, open the app from its icon and press Back on Main,
then open it from the recording's notification and press Back again. After each, `wm_finish_activity
… app-request` for `MainActivity` means it was closed; `wm_stop_activity` with no finish, and
`ActivityTaskManager: moveTaskToBack` in the main log, that it went to the back. Done when decision
`0121`'s Evidence and `docs/spec.md` 0.13 item 29 say what the phone does.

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
- **An RR scale end of five digits**, which stood one digit into the trace, is written smaller to fit
  the room kept for the scale (`docs/spec.md` 0.13 item 78), seen in tests only. It takes an automatic
  range of 10,000 ms or more, as when values sent without skin contact are shown.

Done when the top bar has been seen with the beep failing, and a five-digit RR end on the test phone.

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

## Confirm the `SessionStart` hook in a fresh Claude Code session

It can only fire at session start, so it has not been observed working. Run
`git config --unset core.hooksPath`, start a session, and check that `git config core.hooksPath`
prints `.githooks` again (decision `0002`). Done when seen working; if it fails, record what was
observed.

The other mechanism this entry used to track, the path-scoped pointer, was seen working on
2026-11-27: writing a file under `docs/decisions/` brought the pointer from
`.claude/rules/decisions.md` into the session (decision `0001`).

## See a gap drawn at one ECG gain on the test phone, at live and replayed

Seen on the test phone with the 0.13 build: at live, about 7 s into a gap, the ECG row's automatic
gain went from ×0.25 to ×0.5, and the trace already drawn before the gap was drawn again at double
the height; replaying the same gap, the gain did not change. The likeliest cause, from the raw file:
the 8 s a larger step had to fit before it was taken were timed by the screen's clock, which ran on
through the gap with no samples to judge. The gain now follows from the samples received by the
moment shown alone (decision `0107`, `docs/spec.md` 0.13 item 77), seen in tests only. Where the
playhead lands in the past, the gain now fits what the screen shows rather than what live drew there
(decision `0118`), so the REPLAY banner's taking height from the rows (`0107`, "Open") changes only
how much the rows show. Done when a gap has been watched at live and played on through on the test
phone without the gain changing within it.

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
running recording's monitor and the viewer alike. On an emulator held to a small share of the host
(`docs/observations/reading-a-night-on-a-constrained-emulator.md`), reading a 494 MB night to view it
took 14 to 22 s on two performance cores, the least constrained setting; 55 and 57 s on two efficiency
cores with the host also busy; and 228 s on one efficiency core, where the process crashed in two of
three runs before giving a result, why not recorded. A budget phone was estimated from these at 72 to
99 s, rough by a factor of two either way, its benchmark scores and their sources not kept: a lead, not
a measurement. This waits to be decided with the rest of the work for cheap phones. Done when either
reading is judged fast enough and this entry is closed, or the replacement is built.

## Check the battery request against Google Play's policy before publishing there

The app asks the operating system to let it run unrestricted with
`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, under the `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
permission (decisions `0017` and `0040`). Play's policy and Android's documentation, read on
2026-12-09, are quoted with their sources in
`docs/observations/the-battery-request-and-google-plays-policy.md`.

- **The request is allowed only where Doze or App Standby break the app's core function.** Android's
  Doze page gives Play's rule: "unless the core function of the app is adversely affected". Play's
  Device and Network Abuse policy gives "Apps that are not eligible for allowlisting and attempt to
  bypass system power management" as an example of a violation. Play has no declaration for the
  permission, so nothing can be argued in advance, and Google decides what is eligible. No row of
  the Doze page's table of acceptable uses fits the app.
- **Doze is not what stops a recording.** A night held on the test phone with battery optimisation
  on (`docs/spec.md` 0.1), and Android's source keeps a foreground service's wake lock in Doze. What
  the exemption buys is recovery after a stop:
  - the watchdog's exact alarm, and its right to start the capture service from the background
    (decision `0044`);
  - on One UI, leaving Sleeping apps and Deep sleeping apps (decision `0047`).

  Whether Play counts that recovery as the core function is unconfirmed.
- **The list of apps is open to any app.** `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` needs no
  permission, and Play's policy does not restrict it. It shows the same allowlist, and the app
  checks only whether it is on that list, so the watchdog keeps everything the request gives it. The
  cost is that the user has to find the app in the list, which is why decision `0017` rejected it.
  Not seen yet: what the list shows on One UI 9, and whether it lifts deep sleep as the request did.

**What Play would ask the app to declare:**

- **A foreground service declaration for `connectedDevice`**, under its listed use case "Continuous
  Data Transfer to an External Device". It asks for what a deferral or interruption would cost (a
  gap), and a video of the sensor chosen and a recording started inside the app.
- **The Health apps declaration**, with a category still to choose.

**What must change before publishing there:**

- **A privacy policy**, linked in the Play Console and inside the app. The app has none.
- **Play's own wording in the store description**: the disclaimer "not a medical device and does not
  diagnose, treat, cure, or prevent any medical condition", a reminder to consult a healthcare
  professional, and the sensor the app needs.
- **The request submitted as it is, and replaced only if Play refuses it.** If Play's review refuses
  the request, it is replaced by the list and the permission dropped, in a decision amending `0017`.
  On the test phone (One UI 9, Android 17, 2026-12-09) `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`
  opens "Manage battery usage" (`Settings$AppBatteryUsageActivity`): every app, alphabetical, with
  Personal and Secure Folder tabs, a search and a filter (All, Unrestricted, Optimised, Restricted)
  that opens at Optimised, where a newly installed app is. An app's entry opens its Battery page
  (Unrestricted, Optimised, Restricted), the same page as Settings > Apps > the app > Battery, whose
  Unrestricted and Optimised each took the app out of Deep sleeping apps on this phone (decision
  `0047`, "The ways out"); taking it out by this route was not tried again. So the fallback is a
  search or a scroll and two taps where the request is one. A refusal by Play's review is not a
  strike against the developer account, though repeated ones can lead to a suspension, which is;
  a closed test is the earliest track Play reviews for certain
  ([the observation](observations/the-battery-request-and-google-plays-policy.md), "What a refusal
  costs the developer account").
- **The manifest's and `BatteryOptimisation.kt`'s notes that the app is not on Google Play**, which
  would no longer be true.

**Not a blocker, but it affects visibility: Android vitals counts the capture's wake lock.** Every
recording over 2 hours is an excessive session. Past 5% of sessions, Play may leave the app out of
recommendations or warn on its listing; it is not a reason to refuse the app.

Done when the app is published on Google Play with either the list in place of the request and the
permission dropped, or the request accepted by Play's review. Nothing is needed while the app is
released only on GitHub.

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
own level by the slider's value squared, as the track's gain until decision `0106` and in the tone's
samples since. Mechanism unconfirmed. To tell where it lies: record the phone's output at a lowered
level, through the speaker into a microphone or through a wired output, and look at the beeps'
peaks; and try lowering the media volume instead of the tone.

A lead is being tried (decision `0106`, proposed): an output path may take the digital
silence between beeps for nothing playing and turn its gain or power down and up around each beep,
which a quiet beep would show most. Built: between beeps the track plays a constant two steps of
16-bit full scale, -84 dBFS, inaudible since a constant moves no air, in place of zeros; and the
slider lowers the tone's samples rather than the track's gain, which would have lowered the constant
to zero too. The beep itself is as loud as before, at the same moment. The owner is to listen on the
test phone at full media volume with the beep lowered by the slider alone, as low as it was uneven,
through the speaker and both headphones. The trial is done when it is heard even, or it is still
uneven and the change is reverted; a constant does not pass a high-pass filter, so uneven leaves the
lead weakened rather than ruled out, with a faint 50 Hz tone the next to try, at the cost decision
`0106` gives. Done when the cause is known and the beep is even at every level, or the slider changes
what it lowers.

## See the data kept through uninstalling come back on the test phone

One UI's uninstall dialog offers Keep app data, unticked, as seen on the test phone (decision `0088`),
and on an API 37 emulator the data kept was there once the app was installed again (`docs/spec.md`
0.13 item 17). Not seen on the test phone: the data kept coming back once the app is installed again,
and an uninstall during a recording, kept and installed again, which by the code offers that recording
rather than resuming it. Try both in the Dual Messenger copy, apart from the recordings
(`docs/memories/a-dual-messenger-copy-cannot-ask-for-permissions.md`): data kept needs a reinstall
signed with the same key and not an older version, `adb uninstall` does not ask, and Clear data still
deletes everything. Done when both have been seen there.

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

## Decide how the monitor tells that the sensor's clock started again when its times run on

The monitor tells a new run of the sensor's clock only by its times going back: then `SampleSeries`
drops the samples before, `SensorGaps` keeps no gap across, and `ArrivalDelay` drops the delays
measured against the old run (`MonitorModel.kt`, decision `0034`). An H10's clock starts again from
its default whenever the sensor shuts down (`docs/raw-format.md`, "Three clocks"), so a sensor that
had been on for less time than it then takes to send again starts its new run later than the old one
had got to. Its times then run on across the `dropout` records, by less than the device's clocks do,
and nothing it sends says that it started again.

Seen on an emulator with the fake sensor (`FakeSensor.restartClock`), in a run of
`RecordingWithFakeSensorTest.aSensorClockThatStartsAgainAndRunsOnPastWhereItHadGotIsWrittenAsSentAndItsDropoutCountedOnce`
on 2026-12-09 that also checked the monitor: the clock started again 1 s before Start, the last ECG
sample before the dropout was timed 2.26 s from the default, and the first after it, once the clock
had started again, 5.50 s. Across the ECG's `dropout` the device's clocks moved 6.17 s and the
sensor's 3.24 s. Read whole by `MonitorModel`, as the monitor at live reads a file that short, the
ECG trace held the old run's 146 samples beside the new run's 219, 3.24 s apart where they had been
6.17 s apart, with a gap kept between them; and the new run was placed by the old run's least delay,
2.37 s shorter than its own, so the sweep's cursor stood 1.37 s ahead of the newest sample as it
arrived, where on one run it is under a second behind it. By the code, not run: the cursor stays
that far ahead until the old run's delays leave `ArrivalDelay`'s 30 s, so the newest stretch of the
trace is drawn short of it, as if not yet received; the old run's samples are drawn too near the new
run for as long as the trace shows them; and Main's ECG strip (`EcgTail`) keeps the old run for its
first few seconds too. The file holds what was sent, and the dropout is counted once and marked
where it was, as when the times go back (that test, and the one beside it where they go back).

Rare: the sensor must have run, from waking on the strap to its last frame, for less time than it
then takes to send after waking again, as when the strap is put on and taken off again within
seconds while it is adjusted. Two gaps in the owner's recordings had only 2.2 s of ECG after them
(`docs/observations/the-h10s-ecg-starts-far-above-its-baseline-on-a-new-connection.md`). It shows on
the monitor and Main's strip only, the cursor for up to 30 s.

Nothing tells the case exactly. The options:

- **A dropout whose sensor-time span falls short of its receive-time span** by more than its first
  frame's own span and a margin starts a new run, as times going back do. Across a dropout the
  sensor stays on through, the two differ by that span and by how much later the first frame after
  came through than the last before: 0.56 s in `20261128T121407Z-ea1f`. After a restart they differ
  by as long as the sensor had been on as well. The margin is a guess at how much later one frame
  can come through than another, not measured: a first frame after a reconnection held up for
  longer would clear the trace before the dropout and start the delays afresh.
- **Every dropout starts the least delay afresh**, with no margin: the new run is placed by its own
  frames whatever its clock did, while the old run's samples stay, placed too near it by as long as
  the sensor had been on. After a dropout the sensor stayed on through, the cursor is then placed by
  fewer frames for a while, as at a segment's start.
- **Every dropout clears what was drawn before it** and the delays: exact, but the stretch before
  each dropout leaves the sweep as soon as the sensor is back.
- **Leave it**: rare, brief, on screen only, and the file is right.

Derived output stamped by the sensor's clock per stretch of it staying on (decision `0108`, option A)
needs the same answer. Done when one is chosen and, unless it is to leave it, that test checks the
monitor too, with `assertTheMonitorDrawsTheNewRunAlone`, which the test where the times go back
passes.

## Decide whether capture marks a jump in the sensor's ECG timestamps as a dropout

While the sensor stays connected, its ECG and accelerometer streams sometimes lose whole frames, and
nothing in the file marks it. In the owner's recordings, 202 segments from 27 November to 8 December,
47 ECG frames in three segments each followed 1 to 9 lost frames: 115 frames, 8,395 samples, 64.6 s,
with 1,055 accelerometer frames lost in the same seconds. Across all of them, the heart-rate stream's
RR intervals match the samples' stamps and fall short of their count by the frames lost, so samples
were lost and the sensor's clock did not step. Where they were dropped is not known
(`docs/observations/the-h10s-ecg-loses-whole-frames-while-connected.md`).

What a reader meets:

- **The frame after a hole is stamped across it.** SDK 9.0.0 spreads its samples evenly back to the
  last frame it parsed, so they read as steps of 2 to 10 periods and its first sample is stamped
  0.55 s early for each frame lost; they are in fact contiguous and end at its own timestamp.
- **The file tells each hole exactly, from that frame alone**: its own timestamp, its last stamp, is
  2 or more frames' time after the frame before it. Of 572,108 ECG frames stamped from the one before,
  none fell between 1.05 and 1.95 frames' time.
- **Nothing else marks it.** The format leaves such a jump to analysis (`docs/raw-format.md`, schema
  1.0, `gap`); decision `0064` leaves "samples lost while a stream stayed connected" out of the
  dropout count; and the monitor marks gaps only from `dropout` records (`SensorGaps` in
  `MonitorModel.kt`), so it shows none there, and anything reading `t_ns` as it is joins across the
  hole, which `AGENTS.md` forbids.

The options:

- **Capture writes a dropout record** for the stream, just before the frame after the hole, from the
  last sample of the frame before to that frame's first, placed back from its own timestamp at the
  stream's rate, with a new reason such as `frames_missing`; the samples keep the stamps the SDK
  delivered. Capture can tell at the frame's arrival, with no wait. By `docs/rules/raw-format.md`
  this takes schema 4.0, not 3.1: schema 1.0's `gap` says such a jump "is not recorded as a gap",
  and a reader of 3.0 counts every `dropout` as a stream lost, one with no `disconnected` or
  `stream_error` before it too, adding its receive-time span as the time lost (`unannounced` in
  `recordings/Dropouts.kt`), which for these holes was 0.001 to 4.3 s where 0.56 to 5.1 s were
  lost. A record of a new type with the same fields would be additive, 3.1,
  skipped by a reader that does not know it. Files already written get nothing either way.
- **Readers treat any such jump as a break, and capture is unchanged.** One function in `raw` finds
  each hole and places the frame after it, and every reader that stops at a dropout stops there too,
  as decision `0108` proposes derived output stops at every break. It works on every file already
  written and keeps schema 1.0's "finding those is analysis of the raw file". Every reader has to use
  it, and the hole is never a record of its own, which `AGENTS.md` asks of a dropout.
- **Both**: capture writes the record from now on, and the same function finds the holes in files
  written before it.

And whether such holes count as dropouts on screen, which decision `0064` says they do not. In these
recordings `20261128T121407Z-ea1f`'s and `20261201T084344Z-5946`'s came with no dropout near them,
0.56 s and 4.5 s lost; `20261129T191645Z-e9b0`'s, 59.5 s over 8 minutes, came among five dropouts
that were counted. The choices: each run of holes
counted as a dropout, its time in "not recorded"; its time in "not recorded" but not in the count; or
neither, as now.

Done when the owner has chosen, a decision records it, reopening `0064`'s "Not counted" if holes are
to count, and what it chooses is built and tested on a reference part of `20261128T121407Z-ea1f`
around 19:36:45, where one ECG frame and 11 accelerometer frames were lost; the part kept in
`app/src/test/resources/raw-reference/` does not reach it.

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
where it started. Decision `0009` and `docs/ideas.md` ("Detectors, as derived overlays") already have
detectors as version-stamped overlays; what is missing is that derived output is worked out once per segment,
from its first line, by one reader that writes the overlay, which every screen then reads, with
detectors kept out of `MonitorModel`.

Done when one module in `raw` holds these mappings, with tests, and a decision says which clock
derived overlays are stamped in, and that each is worked out once per segment, from its first line,
by one writer.
