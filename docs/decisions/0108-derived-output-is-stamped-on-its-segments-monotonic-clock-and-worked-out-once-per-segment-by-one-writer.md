---
number: 0108
title: "Derived output is stamped on its segment's monotonic clock and worked out once per segment by one writer"
status: Accepted
component: app
area: storage
date: 2026-12-09
---

# 0108 — Derived output is stamped on its segment's monotonic clock and worked out once per segment by one writer

Resolves: `0034`

Written by an agent from the backlog's "Choose the time base for derived output before the first
detector", with nothing in the app changed, and proposed until it was accepted. What is still to be
chosen is under Open. Accepted, it answers the question decision `0034` leaves open.

## Context

No derived output is kept yet. The first detector, the R-peak detector the beep and the heart's flash
are to follow (decision `0009`, `docs/ideas.md`), will write an overlay beside its segment
(decision `0087`) that "references raw by time" (`AGENTS.md`). Which time has not been decided.

### The clocks, and where each breaks

`docs/raw-format.md`, "Three clocks", defines the three and carries the receipts for what Android's and
Polar's documentation say of them.

- **`t_ns`, the sensor's clock**, stamps each ECG and accelerometer sample. By Polar's documentation an
  H10 whose time was never set starts again from 2019-01-01 whenever it shuts down, which takes it being
  off the strap with no connection, "within a minute"; another app could set it. So within a segment it
  can go back only across a dropout. Once back, it can count up through values it gave before, so
  `t_ns` alone does not name a moment, even within one segment. It ran on across the one reconnection
  in the reference recordings (`docs/raw-format.md`), and across the one interruption among them, the
  update between `1.2/20261127T131351Z-3af1` and `20261127T131715Z-5794`: from the last ECG frame of
  one to the first of the next, `mono_ns` and `wall_ms` moved 180.668 s and `t_ns`, last sample to last
  sample, 180.702 s (read 2026-12-09). Whether it runs on across a restart of the device has not been
  seen. Heart-rate records carry no sensor time at all (`docs/raw-format.md`, `hr`). In the treadmill
  run the sensor's clock ran 34 ppm fast against the device's monotonic clock
  (`docs/observations/the-treadmill-run-of-28-november.md`), about 1.2 s in ten hours, so a map between
  the two has to follow drift.
- **`mono_ns`, the device's monotonic clock**, stamps the receipt of every record. It counts from the
  device's start-up, so it starts again at a restart, which also ends the segment: in
  `docs/observations/the-0.13-build-on-the-test-phone.md`, "A restart during a recording", the segment
  had no `end` record and a new one continued it. So it runs unbroken through every segment, and the
  segments of one start-up share it.
- **`wall_ms`, the device's wall clock**, stamps receipt too, and jumps when the device's clock is set
  (`docs/raw-format.md`). `docs/wont-fix.md` allows for it being wrong just after a start-up, before
  network time arrives; how far a correction moves it has not been measured (decision `0089`). It is
  the clock outside records are on: a watch's FIT file lines up with a recording to the second
  (`docs/observations/the-gym-session-of-8-december-against-the-watch.md`).

### The mappings as built, each written where a screen needed it

- **A record to the device's clocks**: `RawRecord.timeMonoNs` (`monitor/CaptureTimeline.kt`), a private
  copy of it, `RawRecord.latestNs` (`recordings/Dropouts.kt`), and `RawRecord.receivedAt`
  (`raw/RawReader.kt`), which gives both clocks and none for a header or a gap.
- **Monotonic to wall**, by the segment's header stamp: `wallMsAt` (`ui/monitor/MonitorScreen.kt`,
  private), and inline in `NotificationContent.of`; by the clocks as they read now, a local `wallMsAt`
  in `CaptureService.sayWhenNothingIsReceived`. With one anchor per segment, a clock set during it moves
  no time shown.
- **The sensor's clock to the device's**: `ArrivalDelay.timing` (`monitor/MonitorModel.kt`), the least
  arrival delay over the last 30 s, dropped when `t_ns` goes back (decision `0034`); on to the wall
  clock, `sensorMonoNs` and `sensorWallMs` (`monitor/WaveReadout.kt`).
- **RR intervals to beat times** on the monotonic clock: `BeatSchedule.accept`
  (`monitor/BeatSchedule.kt`, decision `0009`).
- **A segment onto its recording**: `clockShiftNs` (`monitor/EarlierTrends.kt`) places an earlier
  segment on a later one's monotonic clock, and takes their wall-minus-monotonic offsets differing by
  over 60 s for a restart (decision `0089`). The monitor's recording clock is its last segment's
  (`Viewing` in `MonitorViewModel.kt`, `readSegments` in `EarlierTrends.kt`). Main's length and
  interruptions are on the wall clock instead (`Recording.durationMs` and `interruptedMs`,
  `recordings/RecordingIndex.kt`), so a clock set between two segments puts the two at odds.

