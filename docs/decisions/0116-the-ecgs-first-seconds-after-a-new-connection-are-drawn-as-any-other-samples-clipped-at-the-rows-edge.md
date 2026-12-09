---
number: 0116
title: "The ECG's first seconds after a new connection are drawn as any other samples, clipped at the row's edge"
status: Accepted
component: app
area: ui
date: 2026-12-09
---

# 0116 — The ECG's first seconds after a new connection are drawn as any other samples, clipped at the row's edge

## Context

Seen on the test phone with the 0.13 build: after a reconnection, the ECG's first samples started far
above the baseline and settled onto it over about 1.5 s. The monitor drew that stretch clipped, as a
white line along the top edge of the ECG row, through the row's label (`MonitorColors.Clipped`).

The sensor sends them so
(`docs/observations/the-h10s-ecg-starts-far-above-its-baseline-on-a-new-connection.md`): in 11 of 13
reconnections in the kept recordings, and 94 of 192 segments' starts, the first quarter second lay
1.5 to 6.1 mV above the baseline, halved within half a second and came within 100 µV of it after 1.3
to 6.6 s. The others started on the baseline, so such a stretch cannot be told from the time since the
connection alone. Mechanism unconfirmed. The raw file keeps every sample however the monitor draws
them.

## Decision

**The monitor draws them as it draws any other samples**: each where it lies, and one beyond the
row's edge on the edge, marked as clipped (`docs/spec.md`, "A stretch of trace beyond the edge of its
band is drawn on the edge and marked as clipped"). Nothing is hidden or judged, and a start on the
baseline is drawn as one.

## Rejected

**Marked as settling**: drawn as now, in a look of its own, such as muted or with a mark, and left out
of the automatic gain. It needs a rule for where the stretch ends that holds at live, before the
baseline to come is known: a fixed time after each new connection's first ECG frame (7 s covers every
one read, and marks the starts on the baseline as well), or the samples' slow level against a limit,
which a QRS must not trip.

**Left out of the trace while kept in the file**: not drawn, by the same rule, and left out of the
automatic gain, so the trace starts on its baseline. The blank needs a look of its own, since an empty
stretch on the monitor reads as a dropout (`AGENTS.md`, "The raw data"), and the reading under a
finger has to say why it is blank, as it says no contact. Decision `0072`'s leaving out of what the
sensor sends without skin contact is the nearest precedent.

## Consequences

- The clipped line crosses the ECG row's label for as long as the stretch stands beyond the row's
  edge.
- The automatic gain counts the stretch like any other samples: where it stays high for more than the
  two seconds the gain sets aside at each end, the gain steps down, and comes back up only once the
  stretch has been out of the last 8 s for 8 s (decision `0107`).
- The observation points here.
