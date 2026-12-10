---
number: 0134
title: 'Set to use the space around the camera, the monitor reaches every edge, the bar at its top either side of the camera'
status: Proposed
component: app
area: ui
date: 2026-12-10
---

# 0134 — Set to use the space around the camera, the monitor reaches every edge, the bar at its top either side of the camera

Proposed, not accepted: built, and waiting for the owner to see it in before and after screenshots, with
the setting on and off.

## Context

The monitor hides the status bar so the traces get its height (`docs/spec.md` 0.3 item 8). On the test
phone held upright a black strip was still left across the top, where the status bar had been: the
camera is punched through the middle of the screen's top edge, and the monitor kept clear of the camera
by its whole inset, 103 px, across the screen's width. The cog menu's "Chart under the camera" let the
traces reach under the camera (0.7 item 1), but only at the sides: the bars kept clear of a side the
camera overlapped, and the strip at the top was kept clear whatever it was set to. On the owner's phone
the setting is on, and the traces passing under the camera on its side are liked as they are.

The test phone's camera, held upright, is 1080 by 2340 px at 420 dpi, its bounding rect x 511 to 569 and
y 0 to 103 px (`DisplayCutout`, as the owner's phone reports it).

What the platform says, for this app's target, API 37:

- Apps targeting API 35 are edge to edge on Android 15, and "`layoutInDisplayCutoutMode` of
  non-floating windows must be `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`. `SHORT_EDGES`, `NEVER`, and
  `DEFAULT` are interpreted as `ALWAYS` so that users don't see a black bar caused by the display cutout
  and appear edge-to-edge" (developer.android.com/about/versions/15/behavior-changes-15, read
  2026-12-10). So the window already reaches under the camera; the strip was the app's own padding.
- For apps targeting API 36, `windowOptOutEdgeToEdgeEnforcement` "is deprecated and disabled, and your
  app can't opt-out of going edge-to-edge" (developer.android.com/about/versions/16/behavior-changes-16,
  read 2026-12-10). The Android 17 behaviour changes for apps targeting API 37 say nothing of edge to
  edge, cut-outs or insets (developer.android.com/about/versions/17/behavior-changes-17, read
  2026-12-10).
- "Don't let the cutout area obscure any important text, controls, or other information" and "Don't
  place or extend any interactive elements that require fine-touch recognition into the cutout area.
  Touch sensitivity might be lower in the cutout area" (developer.android.com/develop/ui/views/layout/display-cutout,
  read 2026-12-10). Compose's guide recommends `WindowInsets.displayCutout` or the cut-out's path from the
  root view's insets, and warns against hard-coding the status bar's height
  (developer.android.com/develop/ui/compose/system/cutouts, read 2026-12-10).
- `DisplayCutout.getBoundingRects` "Returns a list of `Rect`s, each of which is the bounding rectangle
  for a non-functional area on the display. There will be at most one non-functional area per edge of
  the device" (developer.android.com/reference/android/view/DisplayCutout, read 2026-12-10).
- A waterfall screen, curved at its edges, has no bounding rect for the curves: "there is no bounding
  rectangle for waterfall cutout since it just represents the curved areas of the display but not the
  non-functional areas". `getWaterfallInsets` gives them instead: "A waterfall display has curved areas
  along the edges of the screen. Apps should be careful when showing UI and handling touch input in
  those insets because the curve may impair legibility and can frequently lead to unintended touch
  inputs" (the same page, read 2026-12-10). Compose has them as `WindowInsets.waterfall`, "The insets for
  the curved areas in a waterfall display" (developer.android.com/reference/kotlin/androidx/compose/foundation/layout/WindowInsets.Companion,
  read 2026-12-10).

## Decision

- **The setting governs the whole monitor, and is named for it**: "Use the space around the camera",
  with the hint "The monitor fills the screen to every edge. Waveforms and graphs may pass behind the
  camera." Its default stays off, and its stored key is unchanged, so a phone that had it on has it on.
- **Off, the monitor and the viewer are as before**: clear of the camera and the strip it sits in,
  the steel-blue bar included.
- **On, the monitor reaches every edge, its top included.** The bar at the very top, the top bar at live
  and the steel-blue bar in the past (decision `0133`), lays its parts out beside the camera, in the
  strip the hidden status bar leaves: each part goes where it would, and one that would reach the
  camera, with 4 dp to spare, moves on past it. So with the camera in the middle the bar's start goes
  left of it and its end right of it; with it in a corner the bar starts past it. The camera is the
  bar's to go beside wherever it lies across the bar's first 48 dp, whether its bounding rect starts at
  the screen's edge or only around the hole. The top bar does this with the first row of the rows its
  parts already take, at the widths they need. The steel-blue bar's parts between its start and its end,
  the viewer's PLAYBACK, its day and time and its notes of what could not be read, go one after another:
  as many as fit in the stretch left of the camera, and the rest right of it, whichever split leaves the
  bar lowest, and of those the one with the most on the left; only while that leaves the bar no taller
  than below the camera, and only with every part whole. Where they do not fit, the bar starts below the
  camera, and the steel-blue bar's blue still reaches up behind it. Below the top, every bar keeps in
  from a side the camera overlaps and the chart's labels move clear of it, as before (0.7 item 1), and
  the traces pass behind it. A camera at the screen's bottom is kept clear of whole.