`BeatSchedule` and `ArrivalDelay` live in `MonitorModel`, and each reader makes its own, so what they
work out depends on where the reader started. The backlog entry quotes beats placed from a file's first
line and from 10 s back differing by up to 129 ms, and a reader from the first line still 1.2 s late
some 500 s after a made-up stall (review of 2026-12-05). `ArrivalDelay`'s 30 s starts empty in each
reader too. A detector written there would be one implementation with several answers.

### What a clock for derived output has to do

- **Name a moment for good**, from its segment's own file, so one writer can work it out once.
- **Be heard**: the beep sounds beats on the device's monotonic clock as it runs now (`beepAtBeats`,
  `monitor/BeatBeeps.kt`), the past moved onto it by `replayBeatsOnRealClock` (`RecordingPlayer.kt`),
  and passes over a beat noticed more than 150 ms late (`LATE_BEEP_NS`).
- **Be drawn**: the sweep draws the waveforms by `t_ns` (`TraceSnapshot`); the timeline, the playhead,
  the dropouts and the heart-rate and RR rows by `mono_ns`, on the recording's clock.
- **Be lined up with outside records**, on UTC: a FIT file's pace and laps (`docs/ideas.md`, "A watch's
  record of the same workout on the recording's timeline").

## The options

How each is carried across each kind of break, or stops at it:

| Break                                  | A: `t_ns`, per stretch of the sensor staying on                  | B: `mono_ns`, per segment           | C: `wall_ms`                     | D: one timeline for the recording                                   |
| -------------------------------------- | ---------------------------------------------------------------- | ----------------------------------- | -------------------------------- | ------------------------------------------------------------------- |
| Dropout, the sensor stays on           | Runs on                                                          | Runs on                             | Runs on                          | Runs on                                                             |
| Dropout, the sensor shuts down         | Stops: a new stretch, whose values can repeat earlier ones       | Runs on                             | Runs on                          | Runs on                                                             |
| The device's clock is set              | Untouched                                                        | Untouched                           | Stops: jumps, either way         | Untouched in a segment; between two, a set over 60 s reads as a restart |
| Interruption within one start-up       | Runs on if the sensor stayed on, else stops; its values against `mono_ns` say which | Runs on: one clock                  | Runs on                          | Exact: `clockShiftNs` gives 0                                       |
| Interruption across a restart          | As above, by Polar's conditions; not seen                        | Stops, between two files            | Runs on, perhaps wrong at first  | Carried by `clockShiftNs`'s guess                                   |
| Records with no sensor time (`hr`, events) | Placed only through a waveform stream's map, and not at all while those are missing | Every record has it   | Every record but `gap`           | As B                                                                |

**A, the sensor's clock, per stretch of it staying on.** A stamp names its sample exactly, with no
map's error in it, and markers on the ECG are drawn where the sweep draws by `t_ns`. Against it: a
stamp needs a stretch number beside it, since values repeat after the sensor shuts down; the sensor's
own beats, its RR intervals and anything from them have no sensor time, and reach it only through an
ECG or accelerometer stream's map, which a stream missing alone (decision `0078`) leaves them
without. **The beep** would map every beat back onto the device's clock to sound it, live and past.
**The monitor** would map every stamp for the timeline, the playhead and the rows.

**B, the device's monotonic clock, per segment.** The only clock that runs unbroken through a
segment and stamps every record, heart rate included; its one break, a restart, falls between two
files, never inside one. **The beep** sounds a stamp as it is, and the past through `clockShiftNs` and
`replayBeatsOnRealClock` as now. **The monitor** places it on the timeline, the playhead and the rows
as it places everything else. Against it: anything found in the samples is stamped by mapping its
`t_ns` onto the monotonic clock, so the stamp carries that map's error and would change if the map
did. Keeping the sample's `t_ns` beside the stamp, as delivered, names the sample exactly all the
same, lets a marker on the ECG be drawn by it, and lets a better map place it again.

**C, the device's wall clock.** Lined up with outside records and with what the user reads. But it
jumps, so a stamp can repeat a moment or leave a hole, and a writer that ignored the records' own
`wall_ms` for the header's stamp plus `mono_ns` would be writing B in other units. **The beep** and
**the monitor** would both map it back onto the monotonic clock. Lining up with outside records is had
from B already, by the segment's header stamp, as the screens show times now.

