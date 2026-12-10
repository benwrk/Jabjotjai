---
number: 0130
title: "Every dropout starts the monitor's least arrival delay afresh, so a new run of the sensor's clock is placed by its own frames"
status: Accepted
component: app
area: ui
date: 2026-12-10
---

# 0130 — Every dropout starts the monitor's least arrival delay afresh, so a new run of the sensor's clock is placed by its own frames

Amends: `0034`

## Context

The sweep places each waveform's samples on the device's clock by the least delay between a frame's
last sample and its arrival over the last 30 s (`ArrivalDelay`, decision `0034`). The monitor told a
new run of the sensor's clock only by its times going back: then `SampleSeries` dropped the samples
before, `SensorGaps` kept no gap across, and `ArrivalDelay` dropped the delays measured against the old
run (`MonitorModel.kt`).

An H10's clock starts again from its default whenever the sensor shuts down (`docs/raw-format.md`,
"Three clocks"), so a sensor that had been on for less time than it then takes to send again starts
its new run later than the old one had got to. Its times then run on across each stream's dropout, by
less than the device's clocks do, and nothing it sends says that it started again.

Seen on an emulator with the fake sensor (`FakeSensor.restartClock`), in a run of
`RecordingWithFakeSensorTest.aSensorClockThatStartsAgainAndRunsOnPastWhereItHadGotIsWrittenAsSentAndItsDropoutCountedOnce`
on 2026-12-09 that also checked the monitor: the clock started again 1 s before Start, the last ECG
sample before the dropout was timed 2.26 s from the default, and the first after it, once the clock had
started again, 5.50 s. Across ECG's dropout the device's clocks moved 6.17 s and the sensor's 3.24 s.
Read whole by `MonitorModel`, the new run was placed by the old run's least delay, 2.37 s shorter than
its own, so the sweep's cursor stood 1.37 s ahead of the newest sample as it arrived, where on one run
it is under a second behind it. By the code, it stays that far ahead until the old run's delays leave
the 30 s, so the newest stretch of the trace is drawn short of it, as if not yet received.

Rare: the sensor must have run, from waking on the strap to its last frame, for less time than it then
takes to send after waking again, as when the strap is put on and taken off again within seconds while
it is adjusted. Two gaps in the recordings examined had only 2.2 s of ECG after them
(`docs/observations/the-h10s-ecg-starts-far-above-its-baseline-on-a-new-connection.md`). It shows on
the monitor only; the file holds what was sent, and the dropout is counted once and marked where it
was.

Since raw schema 4.0 the monitor learns of each stream's dropout as the stream comes back, from
`DropoutTracker`'s `onStreamBack` (decision `0127`), before the frame that brings it back is taken in.

## Options

- **A dropout whose sensor-time span falls short of its receive-time span** by more than its first
  frame's own span and a margin starts a new run, as times going back do. Across a dropout the sensor
  stays on through, the two differ by that span and by how much later the first frame after came
  through than the last before: 0.56 s in `20261128T121407Z-ea1f`. After a restart they differ by as
  long as the sensor had been on as well.
- **Every dropout starts the least delay afresh**, with no margin: the new run is placed by its own
  frames whatever its clock did, while the old run's samples stay.
- **Every dropout clears what was drawn before it** and the delays.
- **Leave it**.

## Decision

**At every dropout of the ECG or the accelerometer stream, as the stream comes back, the monitor's
least arrival delay for that stream starts afresh** (`MonitorModel.streamBack`): its frames from there
on are placed on the device's clock by their own delays alone, whatever the sensor's clock did. The
samples before the dropout stay, drawn where their times put them, with the dropout's gap between.
Each stream's delays start afresh at its own dropout only, so one stream failing alone leaves the
others' as they were.

**Not at a run of frames lost while connected** (decision `0126`): the sensor stays connected through
one, so by Polar's conditions it does not shut down, and its clock runs on (`docs/raw-format.md`,
"Three clocks"); the delays measured before it still place the frames after.

Times going back still drop the samples, the gaps and the delays before them, as before.

## Rejected

**Telling a restart by the dropout's two spans**: the margin is a guess at how much later one frame can
come through than another, not measured, and a first frame after a reconnection held up for longer than
the margin would be taken for a restart, clearing the trace before the dropout as well as the delays.

**Clearing what was drawn before every dropout**: exact, but the stretch before each dropout would
leave the sweep as soon as the sensor is back, where it is the context someone looks at right after a
reconnection.

**Leaving it**: rare, brief and on screen only, but while it lasts, up to 30 s, the newest samples are
drawn short of the cursor, as if not yet received.

## Consequences

- After a dropout the sensor stayed on through, the cursor is placed by fewer frames for a while, as at
  a segment's start: placed by the quickest frame since rather than of the last 30 s, it can run a
  little further behind the newest sample until a quick frame comes through. It is never placed ahead
  of a sample's arrival.
- After a restart whose times ran on, the old run's samples are drawn too near the new run, by about as
  long as the sensor had been on, for as long as the trace shows them. Nothing places one run against
  the other.
- Main's ECG strip (`EcgTail`) places itself by its newest frame's own arrival, not by the least delay,
  so this does not touch it; it still keeps the old run's samples for its first few seconds after such
  a restart.
- Derived output stamped through a map from the sensor's clock (decision `0108`) stops at every dropout
  of the stream it reads, as `0108` has it, which gives the same answer for the map.

## Evidence

- `MonitorModelTest.aDropoutStartsTheLeastDelayAfreshSoANewRunOfTheSensorsClockIsPlacedByItsOwnFrames`
  and `aDropoutOfOneWaveformStartsOnlyItsOwnDelaysAfresh` fail on the code before this change, which
  placed the frames after the dropout by the 100 ns and 10 ns delays measured before it;
  `framesLostWhileConnectedLeaveTheLeastDelayAsItWas` holds the delays across a hole.
- On an API 37 emulator (`CE2A.260420.051.A3`) with the fake sensor on 2026-12-10, every test of
  `RecordingWithFakeSensorTest` passed, among them
  `aSensorClockThatStartsAgainAndRunsOnPastWhereItHadGotIsWrittenAsSentAndItsDropoutCountedOnce`, which
  now checks that the monitor keeps the old run's samples and the dropout's gap and places the new run
  by its own frames, its cursor behind the newest sample. With the delays not started afresh at the
  dropout, that test failed there: the newest ECG sample was placed 2.61 s earlier than its own frames
  place it.
