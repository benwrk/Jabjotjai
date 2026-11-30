---
number: 0033
title: 'A cascade is one sweep folded across its rows'
status: Accepted
component: app
area: ui
date: 2026-11-27
---

# 0033 — A cascade is one sweep folded across its rows

Recorded on 2026-12-01, from the commits that built cascades (`73812ab`) and then changed them
(`edb530d`), both on 2026-11-27, and the wording of `docs/spec.md` 0.4 item 2 before and after.

## Context

Since 0.4, neighbouring rows of one signal can be cascaded, so two ECG rows show twice as many
seconds (`docs/spec.md` 0.4). As first built, each graph of a cascade swept its own window, a
whole number of sweeps behind the graph below it: every graph had its own cursor, at the same
place across, and the bottom graph showed the newest sweep. The spec then said cascaded rows
"carry the trace on from the row above, so two ECG rows show twice as many seconds, the newest at
the bottom".

## Decision

- **A cascade is one sweep, as many rows long as the cascade, folded across its rows** top to
  bottom: the trace runs across the top row and on into the next, and one cursor moves through
  them all. The newest samples are on whichever row the cursor is in.
- **Its label and calibration pulse are shown once**, on its top row.
- The reason the spec gives is to cascade "as a bedside monitor's cascaded ECG is" (`docs/spec.md`
  0.4 item 2, as `edb530d` reworded it). No other reason is recorded.

Decision `0023` keeps this: a trace has a number of rows, across which it folds as one cascade.

## Rejected

**Each graph its own sweep, whole sweeps behind the one below**, as first built: a cursor in every
graph, and the newest sweep always at the bottom.
