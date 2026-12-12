# Backlog

Work that is known to be outstanding. **Curated, not accumulated**: delete an entry when it is
done or stops being true (git keeps the history), so every entry here is still true.

An entry says what is missing, why it matters, and what done looks like. A question whose options
are already known is an entry titled "Decide …", its options written out, until one is chosen;
work that waits on one links to it, and the decision that answers it is written then. A design for
known work still taking shape stays here, where it can change in place, until it is decided.
Something the app might do that has not been chosen is an idea, in `docs/ideas.md`, until it is
chosen.

## Replace the adopted debug key with a dedicated signing key

The stable key is, for now, the development machine's debug key, with Android's default debug
keystore passwords (decision `0010`), and Google Play does not publish an app signed with a debug
certificate. The operating system accepts an update signed with a different key only if it carries
"a valid proof-of-rotation" (developer.android.com/google/play/app-updates, read 2026-11-27). Tried
with throwaway keys on Android 13, 14 and 17 emulators on 2026-12-09, the move kept every byte of the
app's data: `docs/observations/moving-to-a-new-signing-key-on-emulators.md`. Decision `0125`, proposed,
says how to make it for good; the switch waits on it being accepted, and on its Open question of where
the second signing runs.

The switch, once it is. Steps 1 and 2 are done by hand, not by an agent, with the real keys, on the
development machine:

1. **Make the new key**, outside the Android user home: `keytool -genkeypair -keystore <new>.p12
   -storetype PKCS12 -alias <alias> -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=<name>"`,
   with a strong password. Back up the keystore and its password somewhere that survives losing the
   machine (decision `0125`), and note its certificate's SHA-256 from `keytool -list -v`, which a copy
   restored from the backup must show. Keep the old keystore and its backup too: it is needed to make
   the lineage again.
2. **Make the lineage from the old key**, the keystore the four signing properties name today:
   `apksigner rotate --out jabjotjai.lineage --old-signer --ks <old keystore> --ks-key-alias <old alias>
   --new-signer --ks <new>.p12 --ks-key-alias <alias>`. Without `--ks-pass`, `apksigner` asks for each
   password, which keeps them out of the shell's history. Never add `--set-rollback true`.
   `apksigner lineage --in jabjotjai.lineage --print-certs` must list
   `325a1e6688323ec147ea2eeb2dcd2c44d900b1e4301d2c996735863fcb5b4799` first, its installed data
   capability true and its rollback capability false, then the new key's digest.
3. **The build**: commit the lineage; point the four properties at the new keystore, in the Gradle
   user home's `gradle.properties` and in CI's secrets; and sign every APK again after Gradle packages
   it, with `apksigner sign --ks <new>.p12 --ks-key-alias <alias> --lineage jabjotjai.lineage
   --v1-signing-enabled false --v2-signing-enabled false --v4-signing-enabled false <apk>`, the form
   tried. Gradle cannot do this itself: the Android Gradle plugin 9.5.3 has no setting for a lineage.
   Whether that runs as a task in the build or as a step after it is decision `0125`'s Open question.
4. **CI**: replace the four secrets with the new keystore (base64), its password, alias and key
   password; set `SIGNING_CERT_SHA256` to the new digest; add a check that every APK master and a tag
   keep carries the lineage (`apksigner lineage --in <apk> --print-certs` names the old digest, then
   the new one), read against build-tools 37's wording; and change the release notes' line on the key.
   A pull request's APKs, signed with a key made for the run, get no lineage: `apksigner` takes only
   signers the lineage names.
