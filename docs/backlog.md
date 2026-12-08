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
  held upright (`docs/spec.md` 0.13 item 23), the device's battery stands at the top bar's end
  beside Stop even at live (0.13 item 46), and the timeline breaks at gaps (0.13 item 47).
- **The README says "gaps" for the count on the monitor and in the notification**, which is the
  recording's dropouts and says "Dropouts" since 0.13 item 49.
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

## Decide whether a segment's header stores the time zone it was made in

Every wall-clock time a raw file holds is UTC (`wall_ms` and the segment's name), and the app shows
times in the device's current zone, which the owner wants kept (2026-12-08). What no file holds is
the zone a recording was made in, and that cannot be added afterwards. The UTC instants stay exact,
but once the device has changed zone, or the files are read elsewhere, a recording's local time of
day can be worked out only from knowing where its wearer was (review of 2026-12-05).

Others keep the zone beside UTC times, whichever zone they show. Health Connect gives each record a
`startZoneOffset` and `endZoneOffset`, and its guide works them out from `ZoneId.systemDefault()`
at the record's time rather than defaulting to UTC
(developer.android.com/health-and-fitness/health-connect/write-data, read 2026-12-08). Strava's
activities carry a `timezone` and a `utc_offset` beside the UTC `start_date`, in the API
reference's sample responses (developers.strava.com/docs/reference, read 2026-12-08).

The options:

- **Store the zone's id and its UTC offset at the start** as an optional header field, with a
  record when the device's zone changes during a segment. This is schema 2.2, a section in
  `docs/raw-format.md`, `RawCodecTest` and a reference recording (`docs/rules/raw-format.md`).
  Nothing on screen changes; showing a recording's own zone, or noting it beside a time, becomes
  possible later.
- **As now**: nothing stored.

Every recording made before it is chosen stays without it. It can share the schema change with
"Decide whether a segment's header names the commit of the build that wrote it". Done when the
owner has chosen, and it is built if chosen.

## Decide whether a segment's header names the commit of the build that wrote it

The header's `app` names the version in `app/version.txt`, which moves only just before a release,
so a segment written by a build made between two releases names the earlier release, which did not
write it (review of 2026-12-05). Only builds between releases are affected, the owner's own and
CI's builds of master; no signal data is wrong, and files already written can be narrowed down by
their start time against git history. The options:

- **Store the build's commit**, taken from git at build time, with whether the tree had uncommitted
  changes, as an optional header field: schema 2.2, a section in `docs/raw-format.md`, and the
  README's release steps changed with it.
- **Move `app/version.txt` on straight after each release.** It makes a released version's name
  mean that release only, but two builds between releases still read the same; and a device on
  such a build refuses a later patch release of the older line, whose version code is lower.
- **As now.**

Done when the owner has chosen, and it is built if chosen.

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
- **Seen on the test phone with the device's Bluetooth off**: the request to turn Bluetooth on
  before New recording, and the card, the monitor, the notification and the 5-minute notice while it
  is off (`docs/spec.md` 0.13 item 32, decision `0061`), each seen on an emulator only. Main's card
  after Bluetooth comes back on was not looked at there either.
- **The 5-minute notice keeps the cause it was posted with**: switching Bluetooth on (or off) while
  it shows leaves it saying the old cause until something is received, as it already does for
  whether the sensor is connected. Saying the new cause in place would need the notice posted again
  with `setOnlyAlertOnce`, and only while it is still shown.
- **Main's "You won't be told if a recording stops"**, shown while notices are off, does not say
  that the notice that nothing is received is lost too.

Done when each case has been seen on the test phone, and what the screen says with notices off has
been settled.

## Decide whether to accept decision 0061 on Bluetooth that is off

Decision `0061` is Proposed and amends `0052`. Built on it and seen on an emulator only
(`docs/spec.md` 0.13 item 32): New recording, and Resume on Main or in a notice, ask the operating
system to turn Bluetooth on when it is off. The options:

- **Accept it**: the recording starts whatever the request's answer, refusal included, and says
  while it waits that Bluetooth is off.
- **Start nothing when the request is refused or dismissed**, which Android reports alike
  (`RESULT_CANCELED`), so a dismissal by mistake would refuse the start too.

Done when the owner has chosen, and `0061` says Accepted or a new entry replaces it.

## Decide whether to accept decisions 0065 to 0068 on the notification, the beep's words and the debug APK

Each is Proposed. What rests on them, built, and seen in tests or on an emulator only:

- **`0065` keeps the notification on Android's template, with no custom view and no icons**, so it
  can stay a Live Update; a custom layout with icons for RR, dropouts, battery and contact would
  lose promotion. Still unknown: what promotion does on devices other than the test phone.
- **`0066` keeps the notification's channel at low importance, with no sound** (`docs/spec.md` 0.1
  item 4). Still to see on a device that can hide silent notifications' icons, such as a Pixel:
  whether a promoted notification keeps its heart with them hidden, as AOSP's source reads, and
  whether an unpromoted one loses it.
