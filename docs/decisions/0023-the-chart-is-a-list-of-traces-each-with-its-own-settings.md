---
number: 0023
title: 'The chart is a list of traces, each with its own settings'
status: Accepted
component: app
area: ui
date: 2026-11-30
---

# 0023 — The chart is a list of traces, each with its own settings

## Context

From 0.4 the chart was a column of rows, and what a row meant depended on the row above it: a row
was separate, cascaded into the row above (one sweep folded across both) or joined to it (one
graph as tall as both) (`docs/spec.md` 0.4, 0.5). A cascade or joined block took the speed of its
top row, and each signal had one gain across all its rows, so its rows could be compared directly
(0.5 item 4). Reading a layout in the cog menu meant following those links row by row, and
changing one trace, such as making the ECG slower, meant finding the row its cascade began on.

The owner (2026-11-30) asked for the chart to be built from what is monitored instead: add a
signal, then set how many rows it folds across, how it moves, how tall it is, how fast, and its
gain, and chose:

- heights as a share of the chart, not a fixed size;
- a gain of its own for each trace, not shared by traces of the same signal;
- sweep or scroll for every signal, waveforms included;
- a fixed range as well as automatic for heart rate and RR, with nothing the rows do today lost;
- at most 10 rows in all, for now.

## Decision

- **The chart is a list of traces**, top to bottom, each with: its signal; its rows, 1 to 5,
  across which it folds as one cascade; sweep or scroll; a height per row, as a share of the
  chart; its speed; and its gain or range, automatic or fixed. The same signal may be added more
  than once, as a separate row of it at another speed could be before.
- **Gain belongs to the trace.** Two ECG traces may be drawn at different gains; each label gives
  its own.
- **At most 10 rows** across all traces.
- **A layout kept by 0.8 converts** into traces that look the same: a cascade becomes a trace of
  that many rows, a joined block a trace of one row whose height is the number of rows joined, and
  a separate row a trace of its own. A signal's single gain becomes each of its traces' gain.

## Rejected

**Rows linked to the row above** (0.4, 0.5): what a row did could not be read from the row itself.

**One gain per signal across its rows** (0.5 item 4): kept rows comparable, but the owner wants
each trace's gain set on its own; a trace's label gives its gain, so two traces of one signal can
still be compared by reading them.

**A fixed height in millimetres**: the chart would not fill screens of other sizes; gain and speed
already set the millimetres a trace is drawn at.

**Sweep only for waveforms**: the owner wants scroll for every signal.

## Consequences

- `docs/spec.md` 0.4 items 1 to 3 and 0.5 items 1, 2 and 4 describe the chart as it was until
  0.9.
- The display settings kept on the device, and in Android's backup (decision `0019`), change
  shape; the conversion is tested on the shape 0.8 keeps.
