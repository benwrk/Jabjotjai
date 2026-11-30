---
number: 0027
title: 'Heart rate fits every value, RR keeps its middle 98%, and trend scales hold'
status: Accepted
component: app
area: ui
date: 2026-11-30
---

# 0027 — Heart rate fits every value, RR keeps its middle 98%, and trend scales hold

## Context

A heart-rate or RR trace's automatic scale was worked out afresh at every frame from the values in
view (`docs/spec.md` 0.7 item 5): those of the middle 98%, rounded out to steps of 10 bpm or
100 ms, at least 40 bpm or 400 ms wide, widened about their middle. Nothing records why 98%; it
was not measured. The owner raised two things on 2026-11-30: the scale jumps when a value moves by
one, and with 98% a heart rate that rises on getting up in the night would be drawn flat at the
edge.

Two of the owner's recordings, replayed one second at a time through the scale on 2026-11-30: a
night asleep (`20261127T215128Z-68c3`, 8 h 32 min) and a treadmill run (`20261128T151143Z-88c6`,
94 min).

- **Heart rate holds no stray values.** None of its 30,728 values at night or 6,058 on the run
  leaves both neighbours by 5 bpm or more for one to three readings and comes back. The 98% rule
  therefore left out only real values: on a 60-minute row through the night, real values were
  drawn flat at the top edge in 312 of 453 minutes, by up to 12 bpm.
- **RR does.** At night, 18 short runs of one or two intervals at least 250 ms from both neighbours
  in 34,860 (0.05%); on the run, 64 single intervals longer than both neighbours and 4 runs of three
  shorter ones in 16,340 (0.42%). A 60-minute row of running would hold about 40 of them.
- **Worked out afresh, the scale moves on a one-bpm change at an edge**: values from 61 to 70 need
  40 to 80, and 61 to 71 need 50 to 90. Over the night, heart rate's scale changed 262 times on a
  1-minute row, 79 on 5 minutes and 16 on 15 minutes, many of them back again within a minute.

## Decision

- **Heart rate's scale counts every value with skin contact.** The cog menu's switch for the 98%
  rule applies to RR only, and says so.
- **RR keeps the middle 98%** and its limit on long intervals (0.7 item 5).
- **Both scales are held** while every value they count still fits within them and they are less
  than two steps wider than those values need; a value beyond the scale widens it at once, and
  values settled two steps narrower narrow it (`heldTrendScale`, `TrendScaleHold`). A fixed range
  (0.9 item 1) is never moved.

Replayed through the shipped code over the night: heart rate changed scale 18 times on a 1-minute
row, 7 on 15 minutes and 6 on 60 minutes, each a real rise widening it or its passing narrowing it
again; RR 185, 25 and 5 times, against 522, 77 and 11 worked out afresh.

## Rejected

**Keeping the middle 98% for heart rate.** It removed no stray value in either recording, and
flattened real rises, the longer the row the more.

**A fixed count of values left out, such as 5, for both.** Heart rate needs none, and on a run RR
holds far more strays than any small count, which would then set the scale.

**Less than 2% for RR.** The run's strays, almost all at the long end, are 0.42% of its intervals,
and 98% leaves out 1% at each end. With one run measured there is no case yet for cutting closer.

**No hold, and a fixed range for anyone bothered by the jumps.** Fixed ranges exist, but a fresh
install's traces are automatic, and a scale that jumps on a one-bpm change is wrong for everyone.

## Consequences

- `docs/spec.md` 0.9 item 7 replaces 0.7 item 5's 98% for heart rate and adds the hold.
- One night and one run from one person and one sensor: enough to show that heart rate needs no
  outlier rule, not to tune RR's 98%. Revisit it as more recordings come in, exercise above all.
