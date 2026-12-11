---
number: 0137
title: 'In a window too short for the whole monitor the ECG keeps a row and the rest gives way in turn, and where the height is compact a page top bar scrolls away'
status: Proposed
component: app
area: ui
date: 2026-12-11
---

# 0137 — In a window too short for the whole monitor the ECG keeps a row and the rest gives way in turn, and where the height is compact a page top bar scrolls away

Proposed, not accepted: built by an agent on a branch of its own with before-and-after screenshots, nothing
merged. What is still to be chosen is under Open.

## Context

A check of every page at many window sizes, on the API 37 emulator resized with `wm size`, `wm density` and
the text size (decision `0135`), found the monitor's chart squeezed or gone in short windows while its bars
kept every part, and Main's list left little room under its top bar. Measured again for this decision, from
the bounds of what the screen showed, in dp:

| Window | Rows of the chart, live | In the past | Else |
| --- | --- | --- | --- |
| A phone held upright, 411 by 891 | 148 | 136 | |
| The same on its side, 891 by 411 | 64 | 52 | |
| Half a phone's height, as split screen gives, 411 by 446 | 37 | 25 | each row's label over most of its trace |
| A desktop's smallest window, 386 by 352 | 13 | 1 to 2 | no chart in the past |
| Wide and short, 891 by 229 | 18 to 19 | 6 | Main: its title and the running recording's card, about 117 dp for content |
| The smallest Android allows, 220 by 220 | none | none | the top bar in six rows, the playback bar's controls below the window's edge, out of reach |
| 229 by 891 at a text size of 2.0 | 81 | 43 to 67 | heart rate's and RR's labels over their scales' ends, "15m" over "90" and over "1000"; the ECG's label cut after "mm/mV ·" |

What the guidance says, each read 2026-12-11:

- Android's window size classes: "Compact height | height < 480dp | 99.78% of phones in landscape"; "Medium
  height | 480dp ≤ height < 900dp | 96.56% of tablets in landscape, 97.59% of phones in portrait"; "Available
  width is usually more important than available height due to the ubiquity of vertical scrolling"; "also
  consider the height window size class for scenarios such as phones or open flippables in landscape
  orientation"; and "window size classes are explicitly not determined by the size of the device screen.
  Window size classes are not intended for isTablet‑type logic"
  (developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes).
- Material 3's window size classes: "On Android, compact, medium, and expanded breakpoints are also available
  for height. These can be used to adjust the layout when available vertical space is unusually small or
  large. However, since most layouts contain vertically scrolling content, it's rare that layouts need to
  adjust to available height", and "Design for breakpoints instead of specific devices"
  (m3.material.io/foundations/layout/applying-layout/window-size-classes, read through a text rendering of the
  page, which draws itself with script).
- Material 3's app bars, under Behavior and Anatomy: "The app bar can remain on a page at all times, or can
  hide and reappear when scrolling"; "The app bar can hide when scrolling up and reveal when scrolling down";
  "App bars should initially be the same color as the background, then fill with a contrasting color on
  scroll"; "Don't make an app bar shorter than its default height"
  (m3.material.io/components/app-bars/guidelines, read the same way). Compose's enter-always behaviour: "When
  the user scrolls down through the content (pulling the content up), the app bar collapses immediately. When
  the user scrolls back up (pulling the content down), the app bar expands immediately, regardless of where
  the user is in the scrollable content list" (developer.android.com/develop/ui/compose/components/app-bars).
- Android's adaptive app quality guidelines: "App fills the available display area---the entire screen or, in
  multi-window mode, the app window. Content does not overflow the available display area" (Tier 3,
  Config_Changes); "Verify that all content fits within the available display space" (Tier 3,
  T-Config_Orientation); "Check whether the app is fully functional in all window sizes" (Tier 3,
  T-Multi-Window_Functionality); "Verify that touch targets maintain a consistent, accessible size and
  position and are not hidden or obscured by other UI elements for all display sizes and configurations" (Tier
  2, T-Touch_Targets) (developer.android.com/docs/quality-guidelines/adaptive-app-quality/tier-3 and tier-2).
- Android's multi-window support: "Verify that the app does not crash, essential functionality is visible, and
  the resize operation doesn't take too long"; "Verify that text is readable and that UI elements aren't too
  small to interact with"; and "apps cannot hide the status bar if they are running in multi-window mode"
  (developer.android.com/develop/ui/compose/layouts/adaptive/support-multi-window-mode).

## Decision

**The monitor's chart keeps the ECG at a usable height in any window, and everything else gives way in turn,
each step only where the one before it is not enough.** The monitor is for the ECG. Each step is planned from
the room the window leaves each part, never from the device or the window's size class alone, as the bars'
rows already are (decision `0133`): what the bars need changes with the width, the text size and whether the
past is shown.