**D, one timeline for the recording**, as the monitor's playhead runs on. A stamp in it depends on
files other than its segment's: on the segment chosen for its clock, the last as built, which
changes at every resume, or the first, which every earlier file must then be present to reach (`EarlierChain`'s
`brokenAt`); and on `clockShiftNs`'s 60 s guess, which every stamp would keep for good, so replacing
the guess, by a count of start-ups in the header (decision `0089`) or by the sensor's clock running on
across an interruption, would leave every overlay written before it wrong. **The beep** and **the
monitor** would use it as they use B once placed.

### What "worked out once per segment, from its first line, by one writer" needs

- **One module of mappings in `raw`**: a record to the device's clocks, monotonic to wall by the
  segment's header stamp, the sensor's clock to the monotonic one per stretch, and a segment onto its
  recording, replacing those listed above, with tests on the reference recordings, the 1.2 pair across
  its interruption among them.
- **The map from the sensor's clock to the monotonic one as derived output itself**, worked out by the
  same writer from the stretch's first frame and kept with a version, so every screen, the sweep
  included, places sensor time by one map rather than each reader's `ArrivalDelay`.
- **A writer per segment that reads it from its first line**: while it is captured, a reader tailing the
  file in the capture service, off the raw write path, as the capture service's own reader already
  reads the running segment from its first line (backlog entry); for a finished segment that has no
  overlay, or a detector's new version, the same code run once in the background.
