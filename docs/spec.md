# Specification

What the app does now: one description, organised by feature, kept true by editing it in place
(decision `0145`). It describes the app as built on master. What a release did is this file at that
release's tag, `v0.N.0`; what changed between releases is in the release notes, generated from the
commit subjects (decision `0012`), and every change to a rule is in `git log -p docs/spec.md`.

- **Each rule states current behaviour.** A change to what the app does changes its rule in the same
  commit, and a rule that no longer holds is removed, not marked as replaced.
- **Each rule starts with its id in brackets**, such as `[bin-kept-30-days]`. Cite a rule by its id:
  in this file in backticks, `bin-kept-30-days`, and elsewhere after the path, "`docs/spec.md`
  `bin-kept-30-days`". An id stays with its rule when the rule is reworded or moved, and is never given
  to another rule; when a rule is split, the id stays with the part its citations mean.
- **"Verified:"**, under a rule, says where and when it was seen working, and what has not been seen
  yet. A finding that takes more than a line is in `docs/observations/`; what each version up to 0.14
  was seen doing is in `docs/observations/what-each-version-0.1-to-0.14-was-seen-doing.md`.
- **"Unsettled:"**, under a rule, marks one where the rule and the code disagree and which is right is
  still to be decided; the question is in `docs/backlog.md`, under "Decide …".
- **Next**, at the end, holds behaviour chosen for the next version but not yet built. Built, a rule
  moves into its section, keeping its id.
- **Old item numbers.** Until decision `0145` this file was written version by version, its items
  numbered "0.N item M", as decisions still cite them. Such a number refers to this file at the tag
  `v0.N.0`; for 0.14, to this file at commit `74183443`.

Why each choice was made, and what was rejected, is in `docs/decisions/`; the principles that hold
everywhere are in `AGENTS.md`; the raw file format is in `docs/raw-format.md`. What the app might do but
has not been chosen is in `docs/ideas.md`, work known to be outstanding in `docs/backlog.md`, faults
left as they are in `docs/wont-fix.md`, and findings about the sensor, devices and data in
`docs/observations/`.

## Everywhere

- [anyone-can-use-it] **Anyone can use it.** No account, and no sensor is built in: the user finds and
  picks their own.
- [data-stays-on-device] **Data stays on the device.** Nothing is uploaded or synced, but for the
  display settings, which Android's backup keeps, and what a device-to-device transfer moves
  (`backup-and-transfer`).
- [no-battery-budget] **No battery budget** for now.
- [one-font] **The whole app is set in the monospaced font that ships with it**, the monitor's, so its
  screens, sheets and dialogs look the same on every device.
- [dark-from-launch] **The app is dark from launch**, whatever the device is set to.
- [launcher-icon] **The launcher icon is one ECG beat being written, ending at the live mark**
  (decision `0124`). On black, a green line comes in from beyond the icon's left edge, draws one beat,
  its P wave, QRS and T wave, and ends at the red live mark, the pen at now. A themed launcher draws it
  in the theme's colours from a layer of its own, the same trace and mark in one colour.

  Verified: on an API 37 emulator's Pixel Launcher, in colour and themed, light and dark, cut as a
  circle, a square and a 4-sided cookie; not yet on the test phone.

## Starting and stopping a recording

- [recording-is-start-to-stop] **A recording is everything from New recording to Stop**: its first
  segment and every segment it was resumed into (`resumed-in-new-segment`). It is the only unit the user
  sees; files are never shown but as a recording's files on its page and where data cannot be read
  (decision `0022`).
- [start-button-group] **While nothing records, Main's start is one large button group**: two buttons
  joined as Material 3's connected button group, with the app's button corners outside and tighter ones
  where they meet. Its wide part, "New recording with ⦿ A1B2C3D4", starts a recording, filled as Main's
  main action; its narrow part, always tonal, the sensor's mark with a cog, named "Use another sensor"
  when held, opens the picker. With no sensor known, "New recording" alone opens the picker.

  Verified: on the test phone, 2026-12-01, in its colours, with New recording alone in a copy of the
  app never opened before.
- [one-way-to-start] **New recording is the one way to start.** It connects without a scan to the
  sensor chosen in the picker, which is kept between runs, or, until one is chosen, to the sensor of the
  newest recording. The picker only chooses the sensor and returns to Main, whose New recording then
  names it.

  Verified: on the test phone, 2026-12-01: the picker choosing a sensor and returning to Main, the
  choice kept.
- [start-stays-on-main] **Starting a recording stays on Main.** Once it has started, the running
  recording's card comes in where the start was, growing down from the top, and "Recording started"
  shows; a recording already running when Main opens is simply there. The monitor opens only when asked
  for, from the card (decision `0039`).

  Verified: on the test phone, 2026-12-01.
- [offer-answered-first] **The offer to resume is answered before a new recording starts.** While it
  shows, New recording is shown unavailable, and a tap on it says to resume or dismiss the stopped
  recording first. Use another sensor stays available, since choosing one starts nothing.

  Verified: on the test phone, 2026-12-01.
- [start-asks-bluetooth] **New recording and Resume ask for what the connection needs, then start.**
  - Bluetooth permission is asked for alone, when one of them is tapped, so Main's list can be read
    without it. Without it the capture service cannot start.
  - Where the device's Bluetooth is off, they show the operating system's request to turn it on, and
    the recording starts whatever is answered (decision `0061`). This holds for Resume on Main and in a
    notice. A resume the app makes by itself asks nothing.

  Verified: on the test phone, 2026-12-01, Resume asking for Bluetooth; the request to turn Bluetooth on
  on an API 37 emulator only, 2026-12-05.
- [start-asks-notifications] **Before New recording or Resume on Main starts a recording while
  notifications are not allowed or either of the app's channels is turned off, a dialog asks**
  (decisions `0046`, `0142`): "Notifications are off", what is lost, such as "You won't be told if a
  recording stops.", then "The recording starts either way.", with Start without and Allow and start.
  Allow and start opens Android's dialog while it can still show and the app's notification settings
  otherwise; either starts the recording. Back or a tap outside the dialog closes it with nothing
  started. It is asked on a new install too, while Main's own panel is still the neutral "Allow
  notifications" (`notifications-panel`). Resume in a notice does not ask.

  Verified: in tests and screenshots on an emulator; not yet on the test phone.
- [start-survives-turning] **A recording asked for just before the device is turned still starts once
  its question is answered**, whether the operating system was asking for a permission or to turn
  Bluetooth on, or the app about notifications.
- [stop-asks] **Stop asks first.** The monitor's stop icon, and Stop in the recording's notification,
  which opens the app on the monitor, ask "Stop recording?", with Cancel and Stop; the question is kept
  as the device is turned. A question opened from the notification is asked only of the recording
  running then, so one left unanswered does not greet the next.

  Verified: on the test phone, 2026-12-08, a question left unanswered not greeting the next recording;
  Cancel and Stop in tests and screenshots on an emulator.
- [stop-ends-at-once] **Stop ends a recording at once**, even while the sensor has not answered a
  stream's setup.
- [stop-remembered-first] **A Stop is remembered before the recording's ending starts** (decision
  `0139`). Should the app's process end while a Stop is ending the recording, the recording is taken as
  stopped by the user: never resumed by itself and never offered. A recording whose Stop could not write
  its end, as on a full device, is still offered.

  Verified: in tests on an emulator; not yet on the test phone.
- [stop-said-on-main] **Stop says so on Main**: once the recording stopped with Stop on the monitor is
  listed, Main says "Recording stopped · 2h15m08s", its length as every length is written and heard in
  words, with Open, which opens it as a tap on its row does. It is not said of a recording in which
  nothing was recorded, which goes to the bin (`nothing-recorded-to-bin`).

  Verified: in tests and screenshots on an emulator; not yet on the test phone.
- [stopped-left-out-until-read] **Right after Stop, Main leaves the recording just stopped out of its
  list until it has been read again**, rather than showing it for a moment as stopped with no record of
  how.
- [nothing-recorded-to-bin] **A recording in which nothing was recorded goes to the bin when it stops**:
  one whose segments hold no ECG, accelerometer or heart-rate frame, such as one whose sensor never
  connected, however it stopped. Main says so, with Restore. It is never offered for resuming, even on
  its way to the bin.

## The sensor and the picker

- [polar-h10] **The app records from a Polar H10**, chosen in the picker from a scan of the sensors in
  range.
- [sensor-named-by-icon] **The sensor is named by its icon and its id**: a dot sending waves out to the
  right, followed by "A1B2C3D4". So it is on New recording, the running recording's card, each row's
  details, the offer to resume, the picker's card, and the monitor's top bar and its sensor battery. The
  picker's rows add its model small after the icon, "⦿ H10 A1B2C3D4", and a recording's page gives the
  whole name, "Polar H10 A1B2C3D4", once. A screen reader hears the whole name wherever the icon stands.

  Verified: on the test phone; the picker's rows with the icon not yet seen anywhere.
- [picker-layout] **The picker, "Choose a sensor", is laid out as Main is.**
  - Asking for Bluetooth, it is one card in the middle of the screen: what is asked and why, Allow
    across it, and Open app settings under it, centred.
  - Scanning, a card at the top holds the scan: a spinner with "Scanning…" where its main action goes,
    then Scan again there; how to wake a sensor, "Put the strap on with its electrodes moistened: an H10
    wakes when it touches skin."; and, where New recording has a sensor to start with, the one chosen or
    else the newest recording's, "New recording uses ⦿ A1B2C3D4", heard with the sensor's whole name.
  - Under the card, "Sensors in range" heads a row for each sensor heard, with its signal in dBm, and
    with none a quiet "No H10 found" stands in the middle of the space left.

  Verified: on the test phone, 2026-12-01, the Bluetooth card in a copy of the app never opened before
  and a scan finding the sensor; the card's sensor in tests and screenshots on an emulator.
- [picker-heard-only] **The picker lists only the sensors a scan hears** (decision `0051`): a sensor
  counts as heard from the second report of one of its addresses in a scan, so a paired H10 asleep,
  which Polar's search reports at -100 dBm, is not listed and "No H10 found" can show.

  Verified: on the test phone, 2026-12-01: "No H10 found" with the sensor asleep, and the H10 listed
  with the strap on.
- [picker-follows-bluetooth] **The picker goes on by itself once Bluetooth is allowed in Settings, and
  keeps its scan as the device is turned.** With the device's Bluetooth off, it says so, "Bluetooth is
  off", with Turn on Bluetooth, in place of its scan, and scans once it is on (decision `0061`).

  Verified: on an API 37 emulator, 2026-12-05, and on the test phone, 2026-12-08, but for Bluetooth off,
  seen on the emulator only.
- [cards-scroll] **The cards that ask for Bluetooth, and Main with nothing listed, scroll when taller
  than the screen**, as with a first run's warnings in landscape or at a large text size, so what they
  ask for stays reachable; where they fit, the card stands in the middle of the screen.

## Capture