- **`0067` says in the background beep's hint and the "Recording resumed" notice, on Android 17 and
  later, that a resumed recording's beep waits for the app to be opened** (0.13 item 53), rather than
  leaving it unsaid or playing the beep as an alarm. Also left to the owner there: whether an
  update, or the operating system starting the service again, should post a notice of its own while
  the beep is wanted in the background, since neither posts one today.
- **`0068` keeps the debug APK on releases and in CI**, while it is the only way to copy recordings
  to a computer, with notes saying that it installs over the release build and lets anyone who can
  use adb on the phone copy the recordings off. When the app can export, both places drop it
  together, as `0068`'s "To undo it" says.

Done when the owner has accepted each or chosen otherwise, and each says Accepted or a new entry
replaces it.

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
  whole tip, so the sensor's name is drawn green, amber or red with it. The device's clock and
  battery no longer share one: decision `0062` gives each a target of its own, the battery at the
  bar's end beside Stop.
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

## Decide whether to accept decision 0064 on dropouts

Decision `0064` is Proposed, settled without the owner at the owner's request. Built on it and seen
on an emulator only (`docs/spec.md` 0.13 items 49 and 50): the gap count is the recording's dropouts,
each loss of the connection or a stream counted once as it begins, across every segment and without
the interruptions, and a recording says what its dropouts lost. Left to the owner, in its Open
section:

- **The words** "Dropouts" and "dropped out 2 times".
- **Whether a silence that ends by itself** (`stream_silent` to `stream_heard`) counts as time not
  recorded. Decision `0028` says it is not a gap.
- **Whether the wait for a recording's first frame after Start** counts as time not recorded, as it
  now does after a resume (0.13 item 51).
- **Whether a stream that never delivers in a segment while another does** counts: a resumed segment
  whose heart rate comes back but whose ECG stays unavailable for hours says an interruption of a
  few seconds and no dropout.

Still to see on the test phone: Bluetooth switched off during a recording, and a resume, each on the
monitor's count, the notification, Main's card and row, and the recording's page. Done when the
owner has accepted `0064` or chosen otherwise, and each has been seen there.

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

## Work out where a segment's dropouts are in one place

Two pieces of code follow the writer's gap records by the same rules. `DropoutTracker`
(`recordings/Dropouts.kt`) counts the dropouts and the time they lost, for the monitor's count, the
notification, Main and a recording's page (decision `0064`); `SegmentIndex.noteDropouts`, with
`CaptureTimeline`'s open and closed dropouts, marks where they are, for the timeline's breaks
(decision `0063`). They were built apart and put together on 2026-12-05. Both open a dropout from
each stream's last frame at a `disconnected` or `stream_error` and close it at the stream's `gap`
record or its next frame, but nothing checks that they agree, so a change to one could leave the
count and the breaks saying different things. Done when one implementation gives both, with a test
on the reference recordings that the breaks, the count and the time lost agree.

## Decide how the monitor shows an interruption between segments in the past

Playing a finished recording, or the running one's past, through the time between two of its
segments, the waveform rows go blank as it passes (decision `0053`) and the timeline breaks there
(decision `0063`), but the top bar's connection icon shows the earlier segment's last state, as the
connection is the playhead's (decision `0062`), and the waveform readout gives only a time there,
not "gap". Setting the connection to unknown would show "Waiting for the sensor" in amber, which is
wrong for a recording that is over, so an interruption needs a wording, an icon and a colour of its
own. The options:

- **A connection state of its own**, such as "Not recording" or "Interrupted", with an icon and a
  colour chosen under decision `0043`, where amber is for warnings and faults.
- **No connection icon at all** over an interruption.
- **The last state, greyed out.**

Under any of these, the waveform readout would say "gap" over the interruption, as the heart-rate
row does. Done when the owner has chosen and it is built.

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

