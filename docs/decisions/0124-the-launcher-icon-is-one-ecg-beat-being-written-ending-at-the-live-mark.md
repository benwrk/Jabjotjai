---
number: 0124
title: 'The launcher icon is one ECG beat being written, ending at the live mark'
status: Accepted
component: app
area: ui
date: 2026-12-09
---

# 0124 — The launcher icon is one ECG beat being written, ending at the live mark

## Context

Since 0.10 the launcher icon was a placeholder: a lowercase j drawn as a heartbeat, its dot the live
mark, its foreground also its themed layer. The template's bitmap icons were still packaged beside
it, though never drawn: `anydpi` "matches all screen densities and takes precedence over other
qualifiers" (developer.android.com/guide/topics/resources/providing-resources, read 2026-12-09), and
`aapt2 dump badging` named the adaptive icon in `mipmap-anydpi` as the icon at every density.

An adaptive icon is two layers of 108 dp, of which a launcher shows the middle 72 dp cut to its own
shape; only the middle 66 dp is never cut. From Android 13 a launcher with themed icons draws an
app's monochrome layer, if it has one, in colours taken from the wallpaper
(developer.android.com/develop/ui/views/launch/icon_design_adaptive, read 2026-12-09).

## Decision

**The icon is the monitor's ECG as it is being written.** On black, one beat in signal green, its P
wave, QRS and T wave, on a line that comes in from beyond the icon's left edge and ends at the live
mark in red, the pen at now, with nothing yet to its right. Whatever shape the launcher cuts, the
trace runs on past it. The QRS, the T wave and the mark lie inside the 66 dp safe zone; only the line
coming in and the start of the P wave cross it.

**It has a monochrome layer of its own**, the same trace and mark in one colour, so a themed
launcher draws it in the theme's colours.

## Rejected

Three candidates were drawn and compared at 48, 96 and 192 px, cut as a circle and a squircle, in
colour and themed, and on an API 37 emulator's Pixel Launcher.

- **The placeholder's j, redrawn** larger, with a Q wave before the R wave that is the j's stem. It
  reads as a j only to someone who knows the name, and at 48 px the line and notch before the stem
  read as much as a tick as a heartbeat.
- **A heart drawn in one unfinished stroke**, the live mark as its pen. It reads at once, but as
  heart health in general, which many fitness apps say; it says nothing of the ECG or of recording.
- **A record symbol whose ring carries one beat**, a dot inside a ring. At small sizes the beat on
  the ring read as a power button's line, or with its P and T waves as horns; it was dropped before
  the comparison.
- **Keeping the placeholder.** It was drawn as a stand-in, and its themed layer was its foreground.

## Consequences

- The icon is black, as the app is (decision `0026`), so on a dark wallpaper its outline is lost
  while the trace still reads.
- The template's bitmap icons are gone, so the adaptive icon is the app's only launcher icon.

## Evidence

On an API 37 emulator's Pixel Launcher at 420 dpi, on 2026-12-09, the icon read in colour and
themed, in light and dark, cut as a circle, a square and a 4-sided cookie; in the cookie the live
mark comes close to the edge but is not cut. Not yet seen on the test phone.