- [raw-file] **Everything the sensor sends is written to an append-only raw file as it arrives**, one
  file per segment (`docs/raw-format.md`). The monitor, the notification, Main's card and the beep all
  read that file, so what is shown is exactly what is stored (`AGENTS.md`, "Live is a reader tailing the
  raw file"). The files are kept. There is no export (`docs/ideas.md`).
- [capture-streams] **A recording asks the sensor for ECG, the accelerometer and heart rate**: ECG at
  the rate and resolution the sensor offers, the accelerometer at 200 Hz and a range of 8 G, the highest
  the H10 offers, and heart rate with its RR intervals.
- [foreground-service] **The connection stays up while the app is in the background**, in a foreground
  service, until the user stops the recording. Swiping the app away from recent apps does not stop it.

  Verified: on the test phone, 2026-12-01: a recording of 7h01m with the phone unplugged, still and its
  screen off, battery optimisation at its default and Doze at its deepest state for about 3h20m of it
  (`docs/observations/what-each-version-0.1-to-0.14-was-seen-doing.md`).
- [keeps-trying-to-connect] **A recording keeps trying to connect for as long as it runs** (decision
  `0057`), so a sensor that takes long to appear, or a reconnection that fails at the edge of reach,
  never ends it.

  Verified: against the SDK's own connection handling; not yet on a phone that gives an attempt 30 s.
- [missing-stream-reconnects] **A stream that goes missing while the sensor is connected is got back by
  connecting the sensor again** (decisions `0057`, `0080`, `0098`). A stream that the SDK finds
  unavailable, that fails or ends, or that stays silent for 20 s while another delivers, is written as
  failed. After a pause the sensor is disconnected, before any stream is ended, and connected again,
  which starts every stream; a stream is never started twice on one connection. The pause is 5, 10, 20
  and 40 s, then a minute each time, and 5 s again for a stream that goes missing a minute or more into
  a connection. A silent stream that delivers again during the pause keeps the connection. The missing
  stream and the disconnection that follows are one dropout.

  Verified: against the SDK's own connection handling and with the fake sensor; no stream has failed or
  fallen silent alone on the test phone.
- [stream-silence-recorded] **A stream that falls silent while the sensor stays connected is recorded**
  (decision `0028`): one that delivers nothing for 10 s gets a `stream_silent` record as soon as that runs
  out, and a `stream_heard` record just before its next frame. Silent for 20 s while another stream
  delivers, it is written as failed and the sensor connected again (`missing-stream-reconnects`); until
  then a silence is not a dropout (`silence-is-not-a-dropout`).

  Verified: with the fake sensor on an emulator only.
- [start-right-after-another] **A recording started right after another gets its ECG and motion at
  once.**

  Verified: on the test phone, 2026-12-08, a recording started 10 s after another.
- [frames-before-disconnection-kept] **Frames that arrived just before a disconnection are kept**,
  written before the disconnection, so its dropout starts after them.

  Verified: in a unit test; not yet with the sensor.
- [stream-error-timed] **A stream's failure is timed when the sensor's software reports it**
  (`docs/raw-format.md`, "Notes for a reader"), not when it comes to be written after the frames before
  it.

  Verified: in a unit test.
- [header-zone-and-build] **Each segment's raw file names the device's time zone and the build that
  wrote it** (raw schema 3.0, decisions `0079`, `0103`, `0104`): the id of the zone the device was in
  when the segment started, such as `Asia/Bangkok`, and the commit the app was built from, with whether
  the tree it was built from had changes not committed; a build made outside a git checkout names no
  commit. Every time in the file stays UTC, the screens show times in the device's current zone, and a
  change of zone during a segment is not recorded.

  Verified: in tests on the JVM and on an API 37 emulator with the fake sensor; not yet on the test
  phone.
- [capture-off-main-thread] **The capture service follows a recording and ends a segment off the main
  thread** (decision `0119`), the thread it shares with the screens. While a screen holds the main thread
  up, Main's card, the beep and the notification go on following the recording. When the operating
  system destroys the service mid-segment, the screens wait for the segment's ending half a second at
  most. A start that comes while that ending is under way waits for it; destroyed meanwhile, it has no
  segment to end and does not wait. If the operating system destroys the service again before the
  waiting start begins, Main says "The last recording stopped: the operating system stopped the app's
  service before it could start. Start again."

  Verified: on an API 37 emulator with one core and about 2 GB, under CPU and storage load, with the
  fake sensor, where a destroyed start had held the screens for 501 ms before it stopped waiting; not
  yet on the test phone.
- [end-always-published] **A recording's end is always published when its service stops**, even after
  an unexpected failure once the recording had ended, such as a notice the operating system would not
  take, so the app never shows a recording as running after its service has stopped. The app finds the
  recording a segment belongs to from the segment's own file and the headers beside it.

  Verified: in tests.

## Dropouts and interruptions

Time not recorded is a gap of one of two kinds: a dropout, while capturing, or an interruption, between
two segments. Nothing is ever stitched across a gap (`AGENTS.md`).

- [dropouts-found-from-file] **A dropout is never written; one part of the app finds every dropout from
  a segment's events and frames** (raw schema 4.0, decision `0127`; `docs/raw-format.md` gives the
  rules), in recordings of every schema, passing over the dropout records older schemas hold. A dropout
  is the connection lost, a stream failed, frames the sensor lost while connected
  (`frames-lost-are-a-dropout`), or a long wait for a stream's first frame
  (`first-frame-wait-is-a-dropout`). Streams that go out together count once; a dropout counts from
  when it begins, so one still going on is included; every segment of a resumed recording counts.
  Interruptions are not dropouts.

  Verified: in tests on the JVM, over every reference recording, and on an emulator with the fake
  sensor; not yet on the test phone.
- [frames-lost-are-a-dropout] **Frames the sensor lost while it stayed connected are a dropout**
  (decision `0126`). The ECG and accelerometer streams sometimes lose whole frames while connected, with
  nothing in the file to say so; the app finds each hole from the frame after it, whose samples the SDK
  spread back over it. Holes in either stream within 2 s of one another, or whose frames after them
  came within 2 s of each other, are one dropout, from the first hole's start to the last one's end. No
  dropout's time is counted twice where it meets the one before. The monitor draws the frame after a
  hole as its samples were taken, contiguous up to its own timestamp, and the hole as a break.

  Verified: in tests on the JVM, on part of a real recording, and counted over every recording kept,
  which found ten such dropouts in three recordings (decision `0126`); not yet on the test phone.
- [first-frame-wait-is-a-dropout] **The wait for a stream's first frame in a segment, after New
  recording or a resume, is a dropout of that stream from the segment's start once it has lasted a
  minute** (decision `0078`): counted then, though nothing may have been written since, and shown as any
  dropout is. A shorter wait counts for nothing. Streams waited for together are one dropout, as streams
  lost together are, so a sensor asleep for two minutes after the start is one dropout of two minutes,
  and ECG that never comes while heart rate does is one dropout of ECG, to the segment's end.
- [silence-is-not-a-dropout] **A silence that ends by itself, before its stream is written as failed, is
  not counted as not recorded, nor drawn on the timeline**, since it can end with every sample arriving
  late; a minute of it is still said, since the notice goes by frames (`missing-stream-notice`).
- [interruption] **An interruption is the time between a segment and the one that continues it**: from
  the earlier segment's last line to the resumed segment's start, so a resume's wait for its first
  frames counts as a start's does (`first-frame-wait-is-a-dropout`).
- [what-a-recording-lost] **A recording says what it lost, in amber**, on Main's rows, the running
  recording's card, the bin and its page (decision `0064`):
  - its interruptions and their time, "interrupted 31 times, 2m46s not recorded";
  - its dropouts and their time, "dropped out 2 times, 4h00m not recorded", each running from the last
    frame before it to the first after it, streams out together counted once;
  - a beginning not on the device, for a recording whose first segment continues one that is not;
  - nothing recorded (`nothing-recorded-marked`).

  Each file is read once in the background to count its dropouts, and the count is kept, made again
  only for a file that has grown or when the rules for finding dropouts change. Until a file is counted,
  a row says nothing of its dropouts and the page says "Being counted". A file that cannot be read,
  including an earlier segment of the running recording, makes them "dropouts not known".

  Verified: on the test phone, 2026-12-08, Bluetooth turned off during a recording counted as one
  dropout and its time said on Main's row.

## Recovery: resuming, the watchdog and stops said

When the operating system stops the app, nothing of it runs, so a segment cannot end itself properly;
it is noted and the recording resumed or offered afterwards instead (decision `0013`).

- [ending-note] **A segment that has no `end` record is noted afterwards**, in a separate ending note
  beside its file, which is never reopened: why it ended, from the operating system's record of why the
  app's process died, and the last moment the file received.
- [unwritten-end-kept-beside] **Why the app ended a recording it could not write the end of is kept
  beside the recording** (decision `0140`). Where a failed write or the operating system's stopping the
  service ended a recording and the device was too full for its end, the app writes why in a file beside
  the recording's raw file, schema 4.1 (`docs/raw-format.md`), which goes with it to the bin and to
  another device. The app's settings hold it only while even that file cannot be written, and the app
  moves it, and any an earlier version kept there, beside its recording when it next lists them.

  Verified: in unit tests and in a test on an emulator with the fake sensor.
- [stop-named] **A stop is named as Android names it**, by how the process that was capturing ended
  (`ApplicationExitInfo`), never by the newest of the app's exits, which after an update can be a start
  the update cut short. Force stop and removing the app from recent apps are one stop, "force-stopped or
  removed from recent apps"; on a device with several users, the one the app ran as being stopped is
  "the device user it ran as was stopped"; a change of the app's state, which One UI's deep sleep gives,
  is "put to sleep or disabled"; and a stop that left no record, or one Android gives no reason the app
  can name for, is "cause unknown". Before Android 14 an update gives the same reason as Force stop, so
  there an update is offered rather than resumed.

  Verified: on an API 37 emulator, a stop named "force-stopped or removed from recent apps"; on the test
  phone, 2026-12-01, a deep-sleep stop named so in its notice, the offer and its row.
- [resumes-by-itself] **A recording resumes by itself when nobody chose the stop**, in a new segment
  (`resumed-in-new-segment`), and "Recording resumed" is said once it has started:
  - after the operating system stops the app to free memory, for going over Android 17's memory limit,
    or for breaking one of its resource rules;
  - after the app is updated, within an hour of the update's stop (`update-resumes-within-an-hour`);
  - after a restart of the device or of only Android's system process, once the device is unlocked
    (`restart-resumes`);
  - after a crash or an ANR, once (`crash-resumes-once`).

  Where the operating system refuses the restart, as battery optimisation may make it, the app offers to
  resume instead. The watchdog resumes only where the app runs unrestricted and has Bluetooth
  (`watchdog`).

  Verified: on the test phone, a recording resumed after the operating system stopped the app; a stop
  over Android 17's memory limit not yet produced on a device.
- [offer-to-resume] **The app offers to resume a recording whose stop someone chose, or that it should
  not resume by itself**: after Force stop or removing the app from recent apps, the device user it ran
  as being stopped, a permission changed, deep sleep, a crash straight after a crash, an update over an
  hour before, a stop of unknown cause, an error, or the operating system's stopping the app's service,
  as One UI's Restricted battery setting does. The offer shows on Main, above the list, when the app is
  next opened: "The last recording stopped", the sensor, when and why, and "Resume it with the same
  sensor? What it recorded is kept, and the time between is shown as a gap.", with Resume and Dismiss.
  Such a recording never resumes by itself, and the offer puts an error or a stopped service down to
  neither battery optimisation nor the cause being unknown. Moving the recording to the bin withdraws
  the offer.

  Verified: on the test phone, 2026-12-08, a recording whose service the operating system stopped
  offered on Main; withdrawing an offer by moving its recording to the bin in unit tests only.
- [resumed-in-new-segment] **A resumed recording goes on in a new segment**, a new file whose header
  names the segment it continues, connecting to the same sensor without a scan. The time between the two
  segments is an interruption (`interruption`), never stitched across.
- [resumed-said] **A recording resumed is said to be "Recording resumed"**: on Main, by Resume in the
  offer or in a notice, or by the app itself after an update, where New recording says "Recording
  started"; and in a notice for one the app resumed by itself while not on screen, which says why and
  when the recording stopped and that it resumed (decision `0074`).

  Verified: on the test phone, 2026-12-08, after a restart; Main's words in tests and screenshots on an
  emulator.
- [update-resumes-within-an-hour] **After an update, only a recording the update has just stopped
  resumes by itself, within an hour of the stop** (decision `0058`); any other is offered. The app
  resumes it even when it is not told it was updated: the app, once opened, resumes a recording an
  update stopped within that hour.

  Verified: on the test phone, 2026-12-01 and 2026-12-08, an install over a recording resumed by itself;
  an update sometimes leaves a recording stopped with the app not in front (`docs/backlog.md`, "Find why
  an update sometimes leaves a recording stopped with the app not in front";
  `docs/observations/updates-during-a-recording.md`).
- [restart-resumes] **A restart of the device, or of only Android's system process, resumes a recording
  it stopped once the device is unlocked** (decisions `0044`, `0058`). Such a restart ends every app and
  cancels every alarm. The app tells start-ups apart by Android's count of them, not by the device's
  uptime, which a restart of only the system process leaves running on. A recording whose stop left no
  record of the process's exit, and that was still capturing within 10 minutes of the start-up, is
  resumed, however long it had waited for its sensor; any other stop found then is said once. A
  recording of which the app cannot tell whether it stopped is said once, with no Resume: "Recording may
  have stopped", "Whether the last recording stopped cannot be told. Open the app to see.". The boot
  broadcast that follows a force-stop is left to the offer.

  Verified: on the test phone, 2026-12-01 and 2026-12-08, a recording a restart stopped resumed once the
  phone was unlocked; a restart of only the system process on an API 37 emulator only.
- [capturing-noted-each-minute] **The app notes every minute that it is still capturing**, beside what
  it remembers of the recording rather than in the raw file, so the notice and the offer can say when a
  recording stopped that a restart ended, however long it had waited for its sensor.
- [crash-resumes-once] **A crash or an ANR resumes the recording by itself, once** (decision `0139`). The
  capture service shares the app's process with the screens, so a crash of any of them, or an ANR closed
  through Android's dialog, ends the recording. The operating system's starting the service again,
  seconds later, or the watchdog, resumes it as after a stop to free memory. A crash straight after
  another, of the segment that resumed after a crash, is offered, so a crash that comes back at each
  start does not loop all night; a later crash, after a segment that ended any other way, resumes again.
  After a restart of the device, after an update and on Main, crashes are said and offered.

  Verified: in tests on an emulator; not yet on the test phone.