Built (`docs/spec.md` 0.13 item 48) on decision `0063`, Proposed, and seen on an emulator only. Done
when it has been tried on the test phone, held upright and on its side, with a night-long
recording, and the owner has accepted `0063` or chosen otherwise (see "Decide on decision 0063's
proposals for the timeline"). Two things to judge there: whether fine, about 3.6 s a pixel for a
night held upright, is fine enough (the steeper 1, 1/4, 1/16, 1/64 is the rejected alternative), and
whether the tip, which on its side stands over the top bar at fine speed, hides what is looked for.

## See the timeline break at every gap on the test phone

Built (`docs/spec.md` 0.13 item 47) and seen on an emulator only: in the viewer, a resumed recording
and a reference recording with dropouts. Not seen anywhere: a dropout growing at live on a running
recording, which is unit-tested only. The wiring in `MonitorScreen` that works out the gaps of the
running recording and hands them to `PlaybackBar` has no test. Done when, on the test phone, a
resumed recording and one with a dropout each show a break at every gap, and a dropout under way at
live shows as a break growing at the line's right end. How the breaks look rests on decision `0063`
(see "Decide on decision 0063's proposals for the timeline").

## Decide on decision 0063's proposals for the timeline

Decision `0063` is Proposed. Built on it, seen on an emulator only (`docs/spec.md` 0.13 items 47 and
48):

- **Scrubbing speeds**: 1, 1/2, 1/4 and 1/8 in bands of 50 dp up from the line, after Apple's iPod
  app and OBSlider; or steeper, such as 1, 1/4, 1/16 and 1/64; or zooming instead.
- **The speed named in a tip above the finger at every speed**, with "Slide up for finer scrubbing"
  under all but the finest.
- **Gaps drawn as breaks in the line, in no colour**; or a colour of their own, which decision
  `0043` keeps amber from.
- **Whether stretches with nothing in them that are not gaps break the line too**: a segment
  waiting for its sensor before any frame, and a stream written silent while connected. The first
  includes the seconds a resumed segment spends connecting again: Main counts them as not recorded
  (0.13 item 51), but the timeline's break for the interruption ends at the resumed segment's
  header, so the line runs on unbroken over them.

Done when the owner has chosen, and `0063` says Accepted or a new entry replaces it.

## Make it plain what on the monitor is live and what is past

Built (`docs/spec.md` 0.13 item 46) on decision `0062`, Proposed, after the owner found it
confusing, while scrubbed back, which part of the screen showed the past and which showed now
(2026-11-28): a banner that goes live, muted traces, and a top bar that gives the moment shown with
what is about now apart. Not yet tried on the test phone.

Left to the owner in `0062`:

- **Whether the connection stays the playhead's in the past.** It now is, as the proposal implied, so
  while the past is shown nothing on the monitor shows a disconnection happening now; only the
  notification, pulled down, does, since the monitor hides the status bar. The alternative is to
  keep the connection as it is now and move it beside Stop.
- **Whether the top bar's heart rate and other numbers take the muted colours too.** The proposal
  asked it of the traces only, so they keep their colours.
- **Whether the banner is worth its height**: about a twelfth of the chart held upright and a fifth
  held sideways, with the rows resizing on leaving live and coming back, as during a drag of the
  timeline that starts at live.

Options to weigh once it has been used: the live heart rate shown small beside a replayed one; the
waveforms scrolling with a playhead line at the right while in the past, which overrides each row's
own choice; and the timeline shaded from the knob to live. The interruption's own wording stays with
"Decide how the monitor shows an interruption between segments in the past". Done when the owner
has accepted or changed `0062` and weighed those, a glance tells past from live on the test phone,
and `docs/spec.md` says what each part of the monitor shows in the past.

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

`docs/spec.md` 0.1 item 4 lists it; 0.3 item 9 and the code leave it out. Only with the heart rate
hidden on the lock screen (0.13 item 2) does the notification say how long the recording has run,
"Recording for 2h15m", and only while the device is locked or its screen off; `CaptureService`'s
comment now says so. The platform's chronometer keeps the notification promotable
(`hasPromotableCharacteristics`, SDK 37 source, looks at neither it nor `when`), but it counts from
`when`, and two observations on the test phone go against setting `when` to the start: One UI drew
the chronometer against the end of the title ("HR 72 bpm06:52"), and with `when` at the start, One
UI's newest-first sort pushed the notification's icon out of the status bar (both 2026-11-27). The
options:

- **Leave it out**, and correct 0.1 item 4, which lists it.
- **The platform's chronometer from the start.** It stays promotable, but `when` would be the start
  again, which both observations go against, so it needs seeing on the test phone first.
- **The time in whole minutes, such as "2h15m", in the second line of text**, as the lock-screen
  words already have it. It costs one more post a minute and runs into neither observation, but
  changes the lines 0.3 item 9 set out.
- **`MetricStyle` with a stopwatch metric, on Android 17 only.** Its start does not depend on
  `when` and it stays promotable, but the template changes and nobody has seen it on One UI.

Whichever is chosen, the spec should also say that heart rate and RR leave the notification while
the screen is off (`NotificationContent.of`). Done when the owner has chosen, and the spec, the code
and its comments agree.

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
  suppressed". The words decision `0067` added to the beep's hint and the "Recording resumed"
  notice (0.13 item 53) assume that it does.
- **Android's source notes that background audio may later be limited to certain foreground
  service types**, and the capture service's type, `connectedDevice`, may then stop being enough.

Done when heard so on the test phone.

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

## Decide where a recording's kept derived output goes

Main lists a file as a segment only if it is named `<segment>.jsonl`, with no other dot, so a file
beside it such as `<segment>.rpeaks.jsonl` is not taken for a recording that cannot be read
(`RecordingIndex`), and such files already move with their segment to the bin and back
(`docs/raw-format.md`). The dropout counts are kept in the app's cache, since they can be worked out
again (decision `0064`). Where kept derived output goes, the detectors' overlays and the notes file,
is still the owner's to choose, best settled with the first detector or notes file. The options:

- **Beside the segment, as `<segment>.<kind>.<ext>`**, which the bin and a device-to-device transfer
  of `files/raw/` already carry.
- **A folder of its own**, which deleting a recording and a transfer would leave behind unless both
  learn about it.
- **The app's cache**, which suits only what can be worked out again.

The notes file's half is also in "Shape how recordings are stored and described, reach the user's
own cloud, and stream live". Done when the owner has chosen, before the first detector or notes file
is written.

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