5. **Before the first release with it**: on an emulator, install its APK over the last release signed
   by the old key, with a recording in it, and compare the recording's SHA-256 and `dumpsys package
   com.benwrk.jabjotjai`'s `past signatures`, as the observation did.
6. **The test phone**: `adb install -r` the first APK with the lineage over the installed build, then
   check that `dumpsys package com.benwrk.jabjotjai` shows the new signer with the old one in
   `past signatures`, and that every recording is still listed.

Done when a dedicated key signs every build, carrying the lineage, the test phone's installed build has
updated to it without an uninstall (seen on the device, with the date), CI's secrets and expected
certificate digest name the new key and CI checks the lineage, and decision `0125` is accepted.

## See CI build a pull request with a key made for its run, on GitHub

Every pull request, whether or not its run can read the signing secrets, is built, tested and
linted with a key made for that run, keeps no APK past the day its release APK is held for the
emulator job, and fails if an APK carries the stable key (decisions `0059`, `0073` and `0115`). Not
yet run on GitHub. Done when a pull request, such as one of Dependabot's, has been built so there,
its APKs checked and none kept but that one.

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
front, One UI sometimes skips telling the updated app, which `docs/spec.md` `update-resumes-within-an-hour` handles.
With the app not in front, twice on 2026-11-28 the operating system started nothing after the
update, and the recording stayed stopped until the app was opened. Now the watchdog (`docs/spec.md` `watchdog`)
resumes such a recording where the app runs unrestricted, or says it stopped, 5 to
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

## See the sensor link's recoveries on a phone

Since decision `0057` the app keeps the sensor connected itself, and since decision `0080` connects it
again for a stream that fails or falls silent (`docs/spec.md` `keeps-trying-to-connect`, `missing-stream-reconnects`), all tested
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

Built (`docs/spec.md` `waiting-for-sensor`, decision `0052`) and seen on an emulator with a fake sensor on
2026-12-05. Still open:

- **Seen on the test phone** on 2026-12-08
  (`docs/observations/the-0.13-build-on-the-test-phone.md`): the H10 asleep from the start of a
  recording, until the notice a minute later (`docs/spec.md` `nothing-received-notice`, decision `0071`); and the
  strap taken off during one, which the H10 answers by sending on without skin contact: the monitor
  and the notification showed dashes for the heart rate, the notice of no skin contact came a minute
  later, and it went once the strap was on again (`no-contact-notice`, decision `0072`). Not noted there:
  Main's card, the beep and the heart's flash while the sensor reported no skin contact.
- **Seen on the test phone with the device's Bluetooth off**: the request to turn Bluetooth on
  before New recording, and the card, the monitor, the notification and the notice after a minute
  while it is off (`docs/spec.md` `waiting-for-sensor`, decision `0061`), each seen on an emulator only.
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

## Walk the user through exempting the app from battery management

`AGENTS.md` ("Capture") requires it: vendor battery management can end a recording silently, so
the app has to guide the user through exempting it, with the settings paths verified on the
actual device. Main suggests running unrestricted (`docs/spec.md` `battery-suggestion`, decisions `0040`
and `0041`), and warns while Restricted, Sleeping apps or Deep sleeping apps would end a recording,
naming a stop deep sleep made (`docs/spec.md` `background-restriction-warning`, decision `0047`). What each of One UI
9's battery settings did to a recording on the test phone, where each is and the ways out of each
are in decision `0047`'s Evidence.

Still open: **how long unused puts an app to sleep or deep sleep by itself** has not been tried.

A restart of only Android's system process, which was put down to battery optimisation, no longer is:
Main's suggestion and the offer to resume tell a start-up by Android's count of them, which the app
keeps for each segment, as resuming does (`docs/spec.md` `battery-suggestion`, decision `0120`). Seen on an
emulator only.

Done when how long unused puts an app to sleep has been tried on the test phone.

## Fit the monitor at the default text size and larger

Built (`docs/spec.md` `monitor-nothing-cut`). On the test phone on 2026-12-08 the monitor and the viewer
fitted in portrait and landscape at 1.0 and 2.0, in British and US English, Stop and the lock whole
(`docs/observations/the-0.13-build-on-the-test-phone.md`); a tall trace crossing its label is left
as it is (`docs/wont-fix.md`). Still open:

- **The top bar with the beep failing**, whose warning takes room there, has not been seen, since
  the beep cannot be made to fail from outside the app.
- **An RR scale end of five digits**, which stood one digit into the trace, is written smaller to fit
  the room kept for the scale (`docs/spec.md` `monitor-nothing-cut`), seen in tests only. It takes an automatic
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
moment shown alone (decision `0107`, `docs/spec.md` `automatic-gain`), seen in tests only. Where the
playhead lands in the past, the gain now fits what the screen shows rather than what live drew there
(decision `0118`), so the REPLAY banner's taking height from the rows (`0107`, "Open") changes only
how much the rows show. Done when a gap has been watched at live and played on through on the test
phone without the gain changing within it.

## Measure the monitor's work and take it off the main thread

The monitor's readers now take their lines in and copy what the screen shows on a thread of their
own, at the main thread's priority, and the past played back is copied at most once a frame
(decision `0122`, `docs/spec.md` `monitor-own-thread`). Before, each line reached the main thread as a
message of its own between frames, and each snapshot copied all the waveform kept, about 700 KB at
the default traces. Measured on API 37 emulators with the fake sensor and the debug build, the host
busy with other work, so runs of one build differ (decision `0122`, Evidence, has the method and
every figure):

| | before | after |
| --- | --- | --- |
| 1 core, about 2 GB: opening, the whole sweep shown | 47.0 s, 48.7 s | 8.8 s, 8.6 s |
| 1 core: 8×, moments of the past shown a second | 0, 0 | 14.6, 11.4 |
| 1 core: 8×, main thread's CPU, ms a second | 412, 488 | 338, 415 |
| 4 cores: 8×, main thread's CPU outside frames, ms a second | 88 | 27, 44 |
| 4 cores: 8×, allocated, MB a second | 47.8 | 41.8, 41.8 |

Reading on `Dispatchers.IO` instead, at nice 0 against the main thread's -10, freed the main thread
on 4 cores but on 1 core was no better than before. At the main thread's -10 the reading thread was
measured not to delay capture's stamping or writing more than at -4 or 0 (decision `0122`,
Evidence); whether capture's own threads, at 0, should run above the screen's is open there. The
capture service's own reader takes its lines in on a thread of its own (decision `0119`).

Still found by reading, not measured:

- Each frame, each trace allocates two `Path`s and a list of runs. Each heart-rate or RR trace works
  its automatic scale out once for all its rows, and only when a value arrives, leaves or enters,
  no longer per row per frame (`TrendScaleHold`), but drawing each row still walks every point of
  the trace's history, earlier segments included, at every frame, although at 15 to 60 minutes a
  row moves about a pixel every few seconds. The review's figures (1.3 ms a row, 6.5 ms a frame for
  5 rows of 60 min with 40,000 RR values, on a desktop JVM) were for the scale and no longer apply.
- The playback bar is composed again whenever the monitor is, about once a second, since the
  timeline's gaps arrive as a new list each time (`docs/spec.md` `timeline-gaps`). Not measured.
- Reading a recording to view it, and a resumed recording's earlier segments, checks each waveform
  frame's text with `isWholeObject`, so a damaged line is counted rather than left as a silent
  blank (`docs/spec.md` `unreadable-lines`). On a desktop JVM that check took about as long as the rest of the read: 114
  to 190 ms against 85 to 100 ms for 89 MB, about 2.3 h of recording (2026-12-05), so it roughly
  doubles the wait before a night plays in the viewer. Checking only the braces and for a zero byte
  with `String.indexOf` took about 10 ms. It still catches zero bytes, two lines run together, a
  line cut short and an object closed early, but misses the start of one frame spliced to the end
  of another and a string left open. Time both on the test phone before choosing.

On the 1-core emulator a frame of the monitor took 50 to 100 ms before and after, most of it in the
draw phase, and its main thread ran 340 to 540 ms a second in either build: drawing, not reading, is
now what holds a slow phone's screen back. Opening the monitor has one frame of 190 to 480 ms on 4 cores in either build, with the
main thread busy inside the frame rather than between frames; most likely the page composed for the
first time, not traced.

Nothing is read for the monitor while it is not on screen any more (`docs/spec.md` `monitor-not-read-offscreen`).
Done when a CPU and allocation trace of the monitor on the test phone, live and replaying at 8×, has
been recorded and compared with these figures, and says whether the drawing above is worth the work.

## Decide whether capture runs in a process of its own

Since decision `0119` the capture service runs nothing on the main thread but what Android calls there:
starting (14 to 56 ms on a one-core emulator) and the SDK's connection callbacks. A screen that holds the
main thread no longer stops the live reading, the notification or a segment's ending, and the file is
written on. Two exposures remain, both from sharing the process with the screens:

- **A screen not responding ends capture with it**: the app is declared not responding once a touch
  waits 5 s, and the process can then be ended (decision `0119`, Consequences). On the one-core
  emulator, before the monitor's reading moved off the main thread (decision `0122`), Main or the
  monitor on screen kept the main thread 86 to 97 % busy, its longest message
  0.2 to 1.1 s, and no run's exit records show one; it was seen once, in the log, with the host's CPU
  96 to 100 % busy, while the runtime took 4.5 s to suspend all threads.
- **A held main thread delays reconnecting**: a dropout during a 4 s hold ended 0.85 to 1.4 s after the
  hold, since the SDK calls `deviceConnected` there. The dropout is longer by as much, and the file
  shows all of it.
- **Any crash of a screen ends the recording**: the screens and the capture service share the process,
  so an uncaught exception in either ends both, as does an ANR closed through Android's dialog. Until
  decision `0139` such a stop was offered, never resumed, so a crash at night left the recording stopped
  until morning. Since `0139` the operating system's creating the service again, or the watchdog,
  resumes it once, though not after a second crash in a row; the time until then is an interruption all
  the same.

The options:

- **Stay in the app's process**, and keep the screens' main thread short instead (`Measure the monitor's
  work and take it off the main thread`). Nothing more to build; both exposures stay.
- **Run the service in a process of its own** (`android:process`): no screen could end capture or delay
  its reconnecting, and the live screens already read the raw file. But `Capture`'s state, the
  service's `CaptureTimeline`, `DisplaySettingsStore` and the beep's `Capture.live` (decision `0096`)
  are shared in memory today and would need a channel between the processes, recovery and the
  watchdog would act from two processes, the tests' fake sensor would have to reach the service's
  process, and a second runtime costs memory on the phones this is for, how much not measured.
- **Decide once the test phone has been measured**: the monitor's main-thread work there, from the
  trace `Measure the monitor's work` asks for.