- [resume-waits-for-space] **A recording is resumed only with room to record** (decision `0081`). A
  recording that a failed write or sync ended is offered and never resumed by itself, since a full
  device would fill again at once.
  - Its row, the bin and its page say "Stopped unexpectedly (an error)", as the offer and the notice do,
    from its end record or, where the device was too full for that, from what the app kept beside it
    (`unwritten-end-kept-beside`).
  - While the device holds less than about an hour of recording, as Main's warning says "less than 1h",
    any offer to resume says "This device is too full to resume it. Free up space first." and its Resume
    is unavailable, saying so when tapped. A notice's Resume then opens Main and leaves the notice.
  - Where the device is too full even to note how the recording ended, Main's card that the last
    recording could not be checked says "This device is too full. Free up space, and the app can offer
    to resume it.", and Main looks again on coming back from freeing it.
  - Main looks at the space again each time it comes back to the front, and a tap on Resume looks again
    before it resumes (decision `0099`).

  Verified: in tests on the JVM and with the fake sensor on an API 37 emulator, every write of the raw
  file made to fail; a write was never made to fail during a real recording.
- [bluetooth-taken-away] **Taking Bluetooth away during a recording ends it**: the operating system stops
  the app, and the offer to resume says "the operating system stopped the app when one of its permissions
  changed", and does not blame battery optimisation. The capture service, when the operating system
  creates it again, does not start without Bluetooth: Main says "The last recording stopped: the app has
  no Bluetooth access. Allow it, then start again.", and a notice says the recording stopped, or, for a
  resume a notice asked for, that it could not be resumed.

  Verified: on the test phone, 2026-12-01, twice, the stop named and no crash; the service declining to
  start not yet reached on a device.
- [watchdog] **A recording that stops is said, even with nothing of the app running** (decisions `0044`,
  `0045`). While a recording runs, a watchdog alarm is kept 5 minutes ahead, and goes off only once the
  app has gone: exact where the app runs unrestricted, otherwise inexact and later. A stop the app
  resumes by itself (`resumes-by-itself`), the first crash included, it resumes there, where the app
  runs unrestricted and has Bluetooth. Any other stop but Stop it says as "Recording stopped", why and
  when, with Resume for that recording; a resume that could not start it says as "It could not be
  resumed. Open the app to resume it." (`resume-that-cannot-start`); and a stop it cannot tell happened
  as "Recording may have stopped". An end the app sees itself, other than Stop, is said at once. A
  force-stop cancels the alarm and is offered when the app is next opened. A restart of the device
  cancels every alarm (`restart-resumes`).

  Verified: on the test phone, 2026-12-01, a stop said with nothing of the app running, after Bluetooth
  was revoked and after deep sleep, the inexact alarm 4 to about 9 minutes after the stop.
- [stop-said-once] **Each stop is said once.** The operating system starting the app's service again,
  as it does seconds after a crash, finds a stop and says it at once, with Resume; the watchdog, minutes
  later, could find the same stop: whichever finds it first says it, and the other says nothing of it.
  When the service started again resumes a stop the watchdog has said, "Recording resumed" is said. A
  stop said as the app ended the recording itself, after an error or with its service stopped, is not
  said again by a start that finds the service gone; and a stop remembered from before a restart is not
  said again by the broadcast that comes as the app is opened after a force-stop, once the app has found
  it, since the offer says it then.

  Verified: in tests on the JVM and on an API 37 emulator.
- [resume-that-cannot-start] **A resume that could not start is said as not resumed**: "Recording
  stopped", "It could not be resumed. Open the app to resume it.", with Resume. This covers a resume
  that cannot make its file or that the capture service refuses, and a process killed while a recording
  starts or resumes, before its file holds its first line, which leaves the recording as it was before
  (decision `0111`). Where that was a resume of a stop the app resumes by itself, the capture service the
  operating system creates again or the watchdog resumes it again wherever the app may start, a crash
  apart (`crash-resumes-once`), and says it could not be resumed only otherwise; a restart that cut the
  resume short is said by the broadcast after it.

  Verified: in tests on an API 37 emulator.
- [notice-resume-resumes] **Resume in a notice resumes the recording.** The tap is let go once it has
  been acted on, so an activity created again meanwhile, as when the device is turned, acts on it
  instead. A tap the app is closed on before acting, as by Back on Main, which closes the app the notice
  opened (`back-from-main`), goes with it, and so does one taken by a screen the operating system then
  took down and put back, once the screen put back is closed.

  Verified: in tests on an API 37 emulator with the fake sensor; not yet on the test phone.
- [stop-while-os-stop-ends] **A Stop asked while the operating system's stop of a recording is still
  ending never ends a recording resumed after it**: the Stop stops the service only if nothing has been
  asked of it since.

  Verified: in a test on an API 37 emulator with the fake sensor; not yet on the test phone.

## Notifications

The recording's own notification shows while a recording runs; the app's notices say what needs
attention, heard. Both read the raw file as the monitor does (`raw-file`).

- [recording-notification] **While a recording runs, its notification shows it**, in two lines:
  - first, the heart rate, the last RR interval and the connection: "72 bpm · RR 833 ms · Connected";
  - second, space running out (`space-warning`), a stream missing, "No ECG since 18:55"
    (`missing-stream-notice`), how long the recording has run, the dropouts, the sensor's battery and
    skin contact: "2h15m08s · Dropouts 2 · Battery 90% · Contact OK".

  How long it has run counts from the start of the recording's first segment, as Main's card does,
  written by the app rather than the platform's chronometer. While the heart rate is current, the
  notification's status-bar icon is a heart with the heart rate in it. It asks to be shown as a Live
  Update, with the heart rate, "HR 72", as the status-bar chip where the device draws one. Where the raw
  file cannot be read, the second line says "Cannot read the recording" in place of its readings, and
  the icon has no number. It has Stop, which opens the app and asks first (`stop-asks`), and Mute beep
  or Unmute beep (`notification-mute-beep`).

  Verified: on the test phone; the Live Update promoted on an API 37 emulator.
- [notification-screen-off] **While the device's screen is off, the notification leaves out what changes
  at every beat**: the heart rate is a dash, "— bpm", the RR interval is left out and the icon has no
  number, since following them would mean posting the notification at every beat for nobody; how long
  the recording has run is in whole minutes, "2h15m", and absent in its first minute, so the
  notification is posted at most once a minute then. With the screen on it is to the second, its zeros
  at the end kept, "2h15m00s", as on Main's card.

  Verified: in tests on an API 37 emulator.
- [notification-no-contact] **While the sensor reports no skin contact, the notification shows "— bpm",
  leaves the RR interval out and says "Contact OFF"**, with no heart rate in its icon or chip
  (`no-contact-no-heart-rate`).
- [notification-waiting] **While a recording waits for its sensor, the notification says what Main's card
  and the monitor say**: "Waiting for the sensor" over "Put the strap on, electrodes moistened", and with
  the device's Bluetooth off over "Bluetooth is off on this device, turn it on" (`waiting-for-sensor`).
  How long it has run is not said then.

  Verified: on the test phone, 2026-12-08, Bluetooth off said in the notification; the current words in
  tests and screenshots on an emulator.
- [notification-lock-screen] **The notification shows everything on the lock screen, unless "Hide heart
  rate on the lock screen" is on** in the cog menu (off by default). Then, while the device is locked or
  its screen is off, it says only that a recording is running and for how long, "Recording for
  2h15m08s" with the screen on and "Recording for 2h15m" with it off, or that it waits for its sensor,
  and shows everything again once unlocked.

  Verified: not yet on a device.
- [notification-channel] **The notification never sounds, vibrates or pops up, yet keeps its status-bar
  icon and its place on the lock screen where silent notifications are hidden** (decision `0105`). Its
  channel, "Recording", is of default importance with no sound and no vibration, so the app's notices are
  still heard while it shows. On Android 16 before QPR2 it is drawn filled with a colour, which keeps
  Android 16 from grouping the notices with it and silencing them. It is posted again as soon as
  notifications or its channel are turned back on.

  Verified: on emulators, API 33 to 37, and on the test phone, 2026-12-09.
- [notification-groups] **Before Android 16 QPR2 each of the app's notifications is posted in a group of
  its own** (decision `0131`), so that the status bar keeps the heart beside the notices' icons while a
  notice shows, and a notice posted while another shows is heard.

  Verified: on emulators, API 33 to 37, 2026-12-10.
- [notification-mute-beep] **The notification has Mute beep or Unmute beep beside Stop** (decision
  `0097`): Mute beep while the beep is on and Unmute beep while it is off, each setting the beep as the
  monitor's speaker does, at once and without opening the app; unmuting a volume left below a tenth brings
  it back to full. The label follows within a moment of the beep being set, from the notification or the
  monitor, and the notification is posted again without a sound. Unmuted from the notification with the
  beep not set to go on in the background, the beep is heard only once a monitor or the viewer is on
  screen.

  Verified: in tests on the JVM and on an API 37 emulator; not yet on the test phone.
- [notification-actions-own] **Only the app's own notifications can ask to stop a recording or resume
  one**: their Stop and Resume open the app through a name of it that other apps cannot open (decision
  `0144`), and the app takes neither from an intent to the name the launcher opens it by.

  Verified: in tests on an emulator; not yet on the test phone.
- [notification-keeps-going] **The recording's notification and its notices that nothing is received go
  on after a failure.** Each is kept up by a loop that looks once a second; a failed look, such as a
  notification the operating system would not take, is logged, the first only, and the next goes on a
  second later.

  Verified: in a unit test; not yet on the test phone.
- [notices-channel] **The app's notices pop up, with a sound of their own** (decision `0123`). Every
  notice but the recording's own notification (that a recording stopped, could not be resumed or was
  resumed, that nothing is received, that the sensor reports no skin contact, or that streams are
  missing) is on a channel of high importance named "Recording stopped", with a short chime of the app's
  own. While the screen is on, locked or not, a notice pops up at the top of it as well as sounding; with
  the screen off it sounds and waits on the lock screen without lighting the screen. Do Not Disturb holds
  back its sound and its pop-up. The chime and the pop-up are the channel's defaults, which the user can
  change in the system's settings. For a while after the device starts, Android 17 holds back the sound
  and the pop-up of a notice. A notice posted while notifications are off is only logged.

  Verified: on emulators, API 33 to 37, 2026-12-09 and 2026-12-10, and on the test phone, 2026-12-10.
- [nothing-received-notice] **A recording that has received nothing for a minute says so, heard**
  (decisions `0052`, `0071`, `0095`): once nothing has been received for a minute since the recording
  started or resumed, or since its last frame. The notice, "Nothing recorded since 18:55", says whether
  the sensor is connected and what to do: "The sensor is not connected. Put the strap on, or stop the
  recording.", "The sensor is connected but sends nothing. Put the strap on, or stop the recording.", or,
  with the device's Bluetooth off, "Bluetooth is off on this device. Turn it on, or stop the recording."
  It is the same minute for every recording, not a setting, and the recording is never stopped by it.
  Nothing received counts as every stream missing, so a first frame of one stream rewords it silently to
  those still missing (`missing-stream-notice`); it goes once no stream has been missing for a minute and
  contact holds, or the recording ends.

  Verified: on an emulator with a fake sensor, 2026-12-05, and on the test phone, 2026-12-08, with the
  notice after a minute and gone once frames came.
- [no-contact-notice] **A minute without skin contact is said, heard** (decision `0072`): "No skin contact
  since 18:17", "The sensor reports no skin contact. Put the strap on, electrodes moistened, or stop the
  recording." An H10 off the skin goes on sending, so a minute with nothing received would never come. It
  goes once contact returns, or the recording ends.

  Verified: on the test phone, 2026-12-08, said after a minute.
- [missing-stream-notice] **A minute without any one stream, ECG, motion or heart rate, is said, heard,
  naming it** (decisions `0078`, `0095`), counted from its last frame or the segment's start: "No ECG
  since 18:55", "Still recording motion and heart rate. Check the sensor, or stop the recording." With
  all three missing, it is the notice that nothing is received. One notice is said at a time, of
  nothing received, no skin contact or streams missing, the one whose cause began first, and it is said
  again in other words as the streams missing change, no contact counting as none:
  - a stream gone as well is heard, "No ECG or heart rate since 18:57" where it said "No ECG since
    18:55", or that a stream is missing where it said no skin contact, and a notice the user swiped away
    comes back for it;
  - a stream back is said silently, and only while the notice still shows: "No ECG since 18:55" where it
    named heart rate too;
  - whether the sensor is connected, and whether Bluetooth is on, keep the words the notice was posted
    with.

  Verified: in tests on the JVM and on an API 37 emulator.
- [notification-stream-missing-line] **While a stream is missing, the monitor at live says it across its
  chart, Main's card on its line of what the recording lost, and the notification on its second line
  before its readings**, each in the notice's words, "No ECG since 18:55", or "Nothing recorded since
  18:55" for all three; not while they say that the recording waits for its sensor or that Bluetooth is
  off. With "Hide heart rate on the lock screen" on, the locked notification leaves it out, as it does
  the space running out. The monitor in the past and the viewer show a missing stream by the dropout count
  and the timeline only.

## Main: the recordings and the running recording

- [opens-as-left] **The app comes back as it was left** (decision `0039`). Opening it, however it is
  opened, shows the screen it was left on, or Main, the list of recordings, when the operating system had
  let that go. Back from the monitor goes to Main, never to the page the monitor was opened over; the
  notification's Stop still asks on the monitor.

  Verified: on the test phone, 2026-12-01, during a recording, the app reopened from the launcher on the
  monitor or on Main as it was left; reopened on Main after the operating system had let the monitor's
  screen go not yet seen on a device.
