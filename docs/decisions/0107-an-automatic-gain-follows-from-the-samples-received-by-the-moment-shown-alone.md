---
number: 0107
title: 'An automatic gain follows from the samples received by the moment shown alone'
status: Accepted
component: app
area: ui
date: 2026-12-09
---

# 0107 — An automatic gain follows from the samples received by the moment shown alone

Amended by: `0114`, `0118`

## Context

A waveform's automatic gain (`AutoScale`, `docs/spec.md` 0.1 item 2) steps down as soon as the last
8 s would not fit the row and up only once a larger step has fitted for 8 s, so a trace does not pump
with every beat. The 8 s were timed by the screen's clock, as the screen looked at the trace every
quarter second, and the step it had come to was carried on to whatever it showed next.

On the test phone with the 0.13 build, the owner saw a gap at live redrawn at twice the gain about
7 s into it, the trace before it with it, while replaying the same gap left the gain alone. The
segment was most likely `20261208T115402Z-9553`, whose phone's Bluetooth was off from 19:17:20 to
19:17:48: one of the two gaps in the ECG recorded that day before the backlog had the entry, the other
5 minutes long from 17:57. Run over that segment's ECG as live would have shown it, the old `AutoScale`
stepped down to ×0.25 9.5 s before the gap and up to ×0.5 7.0 s into it in a row 9.3 mm tall, 6.5 s
into it at 9.4 mm and 3.0 s into it at 9.5 mm; at no other height tried, from 5 to 32 mm, did it step
within the gap, nor within the 5-minute one at any (a probe of the raw files, 2026-12-09). How tall the row was on the
phone was not measured, so this is the likeliest cause, not a measured one. In the last second before
the gap, the last 8 s first fitted ×0.5; in a gap no sample comes and the trace stops where it was,
but the screen's clock ran on, and 8 s after that second the step was taken, though nothing after it
had been judged.

Played back, the same moment can come to another step: at another speed the hold lasts another share
of the recording, a jump arrives with the step of wherever the screen was, and in the running
recording's past the REPLAY banner takes the rows' height (`0062`). Which of these the replay on the
test phone met is not known. The banner is enough by itself: it took a fifth of the chart's height on
an emulator held sideways (`0062`), and in a row of 7.4 or 7.5 mm, about 80 % of 9.3, the old
`AutoScale` kept that gap and the minute before it at ×0.25.

## Decision

**A waveform's automatic step is worked out from the samples received by the moment shown and the
row's height alone.** It bins the samples by the whole seconds of the sensor's clock, and takes the
last 8 of them up to the one the newest sample is in, and the last 8 up to each of the 8 seconds
before that, setting aside the two most extreme seconds at each end of each as before. The step is
the smallest any of the nine needs: so it steps down at once, and up only once a larger step has
fitted for 8 seconds. Where one of them has no samples, as in a trace's first 8 seconds or after a gap
of more than 8 s, it allows no more than the ladder's standard step, the one a fixed scale starts at.
The monitor works it out whenever the samples read or the row's height change, rather than every
quarter second.

The seconds are the sensor clock's own, not counted back from the newest sample as before: counted
back, every bin moves with each frame, and in a first try that counted them so, the step changed 17
times in the minute up to that gap in a row of 9.3 mm, going up and coming down again within a
second, where the old `AutoScale` changed 4 times. Over the 35 minutes of `20261208T115402Z-9553` and
the 38 of `20261208T125309Z-5854`, as live would show them, in rows of 7.4 to 40 mm, the step as
decided changed 0 to 26 times, within two of the old `AutoScale`'s count each time, and agreed with it
97 % of the time or more (the probe as above).

So the same samples in a row of the same height are drawn at the same step whether the screen watched
them come in, played them back at any speed or jumped to them, and a gap, which brings no samples,
cannot change it. A drag reads at least the 17 s this needs (`ChartHistory.LEAST_SHOWN_NS`, up from
10 s), so a moment dragged to is drawn at the step it has when played.

## Rejected

**The hold timed by the newest sample's time, the step still carried from update to update.** A gap
could no longer change the step, and any speed would come to the same one, but a jump would still
arrive with the step of the moment before it.

**The scale started afresh at every jump.** A moment jumped to would then take the step its last 8 s
need at once, larger than live, which was still holding the smaller one.

**The screen's clock, with the gap left out of it.** It would mend a gap at live, but not a replay at
another speed or a jump.

**The seconds counted back from the newest sample, as the old `AutoScale` counted them.** Without a
hold carried from update to update, the step went up and down with the frames (above).

## Consequences

- Where the band sits still keeps a state of its own: it moves only once the trace has drifted 10 % of
  the row, so a moment can sit up to that much higher or lower, live and replayed. Its gain does not
  depend on it.
- The scale reads 16 s of samples where it read 8; `AutoScaleTest` checks the hold against the trace's
  own seconds, that the same moment comes to the same step at live, at 8× and after a jump, and that
  the step does not follow where in its second the newest sample falls.
- Before the gap of 19:17:20 in `20261208T115402Z-9553`, in a row of 9.3 mm, the step as decided goes
  up to ×0.5 0.5 s before the gap, 9 s after it went down, and holds there through the gap.
- `docs/spec.md` 0.13 gains item 77.

## Open

- **The REPLAY banner takes height from the rows** (`0062`, whose Open asks whether that height is worth
  what it takes), so in the running recording's past a moment near a step's edge is still drawn a step
  lower than at live. Choosing the step for the rows' height at live would clip the trace in the past,
  where its rows are shorter; the banner over the chart would cover the top row's label. Left open
  with `0062`'s question.
