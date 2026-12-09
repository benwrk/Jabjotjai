---
number: 0034
title: 'The sweep places each frame by the least arrival delay of the last 30 s'
status: Accepted
component: app
area: ui
date: 2026-11-27
---

# 0034 — The sweep places each frame by the least arrival delay of the last 30 s

Amended by: `0053`, `0130`
Resolved by: `0108`

Recorded from the commit that made it (`ca4fa64`) and the code's own
comments (`ArrivalDelay` in `MonitorModel.kt`).

## Context

The monitor sweeps each waveform by the sensor's own sample times, and needs to know where on the
device's clock those times fall, so the cursor can move with the device's clock and stop at the
newest sample. The only link between the two clocks is a frame's receive time: the device's
monotonic time when the frame arrived, set against the sensor time of its last sample.

A frame arrives some time after its last sample is taken, and that delay varies from frame to
frame. With each frame placed by its own arrival, the cursor jumped by that variation at every
frame.

## Decision

- **Each stream's frames are placed by the least delay seen** between a frame's last sample being
  taken and the frame arriving, over the frames received in the last 30 s. A frame is only ever
  delayed on the way, never early, so the least delay is the steadiest map from the sensor's clock
  to the device's, and the cursor moves at an even pace.
- **30 s** is long enough to include a frame that came through quickly, and short enough to follow
  the sensor's clock drifting against the device's.
- **When the sensor's clock goes back**, as on reconnecting, the delays seen so far are dropped:
  they were measured against the old run of its clock.
- **It changes only where the monitor draws.** Raw files keep each frame's own receive time, as
  delivered (`AGENTS.md`, "Store timestamps as delivered"). Which clock derived output is stamped
  in is a separate, open question (`docs/backlog.md`, "Choose the time base for derived output
  before the first detector").

## Rejected

**Each frame placed by its own arrival**, as the monitor first did: the cursor jumped by the
variation in the delay at every frame. No other option is recorded.
