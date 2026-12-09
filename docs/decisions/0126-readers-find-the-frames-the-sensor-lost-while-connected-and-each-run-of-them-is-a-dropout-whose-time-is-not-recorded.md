---
number: 0126
title: "Readers find the frames the sensor lost while connected, and each run of them is a dropout whose time is not recorded"
status: Accepted
component: app
area: storage
date: 2026-12-09
---

# 0126 — Readers find the frames the sensor lost while connected, and each run of them is a dropout whose time is not recorded

Amends: `0064`
Resolved by: `0127`

Settled as a backlog question, "Decide whether capture marks a jump in the sensor's ECG timestamps as
a dropout", with its options written out.

## Context

While the sensor stays connected, its ECG and accelerometer streams sometimes lose whole frames, and
nothing in the file marks it. In the 202 segments kept from 27 November to 8 December, 47 ECG frames
in three segments each followed 1 to 9 lost frames, 115 frames and 64.6 s in all, with 1,055
accelerometer frames lost in the same seconds. The heart-rate stream's RR intervals across every one
match the samples' stamps and fall short of their count by the frames lost: samples were lost, and the
sensor's clock did not step. Where they were dropped is not known
(`docs/observations/the-h10s-ecg-loses-whole-frames-while-connected.md`).

SDK 9.0.0 stamps a frame's samples by spreading them evenly back from the frame's own timestamp, its
last sample's, to that of the last frame of the stream it parsed, so the frame after a hole is
stamped across it: its samples, contiguous at the stream's rate, read as steps of 2 to 10 periods,
its first stamped 0.55 s early for each ECG frame lost. The file tells each hole exactly from that
frame alone: of 572,108 ECG frames stamped from the one before, none stepped by between 1.05 and 1.95
periods. But the format left such a jump to "analysis of the raw file" (`docs/raw-format.md`, schema
1.0, `gap`), decision `0064` left "samples lost while a stream stayed connected" out of the count, and
the monitor marked gaps only from `dropout` records, so the screens showed none there, and anything
reading `t_ns` as it is joined across the hole, which `AGENTS.md` forbids.

## Decision

- **Capture is unchanged and writes nothing new; readers find each hole.** One function in `raw`,
  `FrameHoles`, finds the hole before a frame from that frame's own first and last stamps and its
  stream's sample period, and every reader that stops at a dropout stops there too: the count, the
  time not recorded, the timeline and the monitor's waveforms. A frame whose step between samples is
  at least 1.5 times the stream's period follows a hole, from the stamp the SDK spread it back to, the
  last sample before it, to its first sample placed back from its own timestamp at its true spacing.
  The monitor draws that frame's samples so, contiguous up to its own timestamp, and the hole as a
  gap, as a dropout's is; the file keeps the stamps the SDK delivered. It holds for every file already
  written and keeps schema 1.0's "finding those is analysis of the raw file".
- **On screen, each run of holes is a dropout, and its time is in "not recorded"**, in place of
  `0064`'s "Not counted" for samples lost while a stream stayed connected. It is counted in the
  dropout count on the monitor, the notification and Main's card, said in "dropped out N times, …
  not recorded" on Main's rows, the card, the bin and the recording's page, and drawn on the timeline.

How it is built, choices made in building it that the owner may revisit:

- **The stream's period is learned from its first frame in the segment**, which the SDK stamps back
  from its own timestamp at the rate the stream was started with, and learned again only from a frame
  whose step is under two thirds of it. It is kept in the state the count notes at each change
  (`DropoutState`), with the run of holes counted last, so a reader starting part-way through a file,
  as the monitor's past reader does from a place on the timeline, counts what one reading the whole
  file counts.
- **A run is holes in either waveform stream within 2 s of one another on the sensor's clock, or
  whose frames after them came within 2 s of each other.** In the recordings kept, the holes came in
  bursts while frames arrived late and then caught up, ECG's and the accelerometer's interleaved:
  within a burst 0.15 to 1.97 s apart on the sensor's clock, mostly one accelerometer frame's 0.17 s,
  and 2.5 s or more between bursts. Holes are found in the order their frames arrive, and one stream's
  hole can be found after another's later one: in `5946`, an ECG hole lay 2.24 s past the run as
  found so far, and the accelerometer's hole that joins them came after it; its frame had come 0.56 s
  after the one before. A run lost from its first hole's start to its last one's end, the time
  between holes in it included, as a dropout of several streams lasts from the first out to the last
  back.
- **A run starts on the device's clock when the last frame before its first hole was received**, as a
  `dropout` record's `from_mono_ns` does, and lasts as long as on the sensor's clock, one offset
  placing all of it.
- **No dropout starts before the one before it ended**: one that would, a run so placed or a
  disconnection reaching back to a stream that came back early, starts at that end, so no time is lost
  twice, and the timeline, which joins the two, draws as long as was counted.
- **A hole while a dropout recorded is going on is part of that one**, and so is the hole before the
  frame that ends a dropout recorded of its stream, which the SDK spreads back over the dropout when a
  stream resumes on the same connection (decision `0080`).

The app's own counting, run on 2026-12-10 over all 203 segments kept outside the repository (the
runner and its results are kept with them, in `analysis/dropout-derivation/`): one dropout more in
`20261128T121407Z-ea1f`, 3.6 s; one in `20261201T084344Z-5946`, 24.0 s, where none was counted; and
eight more in `20261129T191645Z-e9b0`, 15 in all, 487.7 s not recorded where 289.3 s was said. No other
segment's count or time changed: across all of them 31 dropouts where there were 21, and 31m57s not
recorded where there was 28m11s. The timeline draws as long as was counted in every segment, but in
`e9b0` 11 stretches for its 15 dropouts, where a run met a dropout recorded on the device's clock and
the two are drawn as one.

