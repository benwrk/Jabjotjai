---
number: 0053
title: 'A waveform row moves on through a gap and leaves it blank'
status: Accepted
component: app
area: ui
date: 2026-12-05
---

# 0053 — A waveform row moves on through a gap and leaves it blank

Amends: `0034`

## Context

A waveform row's cursor moved with the device's clock but stopped at the newest sample (decision
`0034`). So with nothing arriving, the row held its last sweep whole: on the test phone on
2026-12-01, playing through the 90 s between two segments, the ECG and accelerometer rows stood
unchanged for 26 s, beside a heart rate, a contact and a last RR interval that each showed a dash. A
trace standing there reads as the trace of the moment shown, which it is not.

## Decision

- **The cursor goes on past the newest sample** while nothing arrives, at the pace of the device's
  clock, so a gap is drawn as blank as it is long. After as long as the row shows, it is empty until
  the next frame.
- **At live as in the past**, sweeping or scrolling, as the heart-rate and RR rows already did.
- A frame that arrives later than the second the cursor runs behind is drawn behind the cursor when
  it comes. Before, the cursor waited for it.

Seen on an emulator (API 37) on 2026-12-05 with the sensor dropping out at live: after 4 s one of the
ECG's two rows was blank, after 12 s both, and the trace went on once the sensor was back. Not yet
watched on a phone.

## Rejected

- **Holding the last sweep with a word over it**, such as "gap": the trace under it still reads as
  current at a glance, and a gap under way is not yet in the file to be named, since it is recorded
  when its stream resumes.
- **Clearing the row as soon as nothing arrives**: the seconds before a dropout are the ones worth
  looking at, and they would go first.