- **No text, number or target is ever under the camera.** Only what is drawn behind them may be: the
  traces, and the steel-blue bar's blue. The banner takes a tap anywhere on it (decision `0076`), so its
  surface reaches behind the camera; nothing that needs a fine touch does.
- **The camera is the cut-out's bounding rects from the window's insets** (`rememberCutoutInWindow`), read
  again as they change, never a fixed size or place.
- **A waterfall screen's curved edges are kept clear of as a camera is**, from `WindowInsets.waterfall`,
  since no bounding rect gives them (`waterfallEdges`). The bars keep in from its curved sides, and so
  does what is written across the chart; the chart's labels, its scales and its calibration pulse move
  clear of them, as of a camera at a side, while the traces reach into them. A curved top, as on such a
  screen held on its side, is one more area across the bar at the top, which has no room beside it and
  starts below it, the steel-blue bar's blue reaching up behind it. Off, the monitor keeps clear of them
  with the rest of the cut-out.

### By the camera's shape

What the steel-blue bars do with each shape of camera, on a phone held upright with the setting on. Held
on its side, every camera below is on a side of the screen, none lies across the top, and the bars go
across the top as with none; the bars below keep in from the side a camera overlaps, as before.

| Camera | The viewer's bar | The REPLAY banner |
| --- | --- | --- |
| None, or the setting off | Back, PLAYBACK, the day and time on one line; in a narrower window the day and time break between them, or go under PLAYBACK | REPLAY at the start, the button at the end |
| A punch hole in the middle of the top edge, as the test phone's or a foldable's cover screen's | Back and PLAYBACK left of it, the day and time right of it, broken between them where one line is too wide; at the largest text size, all below it | REPLAY left of it, the button right of it |
| A punch hole in the left corner | Back past it, never under it, and the rest after Back on one line | REPLAY past it |
| A punch hole in the right corner | Everything left of it, the day and time broken where they reach it | The button left of it |
| A narrow notch in the middle, too narrow a stretch on its left for PLAYBACK | Back left of it; PLAYBACK and the day and time right of it, the day under PLAYBACK, while that is lower than the bar below the notch | REPLAY left of it, the button right of it, where they fit |
| A wide notch in the middle | Below it | Left and right of it where they fit; below it otherwise |
| A camera at the bottom too | The top one as above; the bottom one kept clear of whole by the monitor's padding, so the playback bar stays above it | The same |
| A waterfall screen, curved at its sides | Kept in from the curved sides, Back and the words clear of them; on its side, below the curved top, its blue behind it | The same |

## Evidence

On an emulator shaped as the test phone, 1080 by 2340 px at 420 dpi, API 37.0, with the camera made by
two overlays of the platform's resources so its bounding rect is the test phone's, x 511 to 569 and y 0
to 103 px (`DisplayCutout` from `dumpsys window displays`, 2026-12-10):

- Held upright at the default text size, the top bar's first row, the sensor on the left and the
  battery, Stop and the lock on the right, fitted either side of the camera, and the chart gained the
  strip's 103 px; the replay banner's REPLAY and its button fitted either side too, and so did the
  viewer's Back and its title, on two lines right of the camera. At the largest text size the top bar's
  first row, the sensor and Stop with the lock, still fitted either side, and the viewer's bar started
  below the camera, its blue reaching up behind it. On its side, as before, only the heart-rate row's
  label moved clear of the camera, halfway down the left edge. The screenshots are the owner's to see.
- Re-enabled later, the same two overlays gave a bounding rect around the hole alone, y 45 to 103 px
  (`dumpsys window displays`, 2026-12-10). The first build took only an area starting at or above the
  bar's top as the bar's to go beside, so it took this one as overlapping the bar's sides, kept the bar
  in from both, and the viewer's title stood one letter to a line until the monitor ran out of height
  and the app stopped. The bar at the top now takes any area across its first 48 dp, and the tests below
  give it both rects.

In tests:

- `CutoutTest` and `TopBarPlanTest`, on the JVM: parts either side of a camera in the middle, past one
  in a corner on either side, the two groups held apart by the camera, no place for a row that does not
  fit, and a hole's rect below the screen's edge still across the first row.
- `ViewingBarTest`, on an emulator: with a camera where the test phone's is, its rect from the screen's
  edge and around the hole alone, no word and no button of either steel-blue bar under it, and neither
  bar taller than the camera and two of its rows, at the default text size and the largest; the banner
  beside it at both, and the viewer's bar beside it at the default and below it at the largest.
- `MonitorTopEdgeTest`, on emulators with Android's own emulated punch hole, a circle near the top left of
  the screen held upright on API 37.0 and near the top's middle on API 36, x 492 to 610 and y 0 to 128 px on
  a Pixel 6 profile: at live, in the past and in the viewer, upright and on its side, with the setting on
  and off, nothing that says something or takes a tap under the camera; on, the steel-blue bars beside it
  upright, and the top bar past it in a corner; off, nothing in its strip. Near the middle on API 36, the
  top bar's first row, the sensor and the battery, Stop and the lock, did not fit beside it, and went below.