Done when one is chosen, with a decision.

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
  on (`docs/observations/what-each-version-0.1-to-0.14-was-seen-doing.md`), and Android's source keeps a foreground service's wake lock in Doze. What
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
read 2026-12-09), and the app starts the capture service again whenever it comes on screen during a
recording (`docs/spec.md` `beep-after-resume`, decision `0056`). Seen on 2026-12-09
(`docs/observations/the-beep-in-the-background-on-android-17.md`):

- **Google's API 37.0 image enforces it**: the beep of a recording resumed after an update or a
  restart was silenced until the app was opened, and after a restart even then, until its track was
  opened again. Decision `0110` moves the beep onto a new track when the app comes on screen
  (`docs/spec.md` `beep-after-resume`), tried there: nothing cut off and the hum unbroken, for a second track
  for under 0.2 s and, once, a beep up to about 55 ms late (its Evidence). The app cannot tell whether
  its track is silenced: no public API says so, up to API 37.2.
- **Its API 37.2 image and Android's released source exempt an app holding `BLUETOOTH_CONNECT`**, as
  this one does while recording, logging "would be muted … level: full, reason: 2" and playing on. The
  test phone's lines of 2026-12-08 are that pattern. The exemption is not in the documentation.
- **The capture service's type is enough**: the source gives audio control to a foreground service of
  any type started on screen, with a note to limit it "to specific FGS types" later, and under the
  exemption a foreground service of any type but `SHORT_SERVICE` will do.

