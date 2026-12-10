---
number: 0117
title: "A waveform's gain goes up in steps of about √2, and a fixed gain's band follows the trace unless set at zero"
status: Accepted
component: app
area: ui
date: 2026-12-09
---

# 0117 — A waveform's gain goes up in steps of about √2, and a fixed gain's band follows the trace unless set at zero

Amends: `0023`
Amended by: `0128`

Corrected: a setting beside the traces does not say what a mark in each trace would. A build of 0.12
or earlier installed over this one keeps traces of its own and leaves the setting in place, since a
build saves only the settings it knows (`DisplaySettingsStore.save`, 0.9.0 to 0.12.0), so it can name
the wrong ladder. What that changes is in `0128`.

## Context

A waveform's gain, fixed or automatic, is one step of a ladder, so its label can always say the gain
drawn (`docs/spec.md` 0.1 item 2). An automatic gain also moves the band to keep the trace in its
middle; a fixed one drew it with the band's middle at zero. No decision chose either: they came with
0.1 item 2, built in `1050c59`, and decision `0023` gave each trace a gain of its own, fixed or
automatic, without changing them. The ladders only doubled, ECG from ×0.25 to ×4 of 10 mm/mV (2.5,
5, 10, 20 and 40 mm/mV) and the accelerometer from 1.25 to 40 mm/g.

Held sideways with the chart in four rows, a row is short, and one step is often a little too big for
it: the trace drops to half and fills about a third of its row, as was seen in use.
Run over the ECG of two segments recorded on the test phone on 2026-12-08, as live would show it,
with `AutoScale` as decided in `0107`, in rows from 8 to 32 mm tall (a probe of the raw files,
2026-12-09; the segments are those of `0107`'s evidence):

| Segment, length                   | Trace filling under half its row, of the time | Step changes          |
| --------------------------------- | --------------------------------------------- | --------------------- |
| `20261208T115402Z-9553`, 35 min   | doubling 2 to 84 %; √2 steps 1 to 2 %         | doubling 2 to 20; √2 steps 7 to 44 |
| `20261208T125309Z-5854`, 38 min   | doubling 0 to 81 %; √2 steps 0 to 1 %         | doubling 0 to 49; √2 steps 13 to 50 |

How much of the row the trace fills is its last 8 s, two outlying seconds at each end set aside, at
the step drawn. With steps of about √2 the step changes more often, at most 50 times in 38 minutes,
about once in 45 s: at some heights about as often as with the doubling ladder, at others far more
often where the doubling ladder hardly changed, 40 times in a 16 mm row where it changed once.
`0107`'s rule still holds each step up until a larger step has fitted for 8 s: in a test of beats
wandering either side of the edge between two steps, second by second, the step changed 6 times in
10 minutes, and 92 times taking at each moment the step the last 8 s needed.

An accelerometer axis carries gravity: one along it reads about 1 g at rest, 5 mm from the middle at
the standard 5 mm/g, off a row 8 mm tall. At a fixed gain, with the band's middle at zero, such an
axis was drawn far off its row, or flat along its edge.

## Decision

- **Each ladder goes up in steps of about √2** over the same range, so every other step is one of the
  doubling ladder's: ECG ×0.25, ×0.35, ×0.5, ×0.71, ×1, ×1.4, ×2, ×2.8 and ×4 (2.5, 3.5, 5, 7.1, 10,
  14, 20, 28 and 40 mm/mV), and the accelerometer 1.25, 1.8, 2.5, 3.5, 5, 7.1, 10, 14, 20, 28 and
  40 mm/g. A step between two doublings is √2 times the one below rounded to two figures, and that
  rounded value is the gain drawn, so the label, the cog menu and the calibration pulse say exactly
  what is drawn. The standard step, where a fixed gain starts, stays 10 mm/mV and 5 mm/g.
- **Automatic gain and the cog menu's fixed gain use the same steps**: the menu offers every one.
- **A fixed gain kept by an earlier version keeps its gain.** Settings keep a fixed step by its place
  on the ladder, so a place on the doubling ladder is read as twice that place on this one, ×2 kept as
  step 3 of five read as step 6 of nine. Settings written since name how many steps make a doubling,
  2, beside the traces; settings without it are read as kept on the doubling ladder.
- **A fixed gain's band follows the trace, unless its baseline is set at zero.** Each waveform trace
  has a baseline, "Follows trace" or "At zero", set beside its gain in the cog menu while the gain is
  fixed. Following, the band moves as an automatic gain's does, only once the trace has drifted past a
  tenth of its row (`AutoScale.RECENTRE_FRACTION`), at the fixed step. At zero, the band's middle is
  zero, as every fixed gain's was. An automatic gain always follows the trace, and the choice is
  greyed while the gain is automatic, saying so when tapped.
- **Following is the default, for a new trace and for one kept before there was a choice**, whose
  fixed gain was drawn at zero: the axis carrying gravity is what the choice is for, and a trace that
  needs zero is set so once.

## Rejected

**Steps of exactly √2, the label rounded.** The label and the calibration pulse would then state a
gain a little off the one drawn, 14 mm/mV for 14.14.

**Keeping a fixed step by its gain in mm per unit rather than by its place.** It would have needed
no marker, but the place is what the settings have always kept, and a gain read back would have to be
matched to a step all the same.

**Marking the ladder in each kept trace's own JSON.** Settings already keep one value per setting
beside the traces; a value of its own says the same once, where the traces' form stays as it was.

**A kept trace with a fixed gain staying at zero**, as it was drawn. The accelerometer axis it leaves
off its row is what the choice is for, and following is the default for every trace.

**The baseline kept in the fixed gain itself**, so that it went with the step. Choosing automatic and
then a step again would lose it; kept on the trace, as its speed is kept for heart rate, it stays.

## Consequences

- At one row height a trace fills more of its row, under half of it at most 2 % of the time in the
  probe above, and its gain steps more often.
- A trace kept with a fixed gain is drawn with its band following the trace until its baseline is set
  at zero; its calibration pulse still rises from the line where the trace draws 0 mV, standing on the
  edge of the row when that is off it.
- `docs/spec.md` 0.13 gains items 84 and 85, 0.1 item 2 says its steps are of about √2 since 84, and
  0.9 item 1 says a fixed gain's band follows the trace or is at zero since 85.
- Decision `0023` gains `Amended by: 0117`: a trace's settings gain the baseline.
- Settings restored from a backup of 0.12 or earlier keep their gains; a build from before this one
  reading settings written by this one, as after a downgrade, would take a fixed step for the doubling
  ladder's place and draw another gain, or none it knows, falling back to its default traces.