- `StateBarPlanTest`, on the JVM, in px at 420 dpi: the steel-blue bars' parts with no camera, beside the
  test phone's, a punch hole in either corner, a narrow cover screen's and a notch, in a window from the
  smallest Android allows, 220 dp, to a tablet's 1230 dp; Back never under a camera in the left corner.
  `CutoutTest`: a camera at the bottom too is not the top bar's to go beside.

Screenshots of the viewer and the banner on the same emulator with each of the shapes Android emulates
(`cmd overlay`), their bounding rects from `dumpsys window displays` (2026-12-10), held upright and on its
side at the default text size, and upright at the largest for the corner and the notches:

- "corner", x 954 to 1080 and y 0 to 126 px: the viewer's bar on one line left of it, and at the largest
  text size beside it on three lines, PLAYBACK, the day, the time; the banner's button left of it.
- "hole", x and y 0 to 136 px: Back, PLAYBACK and the day and time on one line past it; REPLAY past it.
- "tall", x 414 to 666 and y 0 to 126 px: the viewer's PLAYBACK and its day and time on three lines right
  of it, Back alone left of it, and below it at the largest text size; the banner either side of it at
  both sizes.
- "double", x 351 to 729, y 0 to 84 and 2256 to 2340 px: the viewer's bar below it, the banner either
  side of it, and the playback bar above the one at the bottom: the monitor's padding at the bottom is
  Material's `ScaffoldDefaults.contentWindowInsets`, which is `systemBars.union(displayCutout)` on
  Android (material3-android 1.5.0 sources, `SystemBarsDefaultInsets.android.kt`, read 2026-12-10).
- "emu01", x 262 to 818 and y 0 to 171 px: the viewer's bar below it; the banner either side of it at the
  default text size and below it at the largest.
- "waterfall": no bounding rect, and curved 20 dp in at the left and right held upright
  (`waterfall_display_left_edge_size` and `waterfall_display_right_edge_size`, AOSP
  `DisplayCutoutEmulationWaterfallOverlay/res/values/config.xml` on main, read 2026-12-11), 53 px at 420 dpi as
  the emulator reported it, `Insets{left=53, top=0, right=53, bottom=0}` (2026-12-11). Taken for no camera
  at all, as the first build took it, the top bar's sensor at live stood in the left curve from x 32 px
  (`MonitorTopEdgeTest`, against the first build, 2026-12-11). Kept clear of, the same test passes at live,
  in the past and in the viewer, upright and on its side, and screenshots show, upright, the bars, Back,
  the chart's labels and its pulse 53 px in from each side and the traces and the rows' rules to the
  screen's edges; on its side, REPLAY and Go to live below the curved top, the blue behind it, and the
  playback bar above the curved bottom (2026-12-11). Upright, the steel-blue bar's blue stops at the
  curved sides too, leaving the screen's black beside it.
- The test phone's hole, made as before: PLAYBACK left of it, and the day and time on one line right of
  it. On the test phone, by screenshots of the first build, one line was about 3 dp too wide there, and the
  two break between them.

## Rejected

**The viewer's words in the wider stretch either side of the camera**, as the first build had them, in as
many lines as they needed. With the camera in the middle of the top edge, that would put PLAYBACK right of
it with the day and time, and leave the stretch left of it empty but for Back.

**The new layout whatever the setting.** It follows the setting, so that a phone that keeps clear of
the camera still does, the steel-blue bar included.

**A fixed strip height or a camera of fixed size.** Every phone's camera is different, as is the
inset each reports; the bounding rects are what the platform gives for where it is.

**Every row of the top bar laid out around the camera, or more rows to fit beside it.** A row on the
monitor is at least 48 dp, taller than the strip, so a plan with another row to fit beside the camera
would take more height than it gave back; the first row, as the rows were planned, goes beside the
camera or the bar goes below it.

**A waterfall screen taken as one with no cut-out**, as the first build did, having no bounding rect to go
beside: the bars, Back and the chart's labels reached into the curved sides, where the platform warns that
legibility and touch suffer.

**The whole monitor kept in from a waterfall screen's curved sides**, the traces too. The traces may pass
behind a camera with the setting on; the curves take less from them than a camera does.

**The banner's surface kept out from behind the camera.** It takes a tap anywhere to go live, and a
banner with a gap around the camera would read as two. The guidance is against what needs a fine
touch there, which the banner's button and the viewer's Back are not, being kept clear.

## Consequences

- `docs/spec.md` 0.14 item 3, and notes on 0.7 item 1.
- `ReadmeScreenshots` turns the setting on for every picture of the monitor (decision `0025`), so the
  next screenshot refresh shows the top bar beside the camera upright.

## Open

- Whether the setting should be on by default, now that it no longer puts anything under the camera
  but traces.
- Whether a top bar whose first row does not fit beside the camera should try its next plan there.
- Whether the steel-blue bar's blue should reach behind a waterfall screen's curved sides, as it reaches
  behind a camera, with only its words and buttons kept in.
