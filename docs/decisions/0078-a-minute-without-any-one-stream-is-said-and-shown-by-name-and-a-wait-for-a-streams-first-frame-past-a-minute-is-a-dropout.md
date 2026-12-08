---
number: 0078
title: 'A minute without any one stream is said and shown by name, and a wait for a stream''s first frame past a minute is a dropout'
status: Accepted
component: app
area: capture
date: 2026-12-08
---

# 0078 — A minute without any one stream is said and shown by name, and a wait for a stream's first frame past a minute is a dropout

Amends: `0052`, `0064`, `0071`
Resolves: `0064`
Amended by: `0095`

## Context

Decision `0064` made the count on the monitor, in the notification and on Main's card the recording's
dropouts, and had a recording say what they lost. It left open:

- whether a silence that ends by itself (`stream_silent` to `stream_heard`) counts as time not
  recorded, which decision `0028` says is not a gap;
- whether the wait for a recording's first frame after Start counts as time not recorded, as it did
  after a resume, where `0064` ended an interruption at the resumed segment's first frame;
- whether a stream that never delivers in a segment while another does counts: a resumed segment
  whose heart rate comes back while its ECG stays unavailable for hours said an interruption of a few
  seconds and no dropout, since a gap opens only for a stream that has delivered
  (`SegmentCapture.openGap`);
- its words, "Dropouts" and "dropped out 2 times".

The heard notice of decisions `0052`, `0071` and `0072` went by frames of any kind: it came once
nothing at all had been received for a minute, or the sensor had reported no skin contact for one. A
recording whose ECG stopped while its heart rate went on was never said, and on the screens its ECG
row went blank with nothing to say why.

How long a segment waits for its first frames, in the recordings kept outside the repository, over 80
segments started fresh and 109 resumed: after a normal start the first ECG came at a median of 6.4 s,
and in the slowest tenth at 16 to 25 s, with heart rate at about 5 s; after a resume, at a median of
8.8 s.

## Decision

- **A stream is missing once it has delivered nothing for a minute**: no ECG, accelerometer or
  heart-rate frame, counted from its last frame in the segment, or from the segment's start if it has
  delivered none there. The same minute holds everywhere, for the notice, the screens and the count:
  the minute decision `0071` chose for the notice.
- **The heard notice names the streams missing**, as "No ECG since 18:55" or "No ECG or motion since
  18:55", saying which streams are still recorded. With all three missing it is the notice that
  nothing is received, as before. Of the notices whose cause holds, nothing received, no skin contact
  or streams missing, one is said at a time, the one whose cause began first, as decision `0072` built
  it, and it keeps its words until none holds.
- **The screens show which stream is missing**, in the same words, while the running recording is
  shown live: on Main's card, in amber with what the recording lost; on the notification's second line,
  before its readings; and across the middle of the monitor's chart in amber, as it says that the
  recording waits for its sensor. Not while the recording waits for its sensor or the device's
  Bluetooth is off, which the same places already say in place of the readings.
- **The screens keep the words "Dropouts" and "dropped out 2 times".** The raw format's own names
  follow in its next major version (decision `0079`).
- **A silence that ends by itself is not time not recorded**, as decision `0028` has it: it is neither
  counted nor drawn on the timeline. A minute of it is still said, since the notice goes by frames.
- **The wait for a stream's first frame in a segment counts in full once it passes a minute**, after
  Start as after a resume: from the segment's start to the stream's first frame, or to the segment's
  end if none comes. A shorter wait does not count. A stream that never delivers while another does is
  a dropout of that stream, counted as `0064` counts any, so ECG that never comes while heart rate does
  is one dropout of ECG, from the segment's start. It is counted once the minute has passed, which is
  when it is known.
- **An interruption ends at the resumed segment's start again**, in place of `0064`'s "until the
  resumed segment's first frame", so a resume's wait counts as a start's does: in full as a dropout
  once past a minute, not at all under it.

What follows from it, chosen in building it:

- **A wait for every stream at once is a dropout too**, as a wait for one stream is, so a sensor asleep
  at Start for two minutes reads "dropped out 1 time, 2m not recorded". The app is capturing while it
  waits, and an interruption is the app stopped, so the dropouts are the one place a recording says
  such time was not recorded.
- **The count, the time lost and the timeline's gaps come from one implementation**, `DropoutTracker`.
  The timeline followed the gap records by its own copy of the same rules (`SegmentIndex.noteDropouts`),
  which this rule would have had to be added to as well; the timeline now draws the dropouts the
  tracker counts (decision `0077`).
- **A wait that has passed its minute is counted at once**, though no line has been written since, as
  while a sensor is asleep: the count on the monitor, the notification and Main's card, and the
  timeline, take it from the time they are drawn at, live and in the past alike.
- **The screens name a missing stream only at live.** In the running recording's past and in the
  viewer, the count and the timeline show it.
- **The notice's words for streams missing**: "No ECG since 18:55" over "Still recording motion and
  heart rate. Check the sensor, or stop the recording."
- **Every finished segment's dropouts are counted again**, once, as the counting rules changed
  (`DropoutCounts.VERSION`).

## Rejected

**Counting every wait for a first frame, however short**, as `0064` counted a resume's. A normal start's
first ECG comes at a median of 6.4 s, so nearly every recording would say it dropped out.

**Counting only the part of a wait after its minute.** The minute before it was not recorded either.

**A threshold of its own for the first frame**, such as the slowest tenth's 25 s. One minute everywhere
is one thing to know, and it is longer than every normal start in the recordings kept.

**Counting a long wait after a resume as part of the interruption.** An interruption is the app stopped
between two segments (`AGENTS.md`, "Words"); while it waits for its sensor the app is capturing, as at
Start.

**Counting a silence as time not recorded.** It can end with every sample arriving late (decision
`0028`); whether samples were lost is read from the sensor timestamps either side.

**Saying only that nothing at all is received**, as before. A stream missing for hours while the others
come went unsaid.

## Consequences

- `docs/spec.md` 0.13 gains the items this changes, and marks 0.13 items 1, 49, 50, 51 and 54.
- An interruption reads shorter: in the repository's reference pair (`raw-reference/1.2/`, `3af1` and
  `5794`), 173,939 ms in place of 178,608 ms, the 4.7 s the resumed segment waited for its first frame
  no longer counted.
- A segment in which the sensor sent nothing for over a minute is a dropout from its start, such as
  `raw-reference/1.0/20261127T100423Z-3cf1.jsonl`, which waited 3 minutes for a sensor that never
  came.
- `docs/raw-format.md`'s note that nothing marks the wait for a segment's first frame says how the app
  counts it now.

## Open

- The notice's and the screens' words for a missing stream, to judge on the test phone.
