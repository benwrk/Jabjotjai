---
number: 0054
title: 'The monitor keeps its own direction, digits and largest text, and neighbouring icons share a target'
status: Proposed
component: app
area: ui
date: 2026-12-05
---

# 0054 — The monitor keeps its own direction, digits and largest text, and neighbouring icons share a target

## Context

Four things the monitor was asked to do work against one another on a phone's screen:

- **Every control takes at least 48 by 48 dp** (`docs/rules/ui.md`), and the bars take as little height
  from the traces as they can.
- **Nothing is cut off or overlaps at the largest text size**, 2.0. On the test phone on its side the
  bars at that size left each trace a sliver
  (`docs/observations/the-monitor-at-larger-text-sizes.md`).
- **Numbers do not shift as they change**, which the monospaced font that ships with the app sees to
  (`docs/spec.md` 0.2 item 8). That font has the digits 0 to 9 and no others: its character map, read
  2026-12-05, has none of the Arabic, Persian, Hindi or Bengali digits.
- **The waveforms run left to right**, as on a bedside monitor, in every language. In one written from
  right to left the bars and the timeline under them ran the other way
  (`docs/observations/the-picker-and-a-right-to-left-locale-on-the-test-phone.md`).

## Decision

Taken by an agent while the owner was away, so proposed, not accepted.

- **Icons too small for a target each share one, and one tip** that says what each of them is, on a line
  of its own: the sensor and its connection; skin contact and gaps; the sensor's battery and the last RR
  interval; heart rate and its heart. The device's clock and battery, which shared one too, each have a
  target of their own since decision `0062` set the battery, which is about now, apart from the clock,
  which gives the moment shown.
- **The playback bar takes two rows where its controls do not all fit on one**, as on a phone held
  upright. The timeline takes touches over 48 dp, 24 of them over the foot of the chart.
- **The monitor follows the device's text size, but on a screen lower than 480 dp no further than 1.3**,
  which is a phone on its side. Held upright it follows it to the largest.
- **The monitor's bars run left to right and its numbers are written in 0 to 9, whatever the device's
  language** (`MonitorText`). The cog menu, a sheet like any other, follows the device.

## Rejected

**A target for each icon.** Four icons in two rows of two would need 96 dp of height, twice what they
take, from the traces.

**Timeline touches only within the bar**, which would take another 24 dp from the traces. A finger held
on the chart to read it reads the same anywhere above.

**The largest text on a phone on its side too.** The bars would need more than half the screen's height.

**The largest text capped however the phone is held**, which would be simpler and would keep text small
for someone who asked for it large where there is room.

**The language's own digits throughout.** They would be drawn in another font, with digits of other
widths, so the numbers would shift as they change.

**The traces mirrored too**, so that all of the monitor runs from right to left. It would draw every
wave backwards.