- [back-from-main] **From Main, Back moves the app to the back only where the home screen opened it**, by
  its icon, and was the last to bring it to the front, by the icon or Recents (decision `0121`).
  Otherwise, as when a notice opened it or brought it back, Back closes the screen, which the next
  opening builds afresh, a recording running on. That is the operating system's own Back from Android 14
  on, kept so that the gesture still shows the home screen. Main comes back where it was scrolled to.

  Verified: on emulators, API 36 and 37, and on the test phone, 2026-12-09.
- [main-top-bar] **Main is titled "Jabjotjai"**, with the version running above "by benwrk", small and in
  grey, beside it where they fit whole (decision `0038`). Its top bar holds the bin (`bin-icon`) and a
  cog that opens Settings (`settings-page`). In a window too narrow for the name beside them, as one
  229 dp wide, the name is drawn smaller, just enough to fit whole.
- [main-list] **Main lists every recording as one row, newest first, under the day it started**, under
  the running recording's card or the start, headed "Past recordings". Each recording is a row of its
  own, however short. The day headings read "Today", "Yesterday" or the day, "Tue, 08/12/2026"
  (`dates`), and are looked at again whenever the app comes back and as each day starts while Main
  shows.
- [main-row] **A row says when the recording ran, how long, and its details a line each** (decision
  `0022`):
  - its start and its last moment, in the device's 12- or 24-hour format, then its length, from its
    first segment's start to its last segment's last line: "17:44–17:46 1m50s". One that ends on a
    later day than it started, counted in the device's time zone as Main's days are, has a small raised
    "+1", or however many days later, after the end, as a flight's arrival does: "23:50–01:10⁺¹". A
    screen reader hears "23:50 to 01:10 the next day", or so many days later;
  - its sensor and its size, "⦿ A1B2C3D4 · 249 kB";
  - how it ended, only where it did not end by Stop, as a recording usually does, in amber: "Stopped
    unexpectedly (an update)", the reason in brackets, from the operating system's record or the app's
    own (`stop-named`), or "(its note cannot be read)";
  - what it lost, in amber (`what-a-recording-lost`).

  Where its times, date or length do not fit whole beside the ⋮ menu, the menu goes under them.

  Verified: on the test phone, 2026-12-01: a row's details a line each, an end other than Stop in amber
  on a line of its own.
- [main-row-tap] **A tap on a recording opens it in the monitor** (`playback`), so watching one takes one
  step; where two panes show, it also puts its page beside the list (`two-panes`). A ⋮ menu at the end of
  its row holds Details, which opens its page, and Move to bin. A recording in which nothing was recorded
  opens its page instead, as there is nothing to watch. Holding a recording starts selecting
  (`selecting`), with Move to bin for those selected.

  Verified: on the test phone, 2026-12-01.
- [nothing-recorded-marked] **A recording in which nothing was recorded is marked "nothing recorded"**, in
  amber, on its line of what it lost, and its page says why it cannot be opened in the monitor. One that
  cannot be read to tell is not marked.
- [main-unreadable] **Recorded data that cannot be read is said under the list**: "Some recorded data
  cannot be read", a row that opens with a tap to name the files it is in (`expand-icon`). Files are
  named nowhere else on Main. A recordings folder that cannot be listed is said so too, never as no
  recordings.

  Verified: in unit tests only.
- [main-fast-scroller] **Main's list has a fast scroller**, as a phone's gallery does. While the list
  moves, and for a second and a half after, a thumb shows at its right edge, as far down as the list is
  through its recordings. Dragging it moves the list to the same place, and a bubble beside it names the
  day reached as its heading does: "Today", "Yesterday", or "Sat, 28/11/2026". Only the thumb takes
  touches, and only while it shows, so each row's buttons at the same edge stay reachable. A list that
  fits on the screen has none. A screen reader scrolls the list itself.
- [main-empty] **With nothing to list, the start stands in the middle of Main**, and in the middle of the
  space under it a subtle "No recordings yet", or "No recordings" when every one is in the bin. Taller
  than the screen, as with a first run's warnings in landscape or at a large text size, it scrolls
  (`cards-scroll`).

  Verified: on the test phone, 2026-12-01, in a copy of the app never opened before.
- [main-snackbars] **Main says what was just done, in a snackbar**: "Recording started" or "Recording
  resumed" (`start-stays-on-main`, `resumed-said`); "Recording stopped · 2h15m08s", with Open
  (`stop-said-on-main`); "Recording moved to the bin", or "3 recordings moved to the bin", with Undo;
  "Nothing was recorded, so the recording went to the bin.", with Restore (`nothing-recorded-to-bin`);
  and "That could not be done:" with why, where a move, a restore or a permanent delete failed. A screen
  reader hears a length in it in words.

### The running recording's card

- [running-card] **While a recording runs, Main shows it live on a card**, where the start was, laid out
  as a list row and read from the top down:
  - its start time after a red live mark that flashes, as the monitor's live mark stands, then how long
    it has run, counting up with its zeros at the end kept, "2h15m00s", and a chevron at the top right
    for the monitor a tap on the card opens;
  - its sensor and size on one line, and what it lost, in amber, on a line of its own under it, so the
    card changes height only when the recording first loses something; space running out under 1 GB,
    and a stream missing (`notification-stream-missing-line`), are said there too;
  - a strip of the last four seconds of its ECG, from edge to edge;
  - the sensor's readings, with the monitor's icons: the connection, its icon green while connected; the
    dropout count, beside a trace broken by a gap; the sensor's battery; and skin contact; with, at the
    end of their row, the heart rate, its number alone, and the monitor's heart that lights at each beat.
    They wrap onto another line where the card is too narrow for them.

  A value that changes keeps the room of its widest, so nothing beside it moves. A tap anywhere opens the
  monitor. It is for a glance: a heart rate gone stale is a dash, and the strip breaks where samples are
  missing and is left empty when frames stop, never drawn flat. It reads the raw file only while the app
  is on screen. While the sensor reports no skin contact, the heart rate is a dash, the heart does not
  light and the contact's icon reads OFF (`no-contact-no-heart-rate`). While the recording waits for its
  sensor, the readings give way to "Waiting for the sensor: put the strap on, electrodes moistened" in
  amber (`waiting-for-sensor`).

  Verified: on the test phone, 2026-12-01, with the strap on, through a recording interrupted six times
  by a force-stop and five installs, and the card's top-down order; the card's sensor and size on one
  line on an API 37 emulator; the strip's reading stopping in the background, the card once the
  recording has lost something, and a three-digit heart rate leaving it still, not yet seen on a device;
  the dropout count's icon in screenshots on an emulator.

### Main's warnings

Main says what may lose a recording, in panels above its list, whether a recording runs or not; the
restriction in the background comes first.

- [background-restriction-warning] **Main warns while battery settings restrict the app in the
  background** (decision `0047`), as One UI's Sleeping apps, Deep sleeping apps and a Restricted battery
  setting do. For as long as the operating system says the app is restricted, Main shows "Recordings
  stop when you leave the app", in amber, first among its warnings: what the restriction does, that
  running unrestricted or an Optimised battery setting lifts it, and Let it run unrestricted, the
  operating system's request (decision `0017`), with no Not now. Meanwhile the battery suggestion is not
  shown.

  Verified: on the test phone, 2026-12-01: the warning under Restricted and under deep sleep and none
  under Optimised, gone once the request was allowed, which took the app out of deep sleep too; each of
  the three settings ended a recording there (decision `0047`).
- [battery-suggestion] **Battery optimisation is suggested off once, and again after the app is stopped
  during a recording** (decisions `0040`, `0041`). While battery optimisation is on, Main shows "Battery
  optimisation is on", that the operating system may then end a night's recording early, and "Running
  unrestricted also lets the app resume, by itself, more of the recordings that stop unexpectedly.",
  with Let it run unrestricted, the operating system's request, and Not now, which goes under the request
  where both do not fit on one line.
  - It shows the first time Main opens.
  - It shows again, saying when, after the operating system stops the app during a recording, or the app
    is stopped for a cause unknown, whether or not the app resumed the recording by itself; but not for a
    restart of the device or of only its system process. A start-up is told by Android's count of them,
    which the app keeps for each segment as it starts and as its stop is noted, so a stop noticed before a
    later restart is still followed by the suggestion; a segment with no count kept is told by the
    device's uptime.
  - While an offer to resume shows, the panel does not; the offer says it instead for such a stop,
    "Battery optimisation is on for this app, which may have caused it.", with the request
    (`offer-to-resume`).
  - Nothing shows once the app runs unrestricted, or while the restriction in the background is said.

  Verified: on the test phone, 2026-12-01: the first-run suggestion, Not now, the suggestion again after
  the app was stopped and resumed the recording by itself, and the request opened from it; the request
  from the offer, and a restart of only the system process not blamed, on an emulator only.
- [space-warning] **The app warns before the device runs out of space**, a warning that stops nothing,
  with its thresholds wide because the device writes other things meanwhile. The space is what the app
  can still write, which stops short of a full disk (`StorageManager.getAllocatableBytes`).
  - With under 2 GB left and nothing recording, Main shows "Little space left": how much the device has
    free and about how long a recording that holds, at about 37 MB an hour, or "less than 1h of
    recording", its length heard in words; what emptying the bin would free; and Free up space, which
    opens the operating system's own screen for it.
  - During a recording, under 1 GB left is said in amber on the running recording's card and first in
    its notification, "850 MB left on this device", looked at once a minute.

  Verified: on an emulator, where the space the app could write was 866 MB while `df` showed 1.5 GB; not
  yet on the test phone.
- [notifications-panel] **Main asks for notifications as a neutral step, and warns once they are off**
  (decisions `0046`, `0142`). Until they have been answered (refused, or seen given, with no channel
  turned off), Main's panel is "Allow notifications", "They show a recording while it runs, and tell you
  if one stops.", with Allow, which shows the operating system's dialog. Once answered, for as long as
  they are refused or either channel is off, it is "Notifications are off", in amber, with what is lost
  and Turn on. Bluetooth is asked for apart, at a start (`start-asks-bluetooth`).

  Verified: on an API 37 emulator, notifications asked for on their own with the panel while they are
  off; the neutral step in tests and screenshots on an emulator; not yet on the test phone.
- [settings-not-opened] **Where the device has no settings screen a button asks for, the screen that
  asked says so**: "The settings for this could not be opened on this device.", on Main, for battery
  optimisation, notifications and freeing space, and in the picker, for the app's own page.

  Verified: in tests on an emulator; not yet on the test phone.
- [start-failed] **A start or resume that failed is said on Main, above its warnings**: "The last
  recording stopped:" and why, such as "the app has no Bluetooth access. Allow it, then start again."
- [last-recording-unchecked] **Where the app cannot tell whether the last recording ended properly, Main
  says so**: "The last recording could not be checked", why, and "What it recorded, as far as it was
  written, is kept." Where the device is too full even for that, it says to free up space
  (`resume-waits-for-space`), and Main looks again each time it comes back to the front.

## A recording's page