1. **Every row of the chart is at least 48 dp tall** (`LEAST_ROW`), a target's height on the monitor's bars.
Where the chart has less for each row, its traces give way, the least needed first: heart rate and RR, whose
latest values the top bar also gives, then the accelerometer's, then any second ECG, each kind from the bottom
of the chart up; then the ECG folds onto fewer rows, down to one, its automatic gain fitting what the rows it
is drawn on show (`tracesShown`). The traces are only left out: the cog menu keeps them as set, and they come
back as the window grows.
2. **Where even one row of 48 dp is more than the bars leave the chart, the top bar keeps only the sensor and
its connection, heart rate and its beat, a warning, and Stop and the lock**; the clock, the sensor's contact,
battery, dropouts and last RR, and the device's battery give way (`TopBarPart.staysWhenShort`). What stays is
laid out by the same plans as the whole bar, in fewer rows; and only where that makes the bar lower: on one
row, heart rate's digits alone set its height.
3. **Where even then the chart would have less than 48 dp, it keeps 48 dp and the monitor scrolls**, so that
every control can be reached (`MonitorColumn`). Nothing scrolls in any other window, so a drag on the chart
stays a drag on the chart.
4. **A heart-rate or RR row's label ends where its scale's ends begin**, at the row's right. **A row's label
too long for its row even at its smallest stands as a shorter one, heard as the whole**: the ECG's without its
gain as a multiple, which its mm/mV gives, then also without "auto"; the accelerometer's without "auto". A
label is never cut inside a number and its unit (decision `0135`); only the shortest, where even it does not
fit, still is.

**Where the window's height is compact, under 480 dp, a page's small top app bar scrolls away with its
content, Material's enter-always behaviour**: on Main, the bin, the licences and the picker, it goes as the
content is pulled up and comes back as soon as it is pulled down, wherever the content is
(`rememberPageTopBarScroll`). It keeps its colour, since the content is below it, never behind it. While
selecting, it stays, as it holds the actions on what is chosen; where it was away as selecting starts, it
comes back, and the list moves on by as much, so nothing under the finger moves (decision `0037`). A
recording's page keeps its medium flexible bar (Open). At 480 dp and taller, every bar stays as before.

By window, after this decision, at the default text size but where said:

| Window | The monitor live | In the past, replay and playback | Main |
| --- | --- | --- | --- |
| A phone held upright, 411 by 891 | As before | As before | As before |
| On its side, 891 by 411 | As before: four rows of 64 | As before: four rows of 52 | The top bar scrolls away |
| Half a phone's height, 411 by 446 | RR gives way: two rows of ECG and heart rate, 49 each | Heart rate gives way too: two rows of ECG, 50 each | The top bar scrolls away |
| A desktop's smallest window, 386 by 352 | One row of ECG, 53 | Replay: the top bar's short form, the sensor beside Stop and the lock and heart rate under them, and one row of ECG, 53. Playback, with no Stop, its short form on one row and two rows of ECG, 51 each | The top bar scrolls away |
| Wide and short, 891 by 229 | One row of ECG, 74 | One row of ECG, 48, and the monitor scrolls by the 22 dp the playback bar then lacks; the top bar is on one row either way, so keeps every part | The top bar scrolls away; the running recording's card fills the window |
| The smallest, 220 by 220 | The top bar's short form in three rows, Stop and the lock, the sensor, heart rate; one row of ECG, 48; and the playback bar below the edge, reached by scrolling the monitor, which the screenshots show scrolled only in the wide and short window | Planned the same, under the steel-blue bar; not seen in a screenshot, as the screenshots' driver could not reach the controls below the edge to go there | The top bar scrolls away |
| 229 by 891 at 2.0 | As before, rows of 81, but every label whole and clear of the scales: the ECG's "ECG · 2.5 mm/mV · 25 mm/s" | Replay as before, rows of 67; playback, RR gives way, rows of 58 | As before |

## Evidence

- JVM tests (`ChartRoomTest`, `TopBarPlanTest`, `MonitorColumnTest`, `RowLabelTest`): which traces show, on
  how many rows, at each height, and in what order they give way; when the top bar takes its short form, what
  it keeps, and that it does not where that is no lower; how the column shares the window's height and when it
  is taller than the window; which label is drawn in a row of a given width. Each was seen failing on a mutant
  of the code it tests: the ECG never folding, every trace giving way from the bottom whatever its kind, no
  trace giving way, the bar never taking its short form, taking it where it is no lower, keeping the clock in
  it, the chart given no least height, the top bar told nothing of the chart's, and the whole label always
  drawn.
- An instrumented test, `PageTopBarScrollTest`, on the API 37 emulator: with the window's size given as 479 dp
  tall, a swipe up the list takes the top bar away and gives the list its 64 dp; at 480 it stays; selecting
  brings it back and an item of the list stays where it was on the screen; while selecting, it stays as the
  list scrolls. Seen failing on mutants of `WindowHeight.kt`: the bar never scrolling away, scrolling away at
  480 too, the list not moved on as selecting starts, and the bar scrolling away while selecting.