Still open: whether a later Android drops the exemption or limits the types. Done when the beep has
been tried after a restart on the first API 38 image, the reason in its `AudioHardening` line read.

## See the data kept through uninstalling come back on the test phone

One UI's uninstall dialog offers Keep app data, unticked, as seen on the test phone (decision `0088`),
and on an API 37 emulator the data kept was there once the app was installed again (`docs/spec.md`
`keep-data-on-uninstall`). Not seen on the test phone: the data kept coming back once the app is installed again,
and an uninstall during a recording, kept and installed again, which by the code offers that recording
rather than resuming it. Try both in the Dual Messenger copy, apart from the recordings
(`docs/memories/a-dual-messenger-copy-cannot-ask-for-permissions.md`): data kept needs a reinstall
signed with the same key and not an older version, `adb uninstall` does not ask, and Clear data still
deletes everything. Done when both have been seen there.

## Split CaptureService and narrow Capture

`CaptureService` holds the service's life and wake lock, the header, the live reader and the
earlier-file reader and the notification, and loads display settings before `startForeground`; the
beep left it for `BeatBeep` (decision `0096`). `Capture` carries monitor types (`MonitorSnapshot`, a
mutable `CaptureTimeline`), and the screen writes into it for the beep to read (monitor visibility),
so `capture` and `monitor` depend on each other. The service reaches the sensor
through `SensorApi`, which the `Application` supplies, so tests give it a fake sensor (decision
`0021`). The segment-to-file-name mapping is written in four places.
`UpdateReceiver` and `onStartCommand` read files and the operating system's exit records on the
main thread. The watchdog's alarm is moved on
from the capture thread, and `AlarmManager` waits on Android's system process, which can hang for a
minute before it is restarted, as one did on an emulator on 2026-12-05; the minute's note that the
segment is still captured is written first, but the alarm call belongs off the capture thread.
Nothing tests that a second Stop leaves the first to finish (`CaptureService.stopping`). Done when
the service composes a live reader and a notifier, each plain Kotlin and tested;
`Capture` holds only the capture's state and live reading, with no dependency back from `capture`
to `monitor`; one class names the raw directory's files; the SDK is supplied from outside the
service (a decision says how, under `AGENTS.md`'s rule against switches in shipped builds); and
that main-thread and capture-thread work moves off them.

## Find whether a start asked while a Stop is ending begins a second segment in the same service

A Stop sets `running` false as its segment begins ending (`CaptureService.stop`), and a start goes
ahead whenever `running` is false (`CaptureService.start`). Only an ending left by a service already
destroyed makes a start wait (`onStartCommand`), so a start that reaches the service while a Stop's own
ending is still under way might begin a second segment in the same service, beside the one ending,
and the Stop's `finish` then stop the service under it. A lead from reading the code in a review of
the service's endings: not tried on a device or an emulator, and no test covers it. Done when a test
with the fake sensor asks for a start while a Stop's ending is held, and either shows the start
going ahead cleanly or fails until it waits for that ending.

## Find whether the sensor's time can jump between frames without the SDK stamping it across

The dropout finder counts frames the sensor lost from the frame after them, which SDK 9.0.0 stamps
back to the frame before, so its samples read as steps of at least 1.5 periods (`FrameHoles`,
decision `0126`). A jump in the sensor's time between two frames whose own samples are evenly spaced
is not counted as a dropout, and readers join across it. The fake sensor makes one between passes of
its looped recording, of about 2.5 s. Whether a real H10 can deliver one through the SDK is not
known. Done when the SDK's source and the raw files kept show whether one can arrive from a real
sensor, and, if one can, the finder counts it as a dropout, with a test that fails without it.

## See whether a drenched strap shrinks the H10's ECG

In every exercise session recorded, the ECG's R and S waves fell to a third to a half of their height
9 to 17 minutes in, with the beat's shape kept and the contact flag on
(`docs/observations/the-h10s-ecg-shrinks-to-a-third-to-a-half-early-in-exercise.md`). The likeliest
explanation is the strap's fabric, soaked with sweat, conducting between the two electrodes and
shunting part of the signal: that would lower the height and keep the shape. It is untested, and until
it is, nothing that compares beats' heights within an exercise session can tell the strap from the
heart.

A test sitting still at a desk, in one recording of about 8 minutes, each step starting on a round
minute so it can be found without a mark:

1. **Minutes 0 to 2**: only the electrodes moistened.
2. **Minutes 2 to 4**: the whole strap soaked without taking it off, with water and a pinch of salt,
   as wet as it is in a run.
3. **Minutes 4 to 6**: the fabric dried with a towel, the electrodes left damp.
4. **Minutes 6 to 8**: left as it is.

Measured beat by beat: the R and S waves' height and the shape against the median beat, with heart rate
and the accelerometer to rule out movement. Done when the recording has been analysed and the
observation says whether soaking the strap shrinks the ECG and drying it brings it back.

## Measure the delay between the H10's ECG and its accelerometer

The time from an R wave to the heart's vibration in the accelerometer is a measure of its own
(`docs/ideas.md`, "The heartbeat in the accelerometer"), but only once the two streams' timing is
known. Both are stamped on the sensor's clock. Polar's page for the H10 gives their rates and ranges
and no filter, delay or shared clock (polar-ble-sdk `documentation/products/PolarH10.md`, read
2026-12-12). In the SDK's issue 674 a user asks whether a sensor's accelerometer and its other streams
share one clock, and the thread read on 2026-12-12 has no answer. In issue 580, a reply from an account
named for Polar says only that a timestamp is the sensor's time for the last ECG sample before the
packet is sent. Nothing found measures the offset between the two streams of one H10.

A test sitting still, in one recording of about 6 minutes, each step starting on a round minute:

1. **Minute 0 to 1**: still.
2. **Minutes 1 to 3**: about 30 sharp taps with a knuckle on the sensor itself, 3 to 6 s apart and
   irregular, so that they cannot be taken for heartbeats. A tap, not a blow that would take either
   stream to its limits.
3. **Minutes 3 to 5**: about 15 taps on the strap over the left electrode, then 15 over the right.
4. **Minute 5 to 6**: still.

A tap moves the accelerometer and the electrodes at the same instant, so the time between its onset
in the two streams is their offset as the sensor stamps them. Averaged over the taps, aligned on the
interpolated onsets, it should come to a few milliseconds. The ECG's own filter may delay a tap's
artifact differently from a QRS, so the result is a correction good to a few milliseconds, not exact.
It can share a recording with "See whether a drenched strap shrinks the H10's ECG", taps first. Done
when the offset and its spread are in an observation, and
`docs/observations/the-h10s-accelerometer-carries-the-heartbeat-when-still.md` uses it.

## Decide whether a recording's page shows an unreadable ending note in amber

`docs/spec.md` `amber-for-faults` has a file or an ending note that cannot be read marked in amber, as a
technical fault. A row on Main and in the bin does that: "Stopped unexpectedly (its note cannot be read)"
is in amber (`MainScreen.kt`, the ending line). A recording's page does not: its Ended fact carries no
amber, and its files' section draws each segment's ending in grey (`RecordingScreen.kt`). Found while
the spec was checked against the code; the spec keeps its statement, marked "Unsettled" under
`recording-page`.

The options:

- **Amber on the page too**, on the Ended fact and on that file's line, as the rule says and as the row
  has it.
- **Leave the page as it is**, and narrow the rule to the rows: the page's facts are read one by one,
  and the files' section is for looking into what happened, not for warning.

Done when one is chosen, the spec says it without the mark, and the code matches.

## Decide whether a row's text may move as selecting starts

`docs/spec.md` `selecting` says, after Material 3, that nothing on the screen moves when selecting
starts (decision `0037`). On Main and in the bin each recording's checkbox comes in before its row and
moves the row's text along, and its own icons are hidden (`MainScreen.kt`, `BinScreen.kt`); only the
list's scroll is held. `bin-page` already has the bin's date stand in line with its row "while selecting
too". Found while the spec was checked against the code; the spec keeps its statement, marked
"Unsettled".

The options:

- **Keep the text still**: the checkbox takes the place of something already there at the row's start,
  or room is kept for it, so the rows do not move.
- **Let the text move**, and narrow the rule to the list and the screen: nothing scrolls, and nothing
  but the rows' own contents moves.

Done when one is chosen, the spec and `docs/rules/ui.md` say it without the mark, and the code matches.

## Decide whether the accelerometer's label is muted in replay

`docs/spec.md` `chart-replay-muted` has the traces, their labels and the reading under a finger take
their own colours, muted, while the running recording's monitor shows its past (decision `0062`). The
accelerometer's label keeps its words and its scale in full white, and only its X, Y and Z are muted,
while the ECG's and the RR row's labels are muted whole (`MonitorScreen.kt`, the accelerometer's
label). Found while the spec was checked against the code; the spec keeps its statement, marked
"Unsettled".

The options:

- **Mute the whole label**, as every other label is, so the past reads the same across the chart.
- **Keep its words in white**, and say in the rule that the axis letters carry the signals' colours
  and only they are muted.

Done when one is chosen, the spec says it without the mark, and the code matches.

## Decide whether the monitor's clock is drawn smaller where its row is too narrow

`docs/spec.md` `dates` has a date, a day or a time drawn smaller, just enough to fit, where a window is
too narrow for it whole (decision `0132`). Playback's bar and the pages do that; the monitor's clock does
not: it takes a row of its own where it would be squeezed beside the device's battery
(`monitor-top-bar-rows`), and its text has no smaller size (`MonitorTopBar.kt`, the clock's value).
Whether any window is narrow enough to cut it on its own row is not known. Found while the spec was
checked against the code; the spec keeps its statement, marked "Unsettled".

The options:

- **Give the clock the smaller size too**, as every other date and time has, whether or not a window is
  found that needs it.
- **Leave it**, after measuring the clock on its own row in the narrowest window Android allows at the
  largest text size, and narrow the rule to say its own row is its way of fitting.

Done when one is chosen, the spec says it without the mark, and the code matches.

## Find why the interruptions script once saw no ending note the watchdog had written

In one of 20 local runs of `scripts/interruptions.sh` on an API 36 emulator, the step after the
watchdog's alarm failed with "the watchdog wrote no ending note". The app's log shows the note written
before the notice was posted. The script's `adb shell ls` check took about 21 s and then failed, which
looks like adb stalling rather than a missing file; mechanism unconfirmed. `has_ending_note` throws away
adb's standard error, so a repeat could not be told apart. Done when the check keeps adb's standard
error and exit status in the log, retries once on an adb failure as distinct from a missing file, and a
repeat, if any, says which it was.

## See a page's top bar come back when selecting starts in a tablet-sized window

`PageTopBarScrollTest`'s test that selecting brings a page's scrolled-away top bar back fails 0 of 3 in a
1848x2960 window at density 240, on master as on later builds. It passes in CI's phone-sized window, so
CI does not show it. Whether the bar fails to come back there, or the test's gesture does not scroll it
away first, is not known. Done when a tablet-sized run shows which, and the bar comes back, or the test
says why a window with room for two panes needs no scroll at all.

## Let three instrumented tests close the view models they make

`PageBesideTheListTest`, `RecordingScreenTest` and `WholeDatesTest` each make a `RecordingsViewModel`
that outlives the test. A view model left alive can take the next test's nothing-recorded event, so
`NothingRecordedNoticeTest` fails when it runs after them in an order other than CI's alphabetical one.
The `OwnedViewModels` rule that newer tests use closes them. Done when those three use it, and the notice
test passes after them in a hand-ordered run.