- [recording-page] **A recording's page gives its facts**, opened by Details in its row's menu, or by a tap
  on a recording in which nothing was recorded. It is named in Material's medium flexible top app bar,
  by the day and time the recording started, "Sat, 28/11/2026 22:11", on a row of its own under Back and
  the page's actions, on two lines at most. Its facts, each under a label: its last moment; its length;
  the sensor, by its whole name and its Bluetooth address; whether it was interrupted, "Never" or "2
  times, 1m05s not recorded"; whether it dropped out, "Never", "Being counted", "Not known:" with why, or
  "2 times, 4h not recorded"; how it ended, "Stopped" or as a row words it (`main-row`); and its size.
  What it lost is in amber, and a recording whose beginning is not on the device says "Its beginning is
  not on this device." Where a word, a length or an address in any fact does not fit whole beside its
  label, every fact's value goes under its label, across the panel. Sharing a recording and exporting it
  are not built (`docs/ideas.md`).

  Unsettled: an ending note that cannot be read is in amber on a row (`amber-for-faults`), but not on
  the page, neither in its facts nor among its files (`docs/backlog.md`, "Decide whether a recording's
  page shows an unreadable ending note in amber").

  Verified: on the test phone as first built, 2026-11-28 to 2026-11-30; as it is now, in tests and
  screenshots on an emulator only.
- [recording-page-actions] **A recording's page has Open in the monitor and Move to bin as icons on its
  top bar.** Each is greyed where it cannot be used, and says why when tapped: "Nothing was recorded, so
  there is nothing to view.", or "A recording cannot be moved to the bin while it runs. Stop it first."
- [recording-page-files] **A recording's files are listed only in a section that stays closed until
  opened**, "3 files", with Material's expand icon at its end: each file with its size and how it ended,
  and, where the first continues one not on the device, "Continues" that file, "which is not on this
  device".
- [recording-page-comes-back] **A recording's page brought back after the operating system ended the app
  shows the recording**, reading the list first, rather than saying "This recording is no longer on this
  device."

## The bin

- [bin-move] **A recording can be moved to the bin** (decisions `0020`, `0022`), from its row's ⋮ menu,
  from its page, or with others while selecting. The whole recording moves: every segment it was resumed
  into, with their ending notes and what the app kept beside them. Main says so, with Undo. The running
  recording cannot be moved, and moving one that is offered for resuming withdraws the offer.
- [bin-kept-30-days] **The bin keeps a recording for 30 days, then deletes it permanently**: when the app
  is opened 30 days or more after the recording went there. Until then it takes the device's space as
  before, as the bin says at its top: "Recordings moved to the bin are kept here for 30 days, then deleted
  permanently. They still take the device's space until then." A recording whose later segments follow
  its first into the bin, as after a Move to bin cut short and done again from Main, is kept 30 days from
  the later move.

  Verified: the purge, and 30 days counted from the later move, in unit tests only.
- [bin-icon] **Main opens the bin from its icon**, a bin on Main's top bar with how many recordings it
  holds as a badge, shown only while the bin holds any; a screen reader hears "Bin, 2 recordings". Where
  the bin cannot be read, the icon shows with an amber mark, heard as "Bin, could not be read", so its
  page, which says why, can be reached.

  Verified: on the test phone, 2026-12-01, hidden while the bin was empty; the amber mark in tests and
  screenshots on an emulator.
- [bin-page] **The bin lists what it holds as Main lists recordings**, each row with, in line with it,
  when it was moved there and how long it is kept: "Binned 01/12/2026 02:22 · kept until 31/12/2026
  02:22" (`dates`). At the end of each row are Restore and Delete permanently, in red, as icons; where its
  date, times or length do not fit whole beside them, they go under them. Empty the bin is an icon on its
  top bar, greyed, saying why when tapped, while the bin is empty or cannot be read. An empty bin says
  "The bin is empty."; one that cannot be read, "The bin could not be read:" and why; a recording in it of
  which nothing can be read, "Nothing in it can be read".

  Verified: on the test phone, 2026-12-01, the icons and a tooltip; the date's form in tests on an
  emulator.
- [bin-restore] **Restoring happens at once and can be undone**: one or several, saying "Recording
  restored" or "3 recordings restored", with Undo, which puts them back in the bin with the date each
  first went there, so its 30 days run on. Restoring a recording whose files in the bin cannot be listed
  fails and deletes nothing.

  Verified: on the test phone, 2026-12-01, Restore with Undo putting the recording back with its first
  date.
- [bin-asks-first] **Only what cannot be undone asks first: deleting permanently and emptying the bin.**
  "Delete permanently?" names one recording by when it started, with its date, and how long it is: "The
  recording from 28/11/2026 23:50, 7h01m long, will be removed from this device and cannot be
  restored.", its length heard in words; one that cannot be read is called so, and several are counted.
  "Empty the bin?" counts what it holds. Each has Cancel and the action as a verb in red, and is kept as
  the device is turned.

  Verified: on the test phone, 2026-12-01, the dialogs, which were cancelled.

## Selecting

- [selecting] **Selecting several recordings, on Main and in the bin, follows Material 3 exactly**
  (decision `0037`). Holding a recording chooses it and starts selecting, and a tap anywhere on another
  chooses or unchooses it. While selecting, the top bar stays shown and holds a cross in place of Back, a
  checkbox that chooses every recording and shows a dash when only some are, how many are chosen, "2
  selected", or the count alone where that does not fit, and the actions on them: Move to bin on Main,
  Restore and Delete permanently in the bin. Each recording shows a checkbox, and its own icons are
  hidden; a screen reader hears each recording's panel as one checkbox that names the recording and says
  whether it is chosen. Unchoosing the last one, the cross, Back or an action ends selecting. Nothing on
  the screen moves when it starts. Where two panes show, the row whose page is beside the list loses its
  steel-blue edge while selecting.

  Unsettled: each row's checkbox comes in before it and moves its text along (`docs/backlog.md`, "Decide
  whether a row's text may move as selecting starts").

  Verified: on the test phone, 2026-12-01, selecting by holding, ended by unticking the last one, and the
  select-all checkbox's dash.

## The monitor

The monitor shows a recording in the style of a bedside patient monitor: the running recording live,
or its past in replay, and a finished recording in playback (`AGENTS.md`, "Words"). Its chart is below
(`chart-traces`), its playback bar and timeline after that (`playback-bar`).

- [monitor-reads-raw] **The monitor draws by reading the raw file**, so what is shown is exactly what is
  stored (`raw-file`). The waveforms are read from near the end of the file, so a sweep fills at once.
  The connection, heart rate, battery, dropouts and beats come from one reader that starts at the file's
  first line, in the capture service, shared by the monitor, the notification and the beep, so all three
  agree whenever they start looking.
- [monitor-fills-screen] **The monitor fills the screen.** The status bar is hidden while it shows, a
  swipe in from the top edge bringing it back for a moment, and the chart takes the full width between
  the top bar and the playback bar. Held upright, the playback bar is lifted clear of the gesture handle.
- [monitor-top-bar] **The top bar holds, from the left**: the sensor's id and its connection as an icon;
  the clock, the device's date and time to the second, as the device is set to show them; skin contact as
  an icon of the strap with OK, OFF when the sensor reports none, or a dash while unknown; the dropout
  count, beside a trace broken by a gap, in amber above none; the sensor's battery, marked with the
  sensor's icon; the last RR interval; and the heart rate as the sensor reports it, large, beside a heart
  that flashes at each beat the sensor reports. Apart from the rest, at its end: the device's battery,
  the beep's warning where it cannot play, "No beep:" and why, Stop, and the lock. A battery at 15% or
  less is in amber.

  Verified: on the test phone, at a font scale of 0.8, 1.0 and 2.0.
- [monitor-charger] **The device's battery shows its charger whenever it is plugged in**: a bolt while
  charging, and a plug while plugged in but not charging, as when full or when battery protection holds
  the level.
- [monitor-fixed-widths] **Numbers are in the app's monospaced font, and each keeps a fixed width**, so
  nothing moves as values change.
- [monitor-top-bar-rows] **The top bar takes as many rows as it needs, up to six**: the sensor goes on a
  row of its own, under Stop and the lock, where its id does not fit beside them, taking five rows in the
  narrowest windows, and the clock takes a row of its own where beside the device's battery it would be
  squeezed, six with both.
- [monitor-tips] **Every icon on the monitor says what it is when tapped or held**, in a tip that hides
  after a few seconds, longer for a longer tip. Icons too small for a target each share one with a
  neighbour, under one tip that names each on its own line (decision `0054`): the sensor and its
  connection; skin contact and the dropout count, "Dropouts in this recording: 2"; the sensor's battery
  and the last RR interval; heart rate and the beat heart. The clock and the device's battery have a
  target each.
- [monitor-targets] **Every control on the monitor's bars takes at least 48 by 48 dp of its own**, on a
  phone held either way and at any text size.

  Verified: on the test phone, 2026-12-08, every control on the live monitor's and the playback bars at
  least 48 by 48 dp, held upright and on its side, at text sizes 1.0 and 2.0 (uiautomator).
- [last-rr-holds] **The last RR interval holds between beats more than a second apart.** The sensor sends
  a heart-rate record about once a second, so below 60 bpm some bring no interval. The top bar and the
  notification keep the last one until 5 s after it was reported, or until a heart-rate gap, a
  disconnection or a record without skin contact.
- [no-contact-no-heart-rate] **While the sensor reports no skin contact, no heart rate, RR interval or
  beat is shown** (decision `0072`). An H10 taken off its strap goes on sending while the app holds its
  connection, and what it reports as heart rate then is not the heart's. Whether there is contact goes by
  the latest heart-rate record, the only kind that carries it.
  - The top bar shows a dash for the heart rate and the last RR interval, and Main's card for the heart
    rate, with OFF beside the contact's icon; the notification as `notification-no-contact` has it.
  - The beat beep and the heart's flash stop, and come back with the first beat after contact returns.
  - In replay and playback the monitor follows the contact of the moment shown.

  A sensor that does not report contact shows its values as before. The heart-rate and RR rows leave out
  values sent without contact by default (`trend-artifacts`), and the raw file keeps every value as
  delivered.

  Verified: on the test phone, 2026-12-08, shown as a dash, after an H10 off the skin was seen to report
  a heart rate climbing from 81 to 169 bpm in two minutes (decision `0072`).
- [waiting-for-sensor] **A recording that has received nothing says so** (decisions `0052`, `0061`).
  Until the first ECG, accelerometer or heart-rate frame since the recording started or resumed,
  whatever the connection's state, Main's card in place of its readings and the monitor across its chart
  say, in amber, "Waiting for the sensor: put the strap on, electrodes moistened". While the device's
  Bluetooth is off during a recording, whatever was received before, they say "Waiting for the sensor:
  Bluetooth is off on this device, turn it on". The notification says the same (`notification-waiting`).

  Verified: on an emulator with a fake sensor, 2026-12-05, and on the test phone, 2026-12-08, with the
  strap off and with Bluetooth turned off during a recording.
- [monitor-lock] **The monitor can be locked against stray touches**, for exercise or any recording in
  which the device is handled. The lock, beside Stop on the top bar, locks with a tap. Locked, the whole
  monitor takes no touch, Stop and the back gesture included, and a screen reader cannot reach its
  controls. The operating system's navigation is hidden while locked, as in a game, so a slide in from
  the bottom edge only brings it back for a moment. Nothing floats over the chart: the closed lock stays
  in the lock's place, and a touch anywhere darkens the monitor for three seconds and shows the way out,
  a track straight down from the lock to a ring and the hint "Slide the lock down to unlock", which also
  shows once on locking. Sliding the lock down into the ring unlocks, and letting go short puts it back.
  A screen reader is offered Unlock directly. In the cog menu, under Lock:
  - "Dim the screen while locked", off by default, turns the screen down to a tenth of full brightness;
  - "Hold the orientation while locked", on by default, keeps the screen upright or sideways, as it was,
    however the device is turned, until it is unlocked. On a display whose smallest width is 600 dp or
    more, the operating system may turn it anyway.

  Verified: unlocking on the test phone; the rest with its first design, which the rework did not change,
  and through an instrumented test; holding the orientation on an emulator only; not yet tried through a
  session of exercise.
- [monitor-screen-on] **The screen stays on while the monitor shows**, live, in replay or in playback,
  past the device's own screen timeout. "Keep the screen on", on by default in the cog menu, can let it go
  off at the timeout as any other screen does.
- [monitor-camera] **The monitor can use the space around the camera** (decision `0134`). The cog menu's
  "Use the space around the camera", off by default, says "The monitor fills the screen to every edge.
  Waveforms and graphs may pass behind the camera." On, the monitor reaches every edge of the screen, its
  top included, where the hidden status bar leaves the strip the camera sits in. Held upright, the bar at
  the top, the top bar live or the steel-blue bar in the past, goes either side of the camera, or starts
  past it where it is in a corner, wherever its parts fit there, and below it otherwise; on its side, the
  bars keep in from a side the camera overlaps, and the traces pass behind it either way. No text, number
  or target is ever under the camera, and a label or calibration pulse the camera would cover moves clear
  of it. On a waterfall screen, curved at its edges, the bars and what is written across the chart keep in
  from the curved sides and the chart's labels move clear of them, while the traces reach into them; on
  its side, the bar at the top starts below the curved top. Off, the monitor keeps clear of the camera
  and its strip.

  Verified: on the test phone (a camera hole in the middle of the top edge) as first built; the current
  design on an emulator shaped as the test phone, and in tests with Android's emulated punch hole and
  waterfall screen; a camera in a corner in unit tests only.
- [monitor-nothing-cut] **Nothing on the monitor is cut off or overlaps at any text size.**
  - A row's label keeps to one line, in smaller letters where the row is too narrow for it, and ends where
    a heart-rate or RR row's scale begins.
  - A label too long for its row even at its smallest stands as a shorter one, heard as the whole: the
    ECG's without its gain as a multiple, which its mm/mV gives, then without "auto", and the
    accelerometer's without "auto".
  - A heart-rate or RR row's scale stands in room of its own at its right, and shrinks its ends in a row
    too low for both; an RR scale end of five digits, as an automatic range of 10,000 ms or more, is
    written smaller to fit that room.
  - The calibration pulse keeps under its label, and a row with no room under its label has none.
  - The clock breaks only between its date and its time.
  - On a screen lower than 480 dp, as a phone's on its side, the monitor's text grows no larger than 1.3
    times the default (decision `0054`).

  Verified: on the test phone, 2026-12-08, the live monitor and playback at text sizes 1.0 and 2.0,
  held either way; the five-digit RR end in tests on the JVM.
- [monitor-screen-reader] **A screen reader can reach and name every part of the monitor**: the timeline,
  with where it is in words; Stop, the lock, the speed and the time in the past as buttons, and the time
  at live as "Live, in a recording of" its length; each chart, and each of its rows, "ECG chart, row 2 of
  3"; and a shared target as each thing it holds, the clock and the heart rate with their values.

  Verified: on the test phone each part is named in the accessibility tree; TalkBack could not be driven
  over adb (`docs/wont-fix.md`).
- [monitor-contrast] **Every text and symbol on the monitor meets WCAG's contrast minimum**, 4.5:1 for
  text and 3:1 for large text and icons, but the credit on the playback bar, which is set faint on
  purpose (`playback-bar-credit`).
- [monitor-follows-source] **The monitor's indicators follow their source while it is open.** Its clock
  follows the device's 12- or 24-hour setting and time zone within a second of a change.

  Verified: on the test phone, 2026-12-08.
- [monitor-left-to-right] **The monitor runs from left to right and writes its numbers in the digits 0 to
  9, in its own font, in every language** (decision `0054`), as its traces do. Its dates leave out the
  marks a right-to-left language puts around their parts. The cog menu follows the device's language.

  Verified: on the test phone, 2026-12-08, with the digits 0 to 9 in Arabic.
- [monitor-large-window] **The monitor's text is larger in a large window** (decision `0136`): one at least
  1200 dp wide and 900 dp high, as a tablet either way up or a large desktop window. Its labels,
  numbers, scales and bars' words are 1.3 times the size the device's text size gives them, to Android's
  largest, 200%, and never smaller than the device's; the waveforms stay to scale, and the layout is as
  in any other window.

  Verified: in tests and screenshots on an emulator; not yet on a large screen.
- [monitor-short-window] **In a window too short for the whole monitor, the ECG keeps a row and the rest
  gives way in turn** (decision `0137`). Every row of the chart is at least 48 dp tall. Where the chart has
  less for each row, its traces give way: heart rate and RR first, whose latest values the top bar gives,
  then the accelerometer's, then a second ECG, each from the bottom of the chart up; then the ECG folds
  onto fewer rows, down to one. They are only left out, not changed in the cog menu, and come back as the
  window grows. Where even one row of 48 dp is more than the bars leave, the top bar keeps only the sensor
  and its connection, heart rate, a warning, and Stop and the lock, wherever that makes it lower; and
  where even that is not enough, as in the smallest window Android allows, the chart keeps its 48 dp and
  the monitor scrolls, so that every control can be reached. Nothing scrolls otherwise. The rows are
  planned from the height the window leaves the chart, never from the device; on a phone, upright or on
  its side, nothing gives way.

  Verified: in tests and screenshots on an emulator; not yet on the test phone.
- [monitor-not-read-offscreen] **Nothing is read for the monitor while it is not on screen**, behind Main
  or with the app in the background: not the recording, and not the device's battery and clock for its
  top bar.
- [monitor-own-thread] **The monitor reads on a thread of its own** (decision `0122`): it reads, takes its
  lines in and copies what it shows there, at the drawing thread's priority, and the past played back is
  copied at most once a frame. A finished recording's first reading, of the whole recording, is done on
  the threads kept for reading files. What is shown can be a sixtieth of a second behind the playhead in
  the past, which the sweep, drawn a second behind its newest sample, does not show.

  Verified: on an API 37 emulator of one core and about 2 GB, with the fake sensor, where opening the
  monitor nearly 2 minutes into a recording showed the whole sweep after 9 s, where it had taken 47 to
  49 s, and the past at 8× moved 11 to 15 times a second; not yet on the test phone.

## The chart

- [chart-traces] **The chart is a list of traces**, top to bottom, set in the cog menu under Traces, where
  a trace is added, as a copy of the last with one row, removed, or moved up or down (decision `0023`).
  Each trace has its own:
  - **signal**: ECG; the accelerometer with X, Y and Z together; one accelerometer axis; heart rate; or
    RR. A signal may be added more than once, such as ECG at two speeds. A new signal starts at an
    automatic gain;
  - **rows**, 1 to 5: with two or more, the trace folds across them as one sweep with one cursor, as a
    bedside monitor's cascade does, its label and calibration pulse shown once, on its first row;
  - **display**, sweep or scroll, for every signal: sweeping draws over the trace with a moving cursor,
    scrolling keeps the newest moment at the right edge;
  - **height** of each of its rows, as a share of the chart: 1, 2, 3 or 4. A trace of two rows at height
    1 takes as much of the chart as a trace of one row at height 2;
  - **speed**: 6.25, 12.5, 25 or 50 mm/s for ECG and the accelerometer; the time across a row, 1, 5, 15,
    30 or 60 minutes, for heart rate and RR;
  - **gain**, never shared with another trace, and one for all its rows: a waveform's fixed or automatic
    (`waveform-gain`), with its baseline (`fixed-gain-baseline`); heart rate's and RR's automatic
    (`trend-scales`) or a fixed range, its low and high set in steps of 10 bpm or 100 ms, within 0 to
    300 bpm or 0 to 3,000 ms.

  The chart holds at most 10 rows in all, and at least one trace. The choices are kept between runs.
- [chart-defaults] **A new install shows two ECG rows cascaded into one sweep at 25 mm/s, then heart-rate
  and RR rows of 15 minutes each that sweep.** A layout of rows kept by an earlier version converts into
  traces that look the same: a cascade becomes one trace of that many rows, a joined block one trace of
  one row as tall as the rows it joined, and a separate row a trace of its own, each with the gain its
  signal had. Where no trace looks the same, it comes as close as it can: a block of five or six joined
  rows is four rows tall, a cascade of six rows becomes one of five, and a cascade holding a joined block
  takes the average height of its graphs, rounded.
- [restore-defaults] **The cog menu can restore every display setting to its default**, after asking,
  since one tap would otherwise lose a layout of traces built up over time: "Restore the defaults?", with
  Cancel and Restore. The recording is not affected.
- [chart-ecg] **ECG is drawn as a bedside monitor draws it**, its gain a multiple of 10 mm/mV, and its
  label gives the gain, the mm/mV and the speed, "ECG · ×1 · 10 mm/mV · 25 mm/s", with "· auto" where the
  gain is automatic.
- [chart-accelerometer] **The accelerometer is drawn as three raw traces, X, Y and Z, in one band on one
  shared scale and centre**, so each axis keeps its true level, with nothing derived from them; or as one
  axis alone.
- [waveform-gain] **A waveform's gain goes in steps of about √2** (decision `0117`): ECG ×0.25, ×0.35,
  ×0.5, ×0.71, ×1, ×1.4, ×2, ×2.8 and ×4 of 10 mm/mV, and the accelerometer 1.25, 1.8, 2.5, 3.5, 5, 7.1,
  10, 14, 20, 28 and 40 mm/g, for automatic gain and the cog menu's fixed gain alike, so a trace one step
  too big for a short row drops to about 70% rather than half. Automatic is the default. A fixed gain
  kept by an earlier version keeps its gain, even one kept by an earlier version installed over this one
  with its data kept, once this one is installed again (decision `0128`). The label always states the
  step in use.

  Verified: in tests on the JVM, and on an API 37 emulator held sideways with four rows, with the fake
  sensor; not yet on the test phone.
- [automatic-gain] **A waveform's automatic gain follows from the samples received by the moment shown
  alone** (decision `0107`), by the sensor's clock, setting aside a second or two of outliers, and moves
  the band to keep the trace in its middle. It steps down at once, and up only once a larger step has
  fitted the last 8 s as they stood at each of the last 8 seconds. A moment played on to is drawn at the
  same gain at live and played back at any speed, in rows of the same height, and a gap does not change
  it. A segment's waveforms start afresh at its start, played back as at live, so an earlier segment's
  last seconds are never drawn beside the next segment's nor judged with them.

  Verified: in tests on the JVM; not yet on the test phone.
- [view-replaced] **Whenever the view's content is replaced all at once, every automatic scale fits what
  the screen shows; otherwise it follows its own rule from the scale it has** (decision `0118`). The
  content is replaced all at once when a drag is let go, on a jump or a tap on the timeline, on going
  back to live, as a finished recording opens, and as the monitor opens or the app comes back to the
  front; not when playing on from a pause, when a recording resumed at live starts its next segment,
  whose trace starts empty, nor when playing faster than live catches up with it.
  - A waveform's automatic gain then fits everything its row shows, nothing set aside, in 80% of the row
    with the band about its middle, but no step above the standard one while the trace has less than 8 s
    behind it; from there it steps down at once and up only once a larger step has fitted for 8 s.
  - While the timeline is dragged the gain stays as it is, and the band follows the trace; a drag reads
    9 s at least.
  - Heart-rate and RR rows let go of the scale they held and fit exactly the values in view.
  - After a gap of more than 8 s at live, the gain carries on from the one it had.

  Verified: in tests on the JVM, and after a jump back and going back to live on an API 37 emulator with
  the fake sensor; not yet on the test phone.
- [fixed-gain-baseline] **A fixed gain's band follows the trace, unless its baseline is set at zero**
  (decision `0117`). Beside a waveform's fixed gain, the cog menu sets its Baseline: Follows trace, the
  default, moves the band as an automatic gain does, only once the trace has drifted past a tenth of its
  row, at the step set; At zero keeps the band's middle at zero. So an accelerometer axis carrying gravity
  stays on its row at a fixed gain. An automatic gain always follows the trace, so the choice is greyed
  while the gain is automatic and says so when tapped.

  Verified: in tests on the JVM, and on an API 37 emulator with the fake sensor, whose X axis reads
  about -1 g: at 7.1 mm/g, following, it stays mid-row, and at zero it lies along the row's edge; not yet
  on the test phone.
- [calibration-pulse] **A 1 mV calibration pulse follows the gain and the speed**, rising from the line
  where the trace draws 0 mV, over the left of the trace. It is shown by default; "Calibration pulse", in
  the cog menu under Chart, hides it.
- [clipped] **A stretch of trace beyond the edge of its band is drawn on the edge and marked as
  clipped**, so a peak the display cut off cannot pass for the shape of the wave.
- [waveform-through-a-gap] **A waveform row moves on through a gap** (decision `0053`). While nothing
  arrives, its cursor goes on at the pace of the device's clock, so a gap is drawn as blank as it is
  long, at live and in the past. A row that has had nothing for as long as it shows is empty. Samples
  more than 100 ms apart are not joined. The sweep's cursor runs a second behind the newest sample.

  Verified: on the test phone, 2026-12-08, at live and in the past.
- [waveform-placed-afresh] **After a lost connection or a failed stream, the monitor places each waveform
  by the frames that came since** (decision `0130`). A sensor that shut down during the dropout, having
  been on for less time than it then took to send again, starts its clock again later than it had got
  to; placed by the delays measured before, it was drawn with the sweep's cursor over a second ahead of
  the newest sample. The samples before the dropout stay drawn. After frames lost while connected,
  through which the sensor's clock runs on, the placing is kept. After a dropout the sensor stayed on
  through, the cursor can run a little further behind the newest sample for a while, as at a recording's
  start.

  Verified: in tests on the JVM and on an emulator with the fake sensor; not yet on the test phone.
- [chart-fills-at-once] **Opening the monitor at live draws what the traces show first**, then reads back
  as far as the slowest speed would show for the trace of the most rows, so slowing a trace or folding it
  across more rows fills it at once, at live, in the past and while dragging. A moment in the past shows
  once that much before it has been read (`past-shows-once-read`).

  Verified: on the test phone, 2026-12-08, a trace of five rows drawn in full within 0.5 s of the
  monitor opening.
- [trend-rows] **Heart-rate and RR rows plot the values the sensor reported**: heart rate as a line,
  joined across 10 s or less without a value, a value of 0 left out; RR as dots. Their history comes from
  the capture service's reader, which reads the whole file, so going back in time does not need minutes
  of the file read again.
- [trend-rows-reach-back] **Heart-rate and RR rows reach back through a resumed recording**: they show
  its earlier segments' values too, oldest first, following each header back to the segment it
  continues, with the time between segments left as a break and never joined. The earlier segments are
  read in the background, while the capture service's own reading, the monitor and the notification
  carry on. Each heart-rate and RR trace shows how far that reading has got, "Reading the earlier part of
  this recording · 40%", and afterwards how many earlier segments could not be read, "2 parts of this
  recording could not be read", if any; one that cannot be read is skipped and the rest still read, and
  a line that cannot be is passed over. While the recording runs, they reach back only as far as
  `past-reach-back` allows.
- [earlier-segment-clock] **Earlier segments are placed on the current segment's clock** (decision
  `0089`). If the device restarted between two segments, its monotonic clock started again, so an earlier
  segment's times are moved by the difference between the wall-clock and monotonic times both headers
  record; otherwise they are used as they are. A restart is taken to have come between them where that
  difference is more than 60 s.

  Verified: in a unit test only; the test phone was not restarted during a recording.