- Screenshots before and after on that emulator, 1080 by 2340 px at 420 dpi, resized with `wm size` and
  `wm density` to each window above, with the fake sensor recording: the monitor live, in the past paused, a
  finished recording in playback, and Main at rest and scrolled. At the test phone's size, with its camera
  made as in decision `0134`, the bounds of everything on the screen were the same before and after in all
  five, and so were the monitor's on its side, live, in the past and in playback. The finished recording
  played back, one of the test recordings, drew no ECG at the moments shown, before and after alike, so its
  rows are empty in those screenshots; their heights and labels are what they show.
- The instrumented tests of the `ui` package on that emulator at the test phone's size, which check the
  monitor's bars, its chart's readings and labels, Main, the bin and a recording's page there: 124 run, all
  passed, on a build of this decision's code before `PageTopBarScrollTest` was added, which then passed on its
  own build.
- Resized with `wm size`, the window is the whole display, so the monitor hides the status bar as on a phone
  held upright. In split screen and in a desktop's window the status bar stays: "apps cannot hide the status
  bar if they are running in multi-window mode" (above). A window of the same size with the status bar across
  its top, as the upper half of a split screen, has that much less height for the monitor.

## Rejected

**The playback controls over the foot of the chart, shown by a tap and gone after a few seconds**, as a video
player's are. They would cover the foot of the ECG they are beside; the chart already takes a finger held on
it, to read it; and a timer and a hidden state would be the monitor's only ones. In the past, the controls are
what the view is for.

**The playback bar's lower row given up in a short window.** It holds the cog, the only way to the display
settings, and the beep's volume and speed.

**Deciding by the height class alone**, such as the top bar's short form under 480 dp. A phone on its side is
of compact height, its top bar already on one row and its rows 52 dp and taller in the past; a class would
change it for nothing, and miss a window of medium height too narrow for the bars, as 229 by 891 at a text
size of 2.0, whose rows were 43 dp in playback. Android: "Window size classes are not intended for
isTablet‑type logic"; the room each part has is finer than the class and still never the device.

**Scrolling the whole monitor instead of letting anything give way.** In a desktop's smallest window in the
past the ECG would have one row of 48 dp and the window would scroll, where the top bar's short form leaves it
more and nothing to scroll; and scrolled, heart rate and Stop would leave the window.

**The ECG folded onto one row before heart rate and RR give way.** One row of a phone's width holds 2.6 s of
ECG at 25 mm/s (411 dp, 65 mm): two or three beats. The monitor is for the ECG, and heart rate's latest value
stays in the top bar.

**The clock and the device's battery dropped because the status bar shows in split screen.** That decides by a
mode, not by the room; and in the past the clock gives the moment shown, not the device's time.

**The recording page's bar scrolled away too.** Its medium flexible bar collapses to a small one whose title
is a single line beside Back and the actions, where the day and time could be cut, which decision `0135` does
not allow.

**A page's bar filled with a contrasting colour as its content scrolls**, Material's default. Here the content
is below the bar, never behind it, and no page's bar fills at a phone's height.

**Material's adaptive library for the window's height class.** A dependency, with its licence notice, for one
comparison against 480 dp, which the window's size gives (`windowHeightIsCompact`).

## Consequences

- `docs/spec.md` 0.14 items 10 and 11, and `docs/rules/ui.md`.
- The monitor's column is a layout of its own (`MonitorColumn`), which tells the top bar how tall it may be
  and gives the chart at least `LEAST_ROW`; the chart plans its rows from its height (`tracesShown`).
- `ScreenTopBar` and `SelectingTopBar` take a scroll behaviour; the pages that hold them give the one
  `rememberPageTopBarScroll` makes, null at 480 dp and taller.
- No earlier decision changes: the bars still follow the room the window gives (`0133`), nothing is cut inside
  a token (`0135`), and nothing moves as selecting starts (`0037`).

## Open

- **48 dp at every text size.** At a larger text size a row's label is taller and covers more of a row of 48
  dp; the least row could grow with the label instead.
- **What the top bar's short form keeps.** It keeps the sensor and its connection and lets the clock go,
  though in the past the clock gives the time of the moment shown, which the playback bar gives only as a
  position.
- **The recording page's bar** where the height is compact (see Rejected).
- **Selecting at the very end of a list**, which cannot move on by the bar's height, moves by what is left.
- **The steel-blue bar and the top bar side by side in a window wide and short.** In the past they take 105 of
  its 229 dp, and the playback bar's controls start below the window's edge; where the width allows, they
  could share a row, which would change decision `0133`.
- **A camera beside the top bar in a window that scrolls**, with the setting to use the space around the
  camera on, would take what is beside it under the camera as it scrolls (decision `0134`). None of the
  windows that scrolled in the screenshots had a camera at its top.