## Rejected

**Capture writes a dropout record, with a new reason such as `frames_missing`, in schema 4.0.** Schema
1.0's `gap` says such a jump "is not recorded as a gap", and a reader of 3.0 counts every `dropout` as
a stream lost, so it would take a new major for every reader. Files already written would get nothing,
so readers would need to find the holes all the same, and a record would only repeat what the frame
after the hole already tells exactly.

**Capture writes a record of a new type with the same fields, in schema 3.1.** Additive, skipped by a
reader that does not know it, but with the same faults: nothing for the files already written, and a
second statement of a fact the frames make.

**Both: capture writes the record from now on, and the same function finds the holes in files written
before it.** Two places deciding one thing, which can disagree, where `AGENTS.md` asks for one
implementation of each detector.

**Holes' time in "not recorded" but not in the count, or neither, as before.** The first says a
recording lost time without saying how often; the second leaves 64.6 s of ECG lost unsaid, and the
monitor drawing a smeared frame across each hole.

**Each hole a dropout of its own, or holes joined only where they overlap.** In
`20261201T084344Z-5946`, nine stretches of holes in 2.2 s of frames arriving: "dropped out 9 times"
for one burst, where the owner chose a run of holes to count once.

**Each hole placed on the device's clock by its own frame's arrival.** The frames after the holes
arrived in a burst, catching up, each less late than the one before: so placed, `5946`'s holes
overlapped into 9.4 s where 21.2 s of samples were lost. **A run placed by the frame after its first
hole**, its length kept, reached back over frames received before it, as those before a hole came late:
in the reference part, over the end of the wait for the sensor before it, so the timeline drew one
stretch where two dropouts were counted.

## Consequences

- `DropoutCounts.VERSION` moves to 3, so every kept count is worked out again once, newest recording
  first, as Main is next opened.
- A waveform frame that does not decode, as storage could leave one damaged, counts as its stream's by
  what its text tells, in every reader, as the reader that passes frames over undecoded already took
  it: it could otherwise teach one reader a period another never learned.
- `docs/raw-format.md`'s notes for a reader say that readers find the holes, and how. No schema
  changes.
- `docs/spec.md` 0.13 item 98 says what the app does.
- `app/src/test/resources/raw-reference/lost-frames/1.2/` keeps a part of `20261128T121407Z-ea1f`
  around 19:36:45, where ECG lost one frame and the accelerometer 11.
- Decision `0064` gains `Amended by: 0126`.
- `AGENTS.md`'s "A dropout is a record of its own" becomes "A dropout the app sees is a record of its
  own", frames the sensor lost while connected found by readers, by one function: a hole is a dropout
  with no record.

## Undoing it

Nothing stored changes. Undoing the count is a change of code alone: stop passing the frames' stamps
to `DropoutTracker.frame`, and move `DropoutCounts.VERSION` again. The monitor would then draw the
frame after a hole as the SDK stamped it again.

## Open

- **Whether capture keeps writing dropout records at all.** A `dropout` record's fields, its stream,
  its reason, and the last frame before and first frame after it on both clocks, look derivable from
  the file's events and frames, as the holes are. Worked out from the events and frames alone, by the
  rule capture writes them by (a `disconnected` event opening one for every stream that has delivered
  in the segment, a `stream_error` one for its stream, the stream's next frame closing it), over all
  203 segments kept outside the repository on 2026-12-09 (schemas 1.0 to 2.1; none of 3.0), and the
  reference recordings, 3.0's among them:
  - all 45 `gap` records, in 8 segments written by apps 0.7.0 to 0.12.0, matched in every field, and
    each was written just before the frame that closed it; none derived without a record, and no
    record without one derived;
  - the open ones of all 84 `end` records matched, the 3 of `20261130T160236Z-f075` and 83 lists
    empty;
  - of the 119 segments without an `end` record, one, `20261127T135151Z-40d9`, ended inside a dropout,
    which nothing in it records and the derivation finds: ECG and motion failed, then the connection;
  - no frame was stamped by the SDK afresh, as after a reconnection, without a dropout closing at it,
    so no stream started again without an event;
  - the 9 records and 6 open ones of the reference recordings matched too (`DerivedDropoutsTest`).

  So nothing in these files' dropout records was not derivable. What the derivation rests on: the
  events being written and readable, in the order capture handled them; and capture's rule, which apps
  0.1.0 to 0.6.0 and 0.10.0 are not tested on here, as no file of theirs kept holds a dropout. A
  damaged event line would lose a dropout the derivation could not see, where its record, if
  readable, would keep it; a damaged record is already counted from its events (`DropoutTracker`).

  The options: **keep writing them**, as now, each reader reading the records; **stop writing them
  in a new schema**, a 4.0 since a reader of 3.0 would miss every dropout, readers deriving all
  dropouts by one function beside `FrameHoles`, the way the holes are found; or **keep writing them
  but treat them as a cache**, readers deriving dropouts and checking them against the records,
  saying so where they differ.
- **Whether 2 s is the right join for a run of holes**, and whether the time between holes in a run
  counts as not recorded, both chosen in building it.
- **Whether a run of holes that meets a dropout recorded on the device's clock is part of it**, as
  streams out together are, so that the count and the timeline's stretches agree. As built it is a
  dropout of its own, its time not counted twice.