- [trend-scales] **The heart-rate and RR scales hold steady** (decision `0027`). An automatic scale stays
  as it is while every value it counts still fits within it and it is less than two steps wider than they
  need: a value beyond it widens it at once, and values settled two steps narrower narrow it. Heart rate
  counts every value with skin contact, so a real rise, such as getting up in the night, is never drawn
  flat at the edge. RR counts the middle 98% of its values while "RR scaled to its usual values", on by
  default under Chart, is on, so a stray one, such as a missed beat, cannot flatten the rest, and leaves
  out intervals over its limit (`trend-artifacts`).

  Verified: by replaying two real recordings through them (decision `0027`), not watched on a device.
- [trend-artifacts] **Artifacts do not flatten the heart-rate and RR rows.** Settings under Chart, which
  change only what is drawn, the raw file keeping every value:
  - an RR interval beyond the middle 98% is marked at the scale's edge;
  - "Leave out values without skin contact", on by default: values the sensor sent without skin contact
    are left out, and switched off, are drawn dimmed;
  - "Longest RR on the scale (ms)": an RR interval longer than None, 1,500, 2,000 or 3,000 ms, 2,000 by
    default, is marked at the scale's top edge.

  Values without skin contact and RR intervals over the limit do not set the scale, unless nothing in
  view does, when every value drawn sets it, so something is still drawn. Holding a finger on a marked
  value reads its real value.
