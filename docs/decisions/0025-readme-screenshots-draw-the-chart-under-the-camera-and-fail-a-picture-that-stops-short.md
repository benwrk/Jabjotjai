---
number: 0025
title: 'The README screenshots draw the chart under the camera, and a picture that stops short of an edge fails'
status: Accepted
component: repo
area: process
date: 2026-11-30
---

# 0025 — The README screenshots draw the chart under the camera, and a picture that stops short of an edge fails

Corrects: `0024`

## Context

Decision `0024` says the emulator's pictures have no camera cut-out. They have one: the Pixel 6
profile's cut-out sits at the left of a landscape screen. The chart's option to reach under the
camera was off, its default, so every landscape picture of the first run had a black strip
128 px wide down that side, beside a chart that reached the right edge. The pictures were looked
at, one by one, and the strip was taken for the screen's own margin. The README was published
with them, and the owner saw that they looked crooked (2026-11-30).

## Decision

- **The landscape pictures of 0.8 were cropped**: 128 px off the left of each picture of the
  monitor, 128 px off each side of the settings sheet's so that it stays centred, and the same
  strip, 48 of the GIFs' 900 px, off their left. Nothing else in them changed.
- **`ReadmeScreenshots` turns on the chart's option to reach under the camera** for every picture
  of the monitor, so a later run has no strip to crop.
- **It fails a landscape picture of the monitor whose outermost 48 columns, on either side, hold
  nothing brighter than 40 of 255.** That rule failed all six of the published landscape pictures
  and passed all six cropped ones.

## Rejected

**Taking 0.8's pictures again with the option on.** The owner accepted cropping. A new run would
first need the test rebuilt for 0.8's chart rows, which the history does not hold (decision
`0024`), for a strip that cropping removes as well.

**Relying on looking at each picture.** Each was looked at, and the strip was still missed; a
check that can fail does not depend on someone seeing it.

## Consequences

- In the cropped pictures the gesture handle sits about 60 px left of centre, where it was on the
  uncropped screen.
- From the next refresh, the README's pictures show the chart reaching under the camera.