- **The overlay as its segment's file is**: `<segment>.<kind>.jsonl` beside it (decision `0087`),
  appended and written through, a torn last line left alone, its header naming the detector and the
  map, each with its version, and saying how far into the segment it has been worked out, so a reader
  can tell no beat from not yet worked out (`AGENTS.md`, "A failure never becomes the value that means
  nothing").
- **The same answer after the process is killed part-way**: either the segment read again from its
  first line, appending only past the overlay's last complete line, about 5 s for an 8.5-hour file of
  313 MB at the 60 to 70 MB a second measured on the test phone (`EarlierTrends.kt`), or the writer's
  state written into the overlay as it goes. A test runs a detector over a reference recording whole and again
  stopped and resumed at several places, and compares the files byte for byte.
- **Nothing carried across a break**: the writer starts afresh at the segment's start, at every gap of
  the stream it reads (`gap`, `dropout` from schema 3.0, decision `0079`), at every step back of
  `t_ns`, and leaves out stretches without skin contact (decision `0072`), writing a line at each so
  that no reader joins across one.
- **Screens and the beep only read it**: no detector in `MonitorModel`. Live tails the overlay as it
  tails the raw file; the past reads it by time.
- **The live beep**, for an R-peak: one is known only once its ECG frame has arrived and the detector
  has seen the samples after it. Every ECG frame in the reference recordings holds 73 samples, about
  0.56 s at 130 Hz (read 2026-12-09), so a stamp at the R wave is mostly past when it is found, beyond
  the 150 ms `beepAtBeats` allows. This holds whichever clock is chosen. How late detection comes is
  not measured.

## Decision

Proposed:

- **Derived output is stamped on its segment's monotonic clock (`mono_ns`)**, in the overlay beside
  the segment, never on a clock that spans segments. Output found in the samples also keeps the `t_ns`
  of the sample it was found at, as delivered.
- **The map from the sensor's clock to the segment's monotonic clock is derived output too**, worked out
  once per stretch of the sensor staying on, versioned, and the one every screen places sensor time by.
- **Derived output stops at every break**: a gap of the stream it reads, a step back of `t_ns`, the
  segment's end. Placing segments on a recording's one timeline stays the reader's, at read time, by
  `clockShiftNs` as built, so a better guess at a restart changes no file.
- **Each overlay is worked out once per segment, from its first line, by one writer**, as set out
  above, which screens and the beep only read.

Why: the monotonic clock is the one that runs unbroken through a segment and stamps every record; a
segment is the unit an overlay is kept beside and worked out over, so the clock's only break falls
where the overlay's file ends anyway. The beep, the flash, the timeline, the playhead, the dropouts and
the rows already run on it, so a stamp on it needs no new mapping to be heard or shown. The sensor's
clock names a sample better, which keeping its `t_ns` beside the stamp gives at the cost of one field,
but it repeats after the sensor shuts down and is missing from the heart-rate records.

## Rejected

**A, the sensor's clock, as the stamp**: values repeat once the sensor shuts down, heart-rate output
has none, and every stamp would be mapped again to be heard or placed on the timeline. Kept beside the
stamp instead.

**C, the wall clock**: it jumps, and what it gives, lining up with outside records, comes from the
monotonic clock and the segment's header stamp.

**D, one timeline for the recording**: a segment's overlay would depend on other files and on a guess
at restarts, and could not be worked out from that segment alone.

**Carrying a clock across its breaks**, such as joining stretches of the sensor's clock by its drift
across a dropout: it is stitching across a gap, which `AGENTS.md` forbids.

**Leaving each screen to work out its own**, as now: answers that change with where reading started
(Context).

## Consequences

- Once accepted: decision `0034` gains `Resolved by: 0108` and this entry `Resolves: 0034`; the
  backlog entry becomes the work, the mappings moved into one module in `raw` once schema 3.0 is in.
- Testing a step back of `t_ns` needs the fake sensor whose clock starts again on cue
  (`FakeSensor.restartClock`, which `RecordingWithFakeSensorTest` uses).
- The sensor's clock running on across an interruption, as across the 1.2 pair's, could witness a
  restart's shift better than the wall clock does, where the sensor stayed on; under this proposal
  that changes `clockShiftNs` and no file.
- **In place**: one module in `raw`, `TimeBase.kt`, holds three of the mappings listed under "The
  mappings as built", and every reader uses it, with nothing any of them works out changed. A record to
  the device's clocks: `timeMonoNs`, from `CaptureTimeline.kt`, which the dropout code's copy
  (`latestNs`) gave way to, and `receivedAt`, from `RawReader.kt`. A segment's times onto another's
  clock: `clockShiftNs` and `shiftedBy`, from `EarlierTrends.kt`. The sensor's clock onto the
  monotonic one: `ArrivalDelay`, from `MonitorModel.kt`, which its reader starts afresh at a segment's
  start and at every dropout of its stream (decision `0130`), so the map holds per stretch of the
  sensor's clock as derived output's must; the sweep's `FrameTiming`, and `sensorMonoNs` and
  `sensorWallMs` that apply it, stay in `monitor`. Monotonic to wall and the RR intervals to beat times
  stay where they were (below). `TimeBaseTest` checks them on the reference recordings of
  every schema: every record's times against its line, every record moved onto another clock, the 1.2
  pair across its interruption and as if the device had restarted between, and each waveform's map
  against the least delay worked out again over every frame of its stretch. A line's time read from its
  text undecoded (`monoNsOf`) stays beside the other readings of a line's text in `RecordType.kt`;
  `ReferenceRecordingsTest` checks it gives what `timeMonoNs` gives on every line kept.
- **What the first detector must still do**, none of it built:
  - The writer: one per segment, reading it from its first line, as a reader tailing the file in the
    capture service off the raw write path while it is captured, and the same code run once in the
    background for a finished segment or a detector's new version; its overlay as set out above, with
    a header naming the detector and the map with their versions and how far it has got, a line at
    every break, and the same answer after the process is killed part-way. Screens and the beep then
    only read it.
  - The map from the sensor's clock as derived output, worked out by that writer and versioned, so
    every screen places sensor time by one map. Each `MonitorModel` still runs an `ArrivalDelay` of
    its own, which starts empty where its reader starts, so what it places depends on where reading
    started (Context).
  - Monotonic to wall by the segment's header stamp, still written in three places: `wallMsAt` in
    `ui/monitor/MonitorScreen.kt`, `NotificationContent.of`, and `sensorWallMs` in
    `monitor/WaveReadout.kt`, with `CaptureService.sayWhenNothingIsReceived` mapping by the clocks as
    they read now. The first two round a moment before the header's stamp toward zero and
    `sensorWallMs` rounds it down, so one mapping for all three moves a time shown by up to 1 ms; it was
    left out of the module rather than change what any screen shows.
  - The questions under Open, among them whether the sensor's own beats (`BeatSchedule`, still in
    `MonitorModel`, each reader placing them its own way) become the first overlay.

## Open

- **The stamp's clock**: the device's monotonic clock with the sample's `t_ns` beside it, as proposed,
  or the sensor's clock with a stretch number as the stamp and `mono_ns` beside it.
- **The map from the sensor's clock**: the least delay over the last 30 s, as the sweep has it (decision
  `0034`), or a fit that follows the drift more closely. Either has to work from what came before, as
  the live writer does, or live and written output would differ.
- **The live beep for an R-peak**: sounded when it is found, later than its stamp by the detector's
  delay, or the live screen held back so the screen and the beep both play the stamp. Decision `0009`
  already accepts a beat sounded late after a late report.
- **The sensor's own beats** (`BeatSchedule`): made the first overlay now, so the beep has one answer
  before the R-peak detector exists, or left in `MonitorModel` until that detector replaces them.
- **After the process is killed part-way**: read the segment again from its first line, or write the
  writer's state into the overlay.
- **A finished segment without an overlay**: worked out when it is viewed or in the background, and
  what the screens show until it is.
- **Main's length and interruptions**: kept on the wall clock, or placed as the monitor's timeline is,
  so the two agree after the device's clock is set.