- [chart-readout] **Holding a finger on the chart reads every row under it**: a line in each row at the
  finger's place across the glass, and beside it that row's value nearest the finger with its time,
  following the finger and the trace under it, and gone when it lifts. Each row reads its own time at that
  place, so rows at different speeds, and the rows of a cascade, show different moments; rows of one kind
  at one speed show the same moment.
  - ECG reads the sample's exact value in µV; the accelerometer reads X, Y and Z in mG, or its one axis;
    heart rate and RR read the value, a marked value its real value.
  - ECG and accelerometer times are given to the millisecond, heart-rate and RR times to the second. A
    waveform sample's time is the sensor's clock placed on the device's by the frame that arrived soonest
    after its sample, as the sweep places it.
  - A value is read only within a fingertip's reach of the finger. Where there is none, the row says
    "gap" with the time where the recording is broken there, "interruption" with the time over an
    interruption (`interruption-shown`), "no contact" with the time on a stretch a heart-rate or RR row
    leaves out for that reason, and otherwise only the time. A heart-rate or RR row is broken from a
    dropout, a disconnection or the end of an earlier segment until its next value. A waveform's gap is
    known once its stream resumes, so while one is still under way only the time shows.
- [chart-replay-muted] **In replay the traces, their labels and the reading under a finger take their own
  colours, muted**, so the past is not taken for live; at live they keep their full colours, and so does
  playback, which has no live (`replay-banner`).

  Unsettled: the accelerometer's label keeps its words and scale in full white in replay, only its X, Y
  and Z muted (`docs/backlog.md`, "Decide whether the accelerometer's label is muted in replay").

## Replay and playback

The running recording's monitor can go back through its past, the way a live video stream can be
rewound: replay. A finished recording opens in the monitor too: playback, which has no live.

- [playback-bar] **A playback bar under the chart is laid out like a video player's**, quiet so the
  waveforms keep the eye: a thin timeline across the full width over a row of small grey controls, the
  transport (back 15 s, play or pause, forward 15 s), the time, the beep's speaker and volume
  (`beep-controls`), the speed and the cog that opens the display settings.
  - Where its controls do not all fit on one row, as on a phone held upright, it takes two: the time
    stands at the end of the upper row, its digits ending over the cog's icon and under the timeline's
    live end, the transport at the row's start. On one row the time stays beside the transport. Where the
    transport and the time do not fit side by side, as in a window 229 dp wide, the time takes a row of
    its own above the transport, still at the end. The rows follow the window's width alone, on a phone,
    a foldable's screens, a tablet, in split screen or in a window of any size.
  - Every button keeps its full size: where the row is short of room the volume slider narrows, and
    below 48 dp gives way to the speaker alone.
  - The timeline takes touches over 48 dp, 24 of them over the foot of the chart, so a touch there moves
    the timeline, and the operating system's back gesture leaves its edges to it.

  Verified: on the test phone, 2026-12-08, at text sizes 1.0 and 2.0; the current rows in tests and
  screenshots on an emulator; the slider giving way to the speaker alone not yet seen anywhere.
- [playback-bar-credit] **The playback bar carries the app's version and its credit**, faintly, in one
  line, the app's name and the version running, then "by benwrk · Made with ♥ in Bangkok" (decision
  `0018`), between the time and the volume, or the volume and the speed, only where it fits whole.
- [timeline] **The timeline runs from the recording's start to now**, the start of its first segment,
  across every segment it was resumed into, and the time counts from there; for a finished recording, to
  its end. Releasing it after a drag moves the playhead to that moment; within a second of now counts as
  live, and a drag to its very end goes live whatever the monitor's once-a-second clock says. Seeking,
  jumping or playing into an earlier segment reads that segment, and playing on carries across into the
  next. Until the earlier segments have been read, the timeline starts at the current segment.
- [timeline-gaps] **The timeline shows every gap as a thin dim grey stretch of its line** (decisions
  `0063`, `0077`): between segments, across a part that could not be read, and across every dropout, one
  still under way included, each at least 3 dp wide so that a dropout of seconds in a night still shows.
  The stretch is the grey of the line ahead of the knob, a third as thick, so it shows behind the knob by
  its grey and ahead of it by its thinness. The second a finished recording plays on past its last line
  is not a gap. A screen reader hears "in a gap" after where the knob is, when it is in one.

  Verified: on an emulator, API 37, 2026-12-05, and on the test phone, 2026-12-08, a dropout drawn on
  the timeline.
- [past-reach-back] **While the recording runs, the timeline and the heart-rate and RR rows reach back
  only as far as the first earlier segment that started more than 6 hours before the running one, or 200
  segments**, since each resume reads them again; a finished recording is read whole (decision `0089`).
- [play-pause-speed] **Play, pause and speed.** Pausing at live holds that moment. The speeds are 0.5×,
  1×, 2×, 4× and 8×; faster than 1× is offered only in the past, greyed at live, and goes live once it
  catches up; slower than 1× at live falls behind it.
- [jumps] **Arrows either side of play jump 15 seconds back or forward**, playing or paused as before;
  forward is off at live, and a jump to within a second of now goes live.
- [going-live] **The past goes live by the REPLAY banner's Go to live**, by a drag of the timeline to its
  very end, by a jump forward to within a second of now, or by playing faster than 1× until it catches up
  (decision `0133`).
- [playback-time] **The time over how long the recording has run.** At live the playhead's time is the
  red live mark and LIVE, and takes no tap. In replay it is a timecode, counting back from live,
  "−0:00:19", or forward from the recording's start, "0:00:14", and a tap switches between the two; in
  playback it counts from the start and takes no tap. How long the recording has run is under it,
  aligned to it. A screen reader hears it at live as "Live, in a recording of" its length.
- [scrubbing] **While the timeline is dragged, the monitor shows the moment under the finger, paused**;
  letting go moves the playhead there and plays on, or stays paused, as before the drag. A drag cut short
  by the monitor leaving the screen, as turning the device does, ends where the finger was, and plays on
  from there as letting go does.

  Verified: on the test phone, 2026-12-08, scrubbing cut short by turning the device, or let go in a
  dropout under way, playing on (`docs/observations/scrubbing-the-monitor-on-the-test-phone.md`).
- [finer-scrubbing] **Scrubbing is finer as the finger moves up from the timeline** (decision `0063`), as
  in Apple's iPod app on the iPhone: within 50 dp of the line the knob is under the finger, and in each
  50 dp band above it moves a half, a quarter and an eighth as far as the finger. While dragging, a tip
  above the finger says the speed in words, "Half-speed scrubbing", and, below the finest, "Slide up for
  finer scrubbing". Coming back down brings the knob back under the finger without a jump, so a drag
  still reaches the end, and a key or a screen reader moves the knob to where it says, whatever height a
  drag ended at.

  Verified: on an emulator, API 37, 2026-12-05, and on the test phone, 2026-12-08.
- [past-shows-playhead] **In the past the monitor shows the playhead's moment**: the waveforms, heart
  rate, heart flash, contact, sensor's battery and connection as they were then, and the recording's
  dropouts up to the playhead, earlier segments included. The top bar's clock gives the recording's date
  and time at the playhead, with a history icon, "Date and time shown"; the device's battery stays now.
  The status bar and the notification always show the recording as it is now. All of it reads the same
  however the playhead got there.
- [past-read-from-file] **The past is read from the raw file**, as the live view is: starting a little
  before the playhead, at a point the capture service's reader noted while reading the file from its
  first line, and never further than the playhead has reached, so the screen holds exactly what had been
  received by then.
- [past-shows-once-read] **A moment dragged, jumped or let go to shows as soon as it has been read**, even
  inside a dropout still going on, where nothing more arrives. Until then the screen keeps the moment it
  showed, held still, so one moment's readings are never drawn beside another's.
- [replay-banner] **A steel-blue bar across the very top says the past is shown** (decisions `0062`,
  `0076`, `0133`). In replay it reads REPLAY after the history icon, and Go to live is a tonal button with
  the red live mark, LIVE, and a skip-to-end icon; a tap anywhere on it goes live, and a screen reader
  hears it as one button, "Replay". At live there is no such bar. In playback the bar has Back, Android's
  back arrow, drawn as a top app bar's navigation icon; then PLAYBACK, after a filled page icon; then the
  day and time the recording started, "Sat, 28/11/2026 22:11", which break between the day and the time
  where they do not fit on one line and go under PLAYBACK where even the day does not fit after it. A
  screen reader hears "Playback" and the day and time in words.

  Verified: on the test phone, 2026-12-08, the REPLAY banner, with the clock at the moment shown, when it
  stood between the top bar and the chart; the bar at the top in tests and screenshots on an emulator.
- [interruption-shown] **Over an interruption the monitor says so** (decision `0086`). While the moment
  shown lies between one segment's last line and the start of the segment that continues it, the top
  bar's connection is "Interrupted", in its tip and to a screen reader, its icon the struck-through
  Bluetooth of Disconnected in grey rather than red, and the reading under a held finger says
  "interruption" with the time. Between two segments of which the later does not continue the earlier,
  as either side of one that could not be read, the earlier segment's last state is shown, and so is the
  stretch after a segment that stops being readable part-way.
- [unreadable-lines] **Playback's bar and the heart-rate and RR rows say how many lines of a recording
  could not be read**, "3 lines of this recording could not be read", since storage could leave one
  damaged. They say it beside the parts that could not be read, so a blank such a line leaves never
  passes for samples the sensor did not send. The first 20 such lines of each read are logged, each with
  its file and where it is in it.
- [playback] **A finished recording opens in the monitor, played back as the running recording's past
  is**, across all its segments, each interruption a gap and never joined, with the traces as set in the
  cog menu. Its timeline runs from the recording's start to its last line, and its length counts to that
  line, as Main's does. It plays to a second past its last line, so the waveforms, drawn a second behind
  the playhead, show the last second it holds; for that second the knob stays at the line's end and the
  time at the length, and the line's very end, dragged or set by a screen reader, goes to where playing
  ends. Playing to the end pauses there, and Play and the forward jump are greyed there. There is no live
  and no Stop. Until its segments have been read, which takes a few seconds for a night, the bar says
  how far that has got, "Reading this recording · 40%", waiting paused at its start; then it plays from
  there, as a video does once it has loaded. Back returns to where it was opened from. A recording can
  be played back while another is being recorded.

  Verified: on the test phone, 2026-12-01, a recording of 2m12s opened from Main playing from its start
  with no tap.

## The beep

- [beep] **The app can beep at each beat the sensor reports**, off by default, and never while the sensor
  reports no skin contact (`no-contact-no-heart-rate`). The beep is a short tone, 880 Hz for 80 ms, and a
  beat noticed more than 150 ms late is skipped rather than beeped late. It sounds while the running
  recording's monitor is on screen at live and, with "Keep beeping in the background" on, under "Beep and
  notification" in the cog menu, in the background until the recording stops: "Go on beeping when the
  app is not on screen, with the screen off too, until the recording stops. Uses more battery." It follows
  the media volume, never interrupts other audio and never appears as media playing (decision `0009`).
  Where it cannot play, the monitor's top bar says so, "No beep:" and why.
- [beep-controls] **The playback bar's speaker mutes or unmutes the beep, and a slider beside it sets the
  beep's own volume**, under the media volume, which it still follows; dragging it to nothing mutes, and
  unmuting a volume left below a tenth brings it back to full. The volume keys set the media volume while
  the monitor shows. The choices are kept between runs, and the recording's notification can mute and
  unmute too (`notification-mute-beep`).
- [beep-in-the-past] **In the past the beep follows the playhead** (decision `0096`): at the beats it
  plays, up to 2×, silent while paused or faster. Playback of a finished recording beeps so too, by the
  same setting and volume, never in the background. While playback, or the running recording's monitor
  in replay, is in front, playing or paused, at any speed, the running recording's beep is silent; it
  comes back on going live or on leaving that screen, by its own rules. The running recording's past is
  never played behind Main or in the background for the beep.

  Verified: in tests on the JVM and on an API 37 emulator; not yet heard on a device.
- [beep-one-track] **Every beep sounds alike on Bluetooth headphones** (decision `0050`): the beep is
  written into one track kept playing while the beep is on, kept 60 ms ahead of what plays. On Bluetooth
  headphones the beep still sounds after the heart's flash, by the link's own latency, about 350 ms on the
  test phone, which is left as it is.

  Verified: heard on the test phone with Bluetooth headphones (decision `0050`), 2026-12-01, even and
  clean, following the media volume and the slider.
