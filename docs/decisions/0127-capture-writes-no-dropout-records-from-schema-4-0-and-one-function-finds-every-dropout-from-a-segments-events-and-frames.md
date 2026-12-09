---
number: 0127
title: "Capture writes no dropout records from schema 4.0, and one function finds every dropout from a segment's events and frames"
status: Accepted
component: app
area: storage
date: 2026-12-10
---

# 0127 — Capture writes no dropout records from schema 4.0, and one function finds every dropout from a segment's events and frames

Amends: `0004`
Resolves: `0126`

## Context

Since schema 1.0 capture has written a `gap` record, `dropout` from 3.0 (decision `0079`), for each
stream the connection or a stream failing took, when the stream resumed, and listed those still open in
the `end` record (decision `0004`: "A disconnect or stream error becomes a `gap` record, written when
the stream resumes"). The readers never needed them to find a dropout: `DropoutTracker`, which every
count, the timeline and the monitor follow, already began a dropout at the `disconnected` or
`stream_error` event and ended it at the stream's next frame, and read a record only to place a dropout
whose start it had not read and to count one whose event it could not read. The monitor drew the
waveforms' gaps and broke the heart-rate trend from the records alone. Since decision `0126` the readers
also find, with no record, the whole frames the sensor lost while connected.

`0126` left open whether capture keeps writing the records, with the evidence: worked out from the
events and frames alone, by the rule capture writes them by, every one of the 45 records in the 203
segments kept outside the repository on 9 December (schemas 1.0 to 2.1, apps 0.7.0 to 0.12.0) matched in
every field, as did the open ones of all 84 `end` records and the 9 records and 6 open ones of the
reference recordings (`DerivedDropoutsTest`); nothing was derived that had no record; and one segment
with no `end` ended inside a dropout that only the derivation finds. So each record states again what
the events and frames before it already say, and two places, capture and the readers, decide one thing.
`AGENTS.md` asks for one implementation of each detector.

## Decision

- **From schema 4.0 capture writes no `dropout` record, and the `end` record has no `open_dropouts`.**
  Events and frames are written exactly as before. It is a major version: a reader of 3.0 counts its
  dropouts from the records, so it would read a 4.0 file as having none.
- **One function finds every dropout, `DropoutTracker` in the `raw` package**, beside `FrameHoles`,
  from a segment's events and frames: a `disconnected` event takes every stream that has delivered a
  frame in the segment, and a `stream_error` its own stream if that has delivered and is not already
  out; each stream's next frame brings it back; a segment that ends with a stream out ends inside its
  dropout; and frames the sensor lost while connected are found from the frame after them (decision
  `0126`). It is the one place for the count, the time not recorded, the timeline, the monitor's
  waveform gaps and the heart-rate trend's breaks, and for every schema: the `dropout` and `gap`
  records and the `open_dropouts` and `open_gaps` that files of schemas 1.0 to 3.0 hold are passed over
  as they are read, never used, and those files keep them on disk.
- **Capture needs none of it at run time.** The silence watch and the reconnection for a stream
  missing or failing keep their own state, which never read the open dropouts. The notification's
  count, like the monitor's and Main's card's, was already the capture service's reader tailing the
  file through `DropoutTracker` (`AGENTS.md`, "Live is a reader tailing the raw file"), so it counts
  what has been written, as it did.

How it is built, choices made in building it that the owner may revisit:

- **One stream's dropout is a `StreamDropout`**, with the fields a `dropout` record had, which
  `DropoutTracker` reports as each stream comes back: the monitor draws the gap of an ECG or
  accelerometer one, and breaks the heart rate's beats, last RR interval and trend at a heart-rate one,
  as it did at the record.
- **A record of a type an older schema had and 4.0 has not is read as `RawLine.Retired`**, beside
  `Unknown` and `Malformed`: told apart from a type the build does not know, passed over by every
  reader as an unknown type is, and never taken for a damaged line.
- **The streams out are kept with where each went out** in the state the timeline notes at each change
  (`DropoutState.open`), so a reader starting part-way through a file, as the monitor's past reader does,
  ends a dropout begun before it at the same place as one reading the whole file, as the record's
  `from_mono_ns` let it before.
- **`DropoutTracker`, its state and its constants moved from the `recordings` package to `raw`**, so
  the format's package, which depends on no other, holds the one place its dropouts are found;
  `recordings` keeps counting files and keeping their counts.
- **`DropoutCounts.VERSION` moves to 4**, so every kept count is worked out again once, without the
  records.

## Evidence

- **The app's own function finds what the records said.** In every reference recording of schemas 1.2,
  2.1 and 3.0, the 9 records and the 6 open ones of `end` records, every field and in the same order
  (`DerivedDropoutsTest`, the evidence of `0126` now run on the app's code). In 4.0 files the app wrote
  on an emulator with the fake sensor, through a disconnection, Bluetooth switched off and on and off
  again at Stop, streams failing alone and just before a disconnection, and the sensor's clock starting
  again during a dropout, it finds what a 3.0 build wrote, by the rule worked out in the test apart from
  the app's code, and the files hold no record (`RecordingWithFakeSensorTest`; the 57 instrumented tests
  of capture and the 15 of the recordings' screens passed on an API 37 emulator at commit `38a525d`). So
  it does in the 4.0 reference recording, one of those files (`DerivedDropoutsTest`). The dropouts counted,
  the time not recorded, the timeline's stretches, the monitor's waveform gaps and the heart-rate
  breaks of every reference recording are as they were (`ReferenceRecordingsTest`, `SegmentIndexTest`,
  `DropoutsTest`, their assertions on those recordings unchanged). Broken once, a `stream_error` taking
  out every stream as a disconnection does, 10 tests on the JVM failed: the comparison with every
  reference recording's records, the dropouts of the 1.2 and 2.1 recordings, the count of the 2.1
  recording read line by line, the monitor's beats and heart-rate breaks, a rewound reader's count,
  and those of capture's own files.
- **Three faults in the counting of `0126`, found by a review of the code this moved, are fixed with
  it**, each kept as a test that fails without its fix:
  - A waveform frame that does not decode, in a segment the past reader reads moved onto another clock
    after the device started again, was counted on its own clock and the rest on the other: one
    dropout of 3,601 s in a segment moved by an hour. The past reader now moves such a line's time as it
    moves every record's (`MonitorModel.accept`).
  - One frame whose stamps were drawn together, as a digit changed in its first stamp would leave them,
    taught its stream a period two thirds of the true one, and every frame after it read as following a
    hole: one dropout of 30.0 s in 34.1 s of frames. The period is now learned again only from a frame
    the SDK spread back to the stream's frame before it, its first stamp one step after that frame's
    last, as every frame stamped from the one before is (`FrameHoles.periodAfter`).
  - A hole that joined a run of holes later could reach back past the end of the dropout before the
    run, so the time they shared was counted twice: 11.11 s not recorded where the timeline drew
    10.07 s. A run now never starts before the dropout before it ended (`HoleRun`).

## Rejected

**Keep writing them, each reader reading them**, as before. Two places decide one fact, and the
holes, which are found only by readers, already make the records not the whole of it.

**Keep writing them as a check**, readers deriving every dropout and saying where a record differs.
Still two implementations, and a difference would say only that one of them is wrong, which a test
over the recordings kept says without writing anything into every file; `DerivedDropoutsTest` is that
test.

**Stop writing them in schema 3.1, as a minor change.** A 3.0 reader counts from the records and skips
nothing it knows, so it would count no dropout in a 3.1 file: a change an older reader misreads is a
major one (decision `0004`, `docs/rules/raw-format.md`).

**Derive in 4.0 files only, and go on reading the records of older ones.** Two ways of reading one
thing, chosen by the header, where the evidence shows the records of older files say what the
derivation finds.

## Consequences

- `RAW_SCHEMA` is `"4.0"`; `docs/raw-format.md` has a "Schema 4.0" section with the derivation's rules,
  and its notes for a reader say readers find every dropout.
- Finding a dropout rests on the segment's events being readable, in the order capture handled them. A
  damaged `disconnected` or `stream_error` line loses a dropout that a record, had one been written and
  were it readable, would have kept; a damaged frame is still its stream's by what its text tells
  (decision `0126`). In the files kept, no event that opened a dropout was damaged.
- The model has no `dropout` record and no `open_dropouts`; `DropoutRecord` becomes `StreamDropout`,
  which no file holds. `RecordType` has no `DROPOUT`.
- `app/src/test/resources/raw-reference/4.0/` keeps a recording the app wrote on an emulator with the
  fake sensor, Bluetooth switched off and on and off again at Stop, holding no `dropout` record, in
  which the app finds the dropouts a 3.0 build would have written; `RawCodecTest` pins a 4.0 `end`.
- `docs/spec.md` 0.13 item 99 says what changes; the backlog's "Decide whether capture keeps writing
  dropout records" is done.
- `AGENTS.md`'s bullet on dropouts leads with "A dropout is found, never written".
- Decision `0004` gains `Amended by: 0127`, and `0126` `Resolved by: 0127`.

## Undoing it

Nothing stored changes. Capture can write the records again in a later schema; a 4.0 reader would pass
them over as an unknown type, so readers would go on finding the dropouts, and the record would be a
second statement again.

## Open

- **A stream's first frame in a segment still teaches its period with nothing to confirm it**, so a
  damaged stamp in that frame, drawing its stamps together, would make every frame after it read as
  following a hole, as the fault fixed above did from any frame. Not seen in the recordings kept. The
  SDK stamps that frame at the rate the stream was started with, its `settings` event's `rate_hz`,
  which could confirm it.
