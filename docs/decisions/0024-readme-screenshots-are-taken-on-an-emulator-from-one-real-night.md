---
number: 0024
title: 'The README screenshots are taken on an emulator, from one real night with the sensor anonymised'
status: Accepted
component: repo
area: process
date: 2026-11-30
---

# 0024 — The README screenshots are taken on an emulator, from one real night with the sensor anonymised

Corrected by: `0025`
Amended by: `0029`

## Context

`AGENTS.md` asks a release to update any README screenshot that no longer matches. Those of 0.7
were taken by hand on the test phone with the sensor worn, and show the sensor as `A0B1C2D3`; how
that was done is not recorded. 0.8 was released with them on 2026-11-30, by the owner's choice,
and a refresh left to the backlog.

Decision `0021` gave the instrumented tests a fake sensor that replays a 37-second reference
recording. A screenshot of the live monitor needs a recording running; one of a trend row needs
minutes of heart rate; one of Main or the viewer needs recordings on the device.

## Decision

- **`scripts/readme-screenshots.sh` takes them, on an emulator, through `ReadmeScreenshots`**, an
  instrumented test skipped unless asked for. It runs on the Gradle-managed device's image (API
  37, Pixel 6 profile, userdebug), from a checkout of the version the README describes, and
  writes the pictures and GIFs to `docs/screenshots`.
- **The data is one real night, chosen by the owner on 2026-11-30**: the recordings of 28 November
  2026, Bangkok time, copied from the owner's own copy of the test phone's files, never from the
  repository. Each copy has the sensor's identity (ID, name, serial number, address and system
  ID) replaced by the fake sensor's, and the script fails if any of it is left.
- **The long recording of that night is cut at 05:30 and resumed live with the fake sensor**, the
  emulator's clock set just after the cut, so the live monitor's heart-rate and RR rows show the
  real night up to the break. Its waveforms are the fake's: the public reference, real data,
  looped. Main lists the night's other recordings, and one of them is viewed.
- **The emulator is set like the test phone**: gesture navigation, British dates for the app, a
  24-hour clock, Bangkok time, and the app let off battery optimisation.

## Rejected

**Taking them by hand on the test phone.** It needs the phone free and the sensor worn, the real
sensor's ID shows on every screen unless the pictures are edited, and nothing makes the next
refresh the same.

**The public references alone.** They hold 37 seconds each: a trend row of 5 or 15 minutes would
repeat one 37-second shape across its width, and the viewer could show only a short recording.

**Compose's screenshot-testing tool**, rejected for tests in decision `0021` as experimental on
AGP 9.5; it also draws a composable on the JVM rather than the app on a device.

## Consequences

- The pictures are an emulator's: the app looks the same, but there is no camera cut-out and the
  system bars differ from the Galaxy S25 the README names.
- The 0.8 pictures were taken from `v0.8.0` with this test as first written, for 0.8's chart rows;
  it was committed rewritten for the chart traces master already held, so that checkout and that
  test together are not in the history.
- Each release runs the script again from its own checkout, with the recordings folder kept
  outside the repository. Showing a different night, or more of the recordings, needs the owner's
  say-so, and changes the segment names the script lists.
- The test finds the app's controls by their accessibility labels and sets the chart through
  `DisplaySettingsStore`; a renamed label or a change to the settings needs the test updated
  before the next refresh.
- Live heart rate repeats every 37 seconds, the fake's loop, in the live end of each trend row.