- [beep-hum] **Under and between beeps the beep plays a faint 50 Hz hum rather than digital silence, and
  the slider lowers the tone itself** (decision `0106`), so that a beep lowered by the slider sounds even.
  The hum is a sine at -60 dBFS, a peak of 33 steps of 16-bit full scale, at the same level at every
  setting of the slider, and runs on unbroken across beeps. The slider lowers the tone's samples by its
  value squared, leaving the hum as it is.

  Verified: in tests on the JVM, and heard on the test phone's speaker, 2026-12-10: a beep lowered by 20
  and 30 dB even, the hum unheard at full media volume.
- [beep-after-resume] **The beep goes on in the background after a recording resumed by itself**
  (decisions `0056`, `0074`, `0110`). Android 17 silences what an app plays in the background unless its
  foreground service was started by the user or while the app was on screen, and a recording resumed
  after an update, after the operating system ended the app, by the watchdog or after a restart was
  started in the background. So the app starts the capture service again whenever it comes on screen
  during a recording, which changes nothing about the recording, and moves the beep onto a new track,
  once, if its track was opened with the app off screen: the new track is already playing the hum, the
  beep moves at a moment between beeps, the hum runs on unbroken on each track, and the old track plays
  out what it holds before it is released. Neither the beep's setting nor the notice that a recording
  resumed says that the beep waits for the app to be opened.

  Verified: on the test phone, Android 17 and One UI 9, 2026-12-08, the beep heard in the
  background at once after an update and after a restart, before the app was opened; Google's API 37.0
  emulator image kept such a track silenced even with the app on screen, and the new track was heard
  there (`docs/observations/the-beep-in-the-background-on-android-17.md`).

## Settings and the cog menu

- [settings-page] **A settings page reached from Main holds About** (decision `0141`): the cog on Main's
  top bar, beside the bin, opens Settings, whose About gives the app's name, the version running,
  "Version" and its number, the credit, "Made with ♥ in Bangkok by benwrk", and Third-party licences,
  which opens the licences.

  Verified: in tests and screenshots on an emulator; not yet on the test phone.
- [licences] **The app shows the licences of the software it includes**: "Third-party licences" opens the
  notices each release carries, packaged into the app from the same file, so the two cannot differ
  (decision `0015`).

  Verified: on an emulator, API 37, 2026-12-05; not on a device.
- [cog-menu] **The monitor's cog opens the display settings**: the traces first (`chart-traces`), then
  the other settings in groups under headings: Chart, the calibration pulse and how the heart-rate and
  RR rows scale; Screen, the space around the camera and keeping the screen on; Lock, what locking also
  does; and Beep and notification, the beep in the background and the heart rate hidden on the lock
  screen, which playback leaves out, since neither touches it. Restore defaults comes last
  (`restore-defaults`). A setting with two to five choices is a segmented button row and one with more
  is a menu; an on/off setting is a switch. The cog menu follows the device's language. Every choice is
  kept between runs.

  Verified: in tests and screenshots on an emulator; not yet on the test phone.

## Window sizes and layout

Every page is laid out by the room the window gives, never by the device: a phone, a foldable's
screens, a tablet, half of any of them in split screen and a desktop's window are each only a size
(`docs/rules/ui.md`).

- [readable-width] **Every page but the monitor keeps to 640 dp in the middle of any window wider than
  that** (decision `0143`): Main on one pane, a recording's page, the bin, the picker, Settings and the
  licences, as on a phone on its side or a foldable's inner screen.

  Verified: in tests and screenshots on an emulator; not yet on a large screen.
- [two-panes] **A window with room for two panes shows a recording's page beside Main's list** (decision
  `0136`): one at least 840 dp wide and 480 dp high, as a foldable's inner screen on its side, the Fold 8
  Ultra's either way up, a tablet either way up or a large desktop window, by the window's size alone.
  Main's list, 412 dp wide, is at the window's start, and the page's pane fills the rest, the page at
  most 640 dp wide in its middle.
  - A row's tap opens the recording in the monitor, over the whole window, and also puts its page beside
    the list, in place of any there, so Back from the monitor comes back to the list with that
    recording's details beside it. Details on a row puts its page beside the list without opening the
    monitor.
  - The row whose page shows is edged in steel blue, and a screen reader hears it as selected.
  - The page beside the list has no Back arrow; Back closes it, and so does moving its recording to the
    bin, on the page, from its row or among those selected.
  - Until one is chosen, the pane says "A recording's details show here when you open it, or choose
    Details in the menu at the end of its row.", while Main lists any; with none it is empty.
  - Narrowed to one pane, the page covers the window, as Details does on a phone.

  Verified: in tests and screenshots on an emulator; not yet on a large screen.
- [compact-height-top-bars] **Where the window's height is compact, under 480 dp tall, a page's top bar
  gives way to its content** (decisions `0137`, `0143`), as on a phone held on its side or in a window
  wide and short. The top bars of Main, the bin, Settings, the licences and the picker go as the content
  is pulled up and come back as soon as it is pulled down, wherever it is, in the same colour. While
  selecting, the bar stays, and where it was away as selecting starts, it comes back as the list moves on
  by as much, so nothing under the finger moves. A recording's page's medium bar collapses to its first
  row as the page is pulled up, its title there on one line, drawn smaller where it would not fit whole,
  and opens out again at the page's top. Taller windows keep every bar.

  Verified: in screenshots on an emulator; not yet on the test phone.
- [page-transitions] **Moving between screens is animated, and a back gesture shows the screen it goes
  back to** (decision `0055`). A screen opens and closes along Material 3's shared axis, and the screen
  gone back to takes a tap at once. Sliding in from the edge draws the screen away to show the one under
  it, and letting go early puts it back. From Main, the gesture is the operating system's
  (`back-from-main`). The locked monitor takes no back gesture, and while selecting, Back only ends the
  selection. A question a screen asked closes with it. Where the device is set to remove animations,
  screens change at once and still follow the finger.

  Verified: on an emulator, API 37, 2026-12-05.

## Design, words and accessibility

- [design-system] **Every screen but the monitor follows one design system** (decisions `0026`, `0037`;
  `docs/rules/ui.md`): Material 3's guidelines for icons, list items, selecting several and asking
  first.
  - Screens sit on black, with lists, sheets and dialogs on raised dark grey panels.
  - Controls are a neutral steel blue. A signal's colour shows only on its data and where a control names
    it.
  - Red shows only for alarms and for an action that cannot be undone, such as Delete permanently and
    Empty the bin; Move to bin, which can be undone, is in the controls' own colours. The other red is the
    live mark.
  - Back is an arrow in a top app bar. A screen's main action is its one filled button, such as New
    recording on Main; a recording's page has none, its actions being icons on its top bar.
  - A top app bar holds at most two icon actions, each acting on the whole screen.

  Verified: on the test phone, 2026-12-01, but for Move to bin in the controls' colours, seen in tests
  and screenshots on an emulator.
- [amber-for-faults] **Amber marks a warning, and a technical fault as a warning** (decision `0043`): a
  scan or a start that failed, a file or an ending note that cannot be read, and the title that the last
  recording could not be checked. The app has no third colour for faults.

  Verified: not yet seen on a device for a technical fault.
- [unavailable-greyed] **Anything unavailable stays in view, greyed, and says why when tapped**; a screen
  reader hears "Unavailable." and the reason.
- [icon-buttons] **Every icon button says what it does when held**, in Material's tooltip, and icons are
  Material's filled ones throughout, the monitor's included, but for the few drawn for the app, as the
  dropout count's. On a row, the tooltip names only the action, since the finger is already on the row; a
  screen reader still hears which recording it acts on.

  Verified: on the test phone, 2026-12-01, a tooltip in the bin.
- [ask-first] **Only what cannot be undone asks first**: deleting permanently, emptying the bin, stopping a
  recording and restoring the defaults. Each asks in a dialog whose headline names the action, with
  Cancel and the action as a verb, the app's own text buttons, and keeps its question as the device is
  turned. What can be undone happens at once and says so, with Undo.

  Verified: in tests and screenshots on an emulator; not yet on the test phone.
- [expand-icon] **Every row that opens and closes with a tap has Material's expand icon at its end and is
  heard as open or closed**: a recording's files on its page, Main's row of data that cannot be read,
  and the cog menu's traces.

  Verified: in tests and screenshots on an emulator; not yet on the test phone.
- [durations] **Every duration is written the same way, in its three largest units of d, h, m and s**,
  written together with no space, each after the first with two digits: "2h15m08s", "1d02h15m",
  "1m05s", "39s", and below a second, tenths after a point, "0.4s". Units at the end are left out when
  zero, "2h15m" and "1h", and a zero between two units is kept, "1h00m08s". A length that counts up while
  it is watched, the running recording's on Main and in its notification and what a dropout under way
  has lost on Main's card, keeps the zeros at its end too, "2h15m00s", so it does not shorten for a
  second at each whole minute. A screen reader hears each unit that is not zero, in words: "2 hours 15
  minutes 8 seconds". This covers a recording's length and what it lost, on Main, its page and the bin,
  the heart-rate and RR rows' spans on the monitor, and the cog menu's choices for them. Two kinds of
  time are not durations: the playback bar's position is a timecode, "0:00:14", and an RR interval
  stays in ms, its clinical unit.
- [dates] **Every date is the device's short form, with the weekday where it names a day** (decision
  `0132`): Android's short form for the user's language and region, as the monitor's clock writes it.
  Main's day headings and the fast scroller's bubble read "Today", "Yesterday", or the day, "Tue,
  08/12/2026"; playback's bar, and a recording's page for when it started and its last moment, give the
  day and the time, "Sat, 28/11/2026 22:11"; the bin, the dialog before deleting permanently, the offer
  to resume, the suggestion after a stop and the notice of a stop give a date without a weekday, being
  moments, "28/11/2026 23:50" and "on 28/11/2026 at 23:50". The weekday and the date are put together as
  the language puts them: "Sat, 11/28/26" in US English, "เสาร์ 28/11/26" in Thai. A time follows the
  device's 12- or 24-hour setting. A date, a day and a time are each one word, never broken inside and
  never cut: a line breaks between a date and its time or not at all, and where a window is too narrow
  for one of them whole, it is drawn smaller just enough to fit.

  Unsettled: the monitor's clock, which takes a row of its own where it would be squeezed
  (`monitor-top-bar-rows`), has no smaller size, and whether any window needs one is not known
  (`docs/backlog.md`, "Decide whether the monitor's clock is drawn smaller where its row is too
  narrow").

  Verified: in tests on an emulator; not yet on the test phone.
- [never-broken] **An identifier, an address, a timecode, or a number with its unit never breaks, and is
  never cut short** (decision `0135`). Where one does not fit, what is around it gives way: the
  monitor's top bar puts the sensor on a row of its own (`monitor-top-bar-rows`); the playback bar gives
  its time a row of its own (`playback-bar`); Main's card for the running recording wraps its readings
  onto another line; a size keeps its number and its unit together, "249 kB"; and a recording's page puts
  every fact's value under its label (`recording-page`).

  Verified: in tests and screenshots on an emulator; not yet on the test phone.
- [top-bar-titles] **No title is cut short.** Each top bar but a recording page's keeps one line, and
  every top bar its title whole, with a shorter title where the whole one does not fit, heard as the
  whole one: the count alone while selecting several, "1", "Sensors" for "Choose a sensor", and
  "Licences" for "Third-party licences". Main's version and "by benwrk" stand beside its title only where
  they fit whole.
- [bin-words] **The words are "move to bin", "binned", "kept until" and "deleted permanently"**, so
  "delete" only ever means deleting permanently (`AGENTS.md`, "Words").

## Storage, backup and transfer

- [backup-and-transfer] **Display settings follow the user to a new device, and so can recordings**
  (decision `0019`). Android's backup keeps the display settings, never a recording, and is not run while
  the app is in the foreground, as it is while a recording runs. A device-to-device transfer moves the
  recordings and the display settings.

  Verified: on an emulator only, through Android's local test transport; a transfer to a second device
  not yet tried.
- [keep-data-on-uninstall] **Uninstalling the app offers to keep its data, from Android 15** (decision
  `0088`). The operating system's uninstall dialog shows Keep app data, unticked, and the recordings kept
  are there when the app is installed again with the same key, which Android then counts as an update.
  On Android 13 and 14 it is not offered: installing again there counts as a new install, and Android
  clears a new install's data before restoring its cloud backup (AOSP, android13-release and
  android14-release).

  Verified: on an API 37 emulator with a backup to restore; on the test phone, 2026-12-08, One UI's own
  dialog for the copy of the app in Dual Messenger, "Delete this app clone?", with "Keep app data"
  unticked, cancelled.

## Next

Behaviour chosen for the next version but not yet built. Nothing is: every rule above is built. What
might come next is in `docs/ideas.md`, and work known to be outstanding in `docs/backlog.md`.
