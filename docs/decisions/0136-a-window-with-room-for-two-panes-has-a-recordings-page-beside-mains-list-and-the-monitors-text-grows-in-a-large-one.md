---
number: 0136
title: "A window with room for two panes has a recording's page beside Main's list, and the monitor's text grows in a large one"
status: Accepted
component: app
area: ui
date: 2026-12-10
---

# 0136 — A window with room for two panes has a recording's page beside Main's list, and the monitor's text grows in a large one

Amends: `0054`, `0055`
Amended by: `0143`

## Context

Every page was laid out for a phone held upright and stretched to whatever window it was in. A check at
many sizes on an emulator (2026-12-10) found everything working on large screens but the room unused:

- Main's rows, the bin's and a recording's page reached across the whole window, 1941 dp on a tablet on
  its side, with what they say in the first 400 dp and their menus at the far edge.
- The monitor's labels and numbers were a phone's beside a chart several times taller. Its text is in sp,
  which is the same size on every screen: a row's label, set at 11 sp, is the same 1.75 mm em on a phone
  and a tablet whose density is its pixels per inch. The chart is drawn to scale, in mm per mV and mm per
  s, and is as large as the screen: 411 dp across on the test phone, 1973 dp on a tablet on its side.
- Most of a tablet's screen, either way up, was black.

The windows the check used, as their makers give the screens, with the density taken as the screen's
pixels per inch (Samsung's pages, read 2026-12-10), in dp as Compose reports a window's size:

| Window | px at dpi | dp | Width | Height |
| --- | --- | --- | --- | --- |
| The test phone, upright | 1080 × 2340 at 420 | 411 × 891 | Compact | Medium |
| The test phone, on its side | 2340 × 1080 at 420 | 891 × 411 | Expanded | Compact |
| Galaxy Z Fold 8 inner screen, upright | 1848 × 2448 at 403 | 734 × 972 | Medium | Expanded |
| The same, on its side | 2448 × 1848 at 403 | 972 × 734 | Expanded | Medium |
| Galaxy Z Fold 8 Ultra inner screen, upright | 2256 × 2504 at 422 | 855 × 949 | Expanded | Expanded |
| The same, on its side | 2504 × 2256 at 422 | 949 × 855 | Expanded | Medium |
| Galaxy Tab S12 Ultra, upright | 1848 × 2960 at 240 | 1232 × 1973 | Large | Expanded |
| The same, on its side | 2960 × 1848 at 240 | 1973 × 1232 | Extra-large | Expanded |
| A large desktop window | 1920 × 1200 at 160 | 1920 × 1200 | Extra-large | Expanded |

### What the sources say

Material 3's pages render only in a browser and were read in one on 2026-12-10; Android's on
developer.android.com the same day.

- Breakpoints, "previously window size class": compact under 600 dp, medium 600 to 839, expanded 840 to
  1199, large 1200 to 1599, extra-large 1600 and over. "Design for breakpoints instead of specific
  devices because: The amount of available window space is dynamic ... Devices fall into different
  breakpoints based on orientation". Panes: compact 1, medium "1 (recommended) or 2", expanded and large
  "1 or 2 (recommended)", extra-large "1 to 3 (recommended)"; "Compact and medium breakpoints: A single
  pane works best"; "Don't use two panes in medium layouts with high information density"; "Additional
  space doesn't just mean making the same thing bigger"; "Across all breakpoints, adjust margins and type
  styles to keep text between 40–60 characters per line"; and "a vertical card on mobile can adjust its
  margins, orientation, text size, and density to better fit a tablet"
  (m3.material.io/foundations/layout/breakpoints/overview).
- On Android, "compact, medium, and expanded breakpoints are also available for height ... since most
  layouts contain vertically scrolling content, it's rare that layouts need to adjust to available
  height" (the same page). Android's guide gives compact height under 480 dp, medium to 899, expanded
  from 900, and: "consider the height window size class for scenarios such as phones or open flippables
  in landscape orientation; the window width is typically medium, but window height is compact, in which
  case two pane layouts are not practical". Window size classes "are not intended for isTablet‑type
  logic" (developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes).
- List-detail: "Use the list-detail layout for quickly accessing details of an item from a long list of
  content"; compact 1 pane, medium "1 (recommended) or 2 panes", expanded and wider 2 panes. "Back button:
  Appears in detail view only for single-pane layouts"; "Selected state: Appears only in list view for
  two-pane layouts"; "A single-pane layout shows a list view, while a two-pane layout shows placeholder
  content in the detail pane"; going from two panes to one, "The detail pane should typically show"
  (m3.material.io/foundations/layout/canonical-examples/list-detail). Android's: "Medium- and
  compact-width displays show either the list or the detail", and "If an expanded-width display showing
  both the list and detail panes narrows to medium or compact, the detail pane remains visible and the
  list pane is hidden" (developer.android.com/develop/ui/compose/layouts/adaptive/canonical-layouts).
- Supporting pane: "Use the supporting pane layout when the secondary content is only meaningful in
  relation to the primary content. For content with a parent-child relationship, use a list-detail layout
  instead"; a fixed pane of 360 dp beside the focus pane from expanded
  (m3.material.io/foundations/layout/canonical-examples/supporting-pane).
- Feed: "Use a feed layout to show different pieces of content through cards and lists"; "The number of
  columns should usually increase at expanded breakpoints"
  (m3.material.io/foundations/layout/canonical-examples/feed).
- Lists: "Lists should extend edge-to-edge in compact windows. Selecting a list item should open a page
  with the details"; at medium and expanded "a list and the detailed information can appear
  side-by-side"; "Adapt the width of the list container based on a line's length, or by switching to a
  multi-column layout"; "The ideal line length for text is typically between 40 to 60 characters, but
  large-screen devices can accommodate up to 120 characters per line"
  (m3.material.io/components/lists/guidelines).
- Bottom sheets at medium and expanded "have a default max-width to prevent undesired layouts and awkward
  spacing"; "At expanded breakpoints and larger, like on desktop, a bottom sheet can be swapped for a side
  sheet" (m3.material.io/components/bottom-sheets/guidelines). That width is `BottomSheetDefaults.SheetMaxWidth`,
  640 dp in material3 1.5.0 (its class file, read 2026-12-10).
- Android's adaptive app quality guidelines, which "replace and extend" the large screen app quality
  guidelines: tier 2, Responsive_adaptive_layouts, "Implementation of adaptive layouts is determined by
  window size classes", "Create multi-pane layouts (where appropriate) to take advantage of large screen
  space", "For Jetpack Compose apps, use adaptive layouts (such as `ListDetailPaneScaffold`)";
  UI_Secondary_Elements, "Bottom sheets are not full width on large screens. (Apply a maximum width to
  avoid stretching.)", "Buttons are not full width on large screens"; Touch_Targets, "at least 48dp"
  (developer.android.com/docs/quality-guidelines/adaptive-app-quality and its tier-2 page).
- Compose's `WindowInfo.containerDpSize` is "The size of the window", and "it's relative stability means
  it is generally the correct signal to drive the overall layout structure displaying in the window"
  (developer.android.com/reference/kotlin/androidx/compose/ui/platform/WindowInfo).
- "Starting in Android 14, the system supports font scaling up to 200%" (developer.android.com/about/versions/14/features).

Read in a browser on 2026-12-11, for how the two panes share the window:

- List-detail "layouts use the same pane guidance as all single and two-pane layouts"
  (m3.material.io/foundations/layout/canonical-examples/list-detail).
- Panes: "Fixed: Width doesn't change based on available space"; "Flexible: Width changes based on
  available space, and can grow and shrink"; "All layouts need at least one flexible pane"; the
  fixed-and-flexible layout "is common for expanded, large, and extra-large breakpoints"
  (m3.material.io/foundations/layout/scaffold/panes).
- At expanded breakpoints, "When using a fixed-and-flexible layout, the fixed pane should have a width of
  360dp by default"; "Expanded layouts have a leading and trailing margin of 24dp. The spacer between
  panes is 24dp" (m3.material.io/foundations/layout/breakpoints/expanded).
- At large and extra-large ones, "the fixed pane should have a width of 412dp by default", the same 24 dp
  margins and spacer, and "Pay attention to typographic elements such as line length to ensure
  readability on large and extra-large layouts" (m3.material.io/foundations/layout/breakpoints/large-extra-large).
- None of these pages says where content narrower than its flexible pane goes in it.

### What the app already has

The Compose BOM it builds with, 2026.12.00, pins `material3-adaptive` 1.3.0 (`currentWindowAdaptiveInfo`,
`ListDetailPaneScaffold`), but the version catalog has none of it. Compose UI 1.13.1, which the app has,
gives the window's size in dp (`LocalWindowInfo.current.containerDpSize`); Material 3's breakpoints are
five numbers. No dependency is added.

## Decision

- **Layout follows the window's width and height classes, never the device or which way up it is.** One
  rule, `WindowClass.twoPanes`: an expanded width or wider, and not a compact height. Every phone is
  compact upright and compact in height on its side, so nothing changes on a phone either way up.
- **Main where there is room for two panes is Material's list-detail, its two panes filling the window.**
  Main's list is the fixed pane, 412 dp wide, a phone held upright, the width its rows are laid out for, at
  the window's start. The page's pane is the flexible one and takes the rest of the window, 24 dp after
  the list; the page of the recording chosen keeps to 640 dp in the middle of it, as a page that covers
  the window keeps to 640 dp in the middle of the window. The list keeps 412 dp at an expanded width too,
  where Material's fixed pane is 360 dp by default, so its rows are as on a phone at every width; and
  neither pane adds Material's 24 dp margin at the window's edges, where the list's rows keep the 16 dp
  inset they have on a phone. A page narrower than its pane leaves room either side of it in a tablet's
  or a desktop window's pane: on a tablet on its side the list holds the first 412 dp, the page stands
  472 dp after it, and 449 dp are left after the page.
- **A row's tap opens the recording in the monitor and, where there are two panes, puts its page beside
  the list**, in place of any there, so Back from the monitor comes back to the list with that recording's
  details beside it. Details in the row's menu puts the page beside the list without opening the monitor.
  On one pane a row's tap opens the monitor alone, as before. The row whose page shows is edged in the
  controls' steel blue on a raised grey, and a screen reader hears it as selected. Material's selected
  colour, the secondary container, left the grey of a row's details at 4.0:1, under WCAG's 4.5:1. The page
  beside the list has no Back arrow; Back closes it, as it closes the page where it covers Main, and Move
  to bin does too. So does its recording leaving the list, as when it is moved to the bin from its row or
  among those selected: once the list has been read without it, the page closes itself through that same
  Back (`RecordingScreen`), rather than stay saying the recording is no longer on the device with only the
  back gesture to close it. Not before the list is read, so a page brought back after the operating system
  ended the app stays, and not while a back gesture only previews Main. Undo brings the row back, not the
  page. With no page chosen the pane says where one comes from, while there are recordings to choose from.
- **The pages remain a stack** (decision `0055`). A recording's page opened straight over Main is shown
  beside the list rather than over it (`PageStack.shown`), so what Back does is the same at every width:
  narrowed to one pane with a page beside the list, the page covers the window; widened with a page
  covering Main, the list comes back beside it. What is opened from the page, the recording in the monitor,
  covers the window, and Back from it comes back to both. A row's tap where there are two panes opens the
  recording's page and the monitor over it at once (`PageStack.viewedFromMain`); narrowed to one pane
  while the monitor shows it, Back from the monitor comes back to that page over the window, as Material
  and Android have the detail stay when two panes become one.
- **Every other page that covers the window keeps to 640 dp in the middle** where there is room for two
  panes: the bin, the picker with the first run's request for Bluetooth, and the licences, their top bars
  with them, so a bar's actions stay over what they act on. Material's own bottom sheet keeps to the same
  width, as the monitor's cog menu already does.
- **The monitor stays one pane at every size, and its text grows in a large window.** A large width or
  wider and an expanded height, `WindowClass.largeMonitorText`, as a tablet either way up and a large
  desktop window have, gives the monitor's text, its labels, numbers, scales and bars alike, 1.3 times the
  size the device's setting gives, to Android's largest, 2.0, and never less than the device's. The
  waveforms stay to scale. The text grows by the path the device's own text size already takes through
  the monitor (`MonitorText`), which every bar is laid out for up to 2.0. A foldable's inner screen and a
  smaller window keep the device's text size.
- **Unchanged at every size**: the monitor's layout, live, in replay and in playback; the cog menu, already
  at Material's width for a sheet; dialogs, which Material already sizes; a medium window, as a foldable's
  inner screen upright, where Material recommends one pane and a row at 734 dp is within its readable
  length.

### By window

| Window | Main | A recording's page | The bin, the picker, the licences | The monitor's text |
| --- | --- | --- | --- | --- |
| Compact width, every phone upright | As before | Covers the window, as before | As before | The device's |
| A phone on its side (expanded width, compact height) | As before | As before | As before | The device's, at most 1.3 (decision `0054`) |
| Medium width, a foldable's inner screen upright | As before | As before | As before | The device's |
| Expanded width, a foldable's inner screen on its side, the Fold 8 Ultra's either way | List and page | Beside the list | At most 640 dp, centred | The device's |
| Large width or wider and an expanded height, a tablet either way, a large desktop window | List and page | Beside the list | At most 640 dp, centred | 1.3 times the device's, at most 2.0 |

## Rejected

**Material's adaptive library** (`material3-adaptive`, in the BOM but not the catalog), for
`currentWindowAdaptiveInfo` and `ListDetailPaneScaffold`, which Android's quality guidelines name. The
scaffold brings its own navigator and back handling beside the app's page stack, which runs Back and its
preview gesture (decision `0055`, which turned down Navigation Compose and Navigation 3 for the same
reason); the breakpoints are five numbers, and Compose UI already gives the window's size.

**The width class alone.** A phone on its side is 891 dp wide, an expanded width: two panes 411 dp tall,
and the phone changed. Android's guide finds two panes impractical at a compact height.

**Two panes at a medium width**, as on a foldable's inner screen upright. Material recommends one there for
dense content, and at 734 dp each pane would be narrower than a phone.

**A feed of recordings in columns** at expanded widths. Main is a list by day, read top to bottom; a grid
reads across, so a day's recordings would scatter over columns under one heading. It would also replace
the list that the fast scroller, selecting several and Main's place kept across pages are built on, at
every width.

**Only a readable width for Main**, a centred column. Simplest, but it leaves most of a tablet empty, and
Details still covers the list.

**A row's tap putting its page beside the list instead of opening the monitor**, as Material's list-detail
has selecting an item do. A row's tap opens the recording in the monitor at every width (decision
`0037`), since watching is what a recording is for; where there are two panes it also puts the page
beside the list.

**A row's tap opening the monitor alone where there are two panes**, as first proposed, so that only
Details put a page beside the list. Back from the monitor came back to the pane as it was, the line saying
where a page comes from or another recording's page, rather than to the recording just watched, which is
how a recording is most often opened; its details came only through the ⋮ menu.

**Leaving the page beside the list once its recording has left the list**, saying the recording is no
longer on the device, as a page that covers the window does. That page has a Back arrow; beside the list
only the back gesture closed it, and Main's own Move to bin, on a row or among those selected, left it so.

**Closing the page where Main moves recordings to the bin**, from a row's menu and from selecting, through
a callback from Main. It would close the page before the move was known to have worked, and miss a
recording that leaves the list another way; the page already tells its recording gone, and tells a list
not yet read from one read without it.

**Closing it from the activity**, where the page stack is kept. As small, but only the whole activity in a
window with room for two panes could test it, and CI's emulators are shaped as phones.

**Opening the page again on Undo.** Each move would have to remember the page it closed; a tap on the row
or Details opens it again.

**The list and the page together in the middle of the window**, as first proposed, 24 dp apart: 448 dp
empty either side of the pair on a tablet on its side and 422 on a 1920 dp desktop window, the window's
edges unused, and the list moving whenever the window's width changed.

**The page at the start of its pane**, 24 dp from the list. The chosen row and its page would stand side by
side at every width, but all the room the page leaves would go to the window's end, 897 dp on a tablet on
its side: the wide margin moved to one side rather than shared. In the middle of its pane the page stands
where it stood when the pair was in the middle of the window, so only the list moves, to the window's
start.

**The page as wide as its pane**: 1537 dp on a tablet on its side, a fact's label and its value a window
apart and the top bar's actions at the window's far edge, where Material asks for a readable line length
on large layouts.

**The monitor beside Main**, as its detail or a supporting pane. The monitor hides the status bar, keeps
the screen on, takes the volume keys and beeps, each for the one page shown; Material's breakpoints page
keeps a single pane for focus, as for "Watching a movie".

**The whole monitor scaled in a large window**, icons and targets with the text, by its density. Every
size inside it, in dp, would then count fewer of them, so its bars would lay out as for a window 1.3 times
smaller, and the camera's place, read in pixels, would have to be converted at every turn. The text alone
takes the path the device's text size already takes.

**The monitor's text sized continuously with the window.** It would change at every resize, and on a
tablet between upright and on its side; the class gives one size either way up.

**The cog menu as a side sheet** in an expanded window, as Material allows. It already keeps to Material's
width for a sheet, which Android's guidelines ask, and the chart stays visible either side of it.

**840 dp for a page**, the widest medium window. Wider than Material's sheet; at 640 a page's top bar
keeps its actions nearer to what they act on.

## Consequences

- `docs/spec.md` 0.14 items 8 and 9.
- Once accepted, this amends `0055`, whose pages always covered the window, and `0054`, whose monitor
  followed the device's text size wherever it was not a low screen: this entry then gains `Amends: 0054,
  0055`, and each of them `Amended by: 0136`.
- Once accepted, `docs/rules/ui.md` gains a rule: lay a page out by the window's class (`WindowClass`),
  never by the device or which way up it is, and keep a phone either way up as it is. Its rule on a list
  item's tap then says that, where there are two panes, a recording's tap also puts its page beside the
  list.
- `ReadmeScreenshots` is unchanged: its pictures are of a phone.

## Open

- Whether the monitor's text should be 1.3 times larger in a large window, more, or less; and whether its
  icons and targets should grow with it.
- Whether the page should stand in the middle of its pane, as built, or at its start beside the list; and
  whether the pane should be set apart by a container colour, Material's explicit grouping, so that it
  reads as filling the window where the page leaves room either side of it.
- Whether Main's list should be wider than a phone's on the widest windows, or 360 dp at an expanded
  width, Material's default for a fixed pane there.
- Whether Back, with a page beside the list, should close the page, as built, or leave the app.

## Evidence

In tests, on the JVM, each seen failing once with the code broken:

- `WindowClassTest`: the breakpoints either side of each edge; the test phone upright and on its side,
  one pane and the device's text size; two panes on the foldables' inner screens but the Fold 8 upright,
  on the tablet either way and on a large desktop window, and not at 839 by 480 dp or 840 by 479 dp;
  larger monitor text on the tablet either way and the desktop window, never on a foldable. Failed with
  the height left out of two panes (the phone on its side got two), with the compact width ending at 601
  dp, and with larger text from an expanded width (the Fold 8 Ultra got it).
- `PageStackTest`: on one pane every page covers the window; on two, a recording's page opened from Main
  goes beside the list, what is opened from it covers the window and Back comes back to both, and Details
  replaces the page beside the list. Failed with the page put beside the list on one pane, never put
  there on two, and with Details opening a page over the one beside the list. A row's tap on two panes
  opens the monitor over that recording's page beside the list, in place of any there, and Back from the
  monitor comes back to the page; on one pane it opens the monitor alone. Failed with the tap opening the
  monitor alone on two panes, as first proposed, and with the page put under the monitor on one pane too.
  A page beside the list closed again, as it may close itself while it fades out, leaves the page put
  beside the list in its place. Failed with a recording's page closing whichever recording's page stood
  there.
- `MonitorTextTest`: 1.3 times the device's text in a large window, at most 2.0, never less than the
  device's, and the device's on a foldable. Failed with the cap at 2.0 left out (2.34) and with the floor
  left out (2.0 for a device set to 2.2).

On the emulator below, at the test phone's size:

- `MainWithPageTest`: the list 412 dp wide at the window's start and the page 640 dp in the middle of what
  the list leaves, in a window 1973 dp wide, a tablet on its side, and 1232 dp, upright; right to left, the
  list at the window's right edge; at 855 dp the page what the list leaves, 419 dp; the line in the empty
  pane while there are recordings, and none without. Run against the list and the page together in the
  middle of the window, as first proposed, the three tests of where they stand failed: the list 448.4 dp
  in from the window's start at 1973 dp and 78.1 dp at 1232 dp, and 448.4 dp in from its right edge right
  to left. Run against the page at the start of its pane, the same three failed on the page's place: no
  room before it in its pane where 448.5 dp were expected, 436.2 dp from the window's start where 514
  were, and 896.8 dp of room after it right to left. The first version of the test failed with the line
  shown with no recordings, with 16 dp between the panes, and with the line left empty.
- `PageBesideTheListTest`: Main and a recording's page beside it in a window 1232 dp wide, the list read
  from recordings written to the app's storage. The page Details put there closes once its recording is
  moved to the bin from its row, and from selecting, and the empty pane's line shows; another recording
  moved to the bin leaves it there; a page brought back before the list is read stays, and shows its
  recording once it is. Run against the code before the page closed itself, the first two failed, the
  page still beside the list saying its recording was no longer on the device. With the page closed
  before the list was read, and also whenever the list lost any recording, the other two failed, the page
  closed.
- The instrumented tests of Main, the bin, a recording's page and its rows (`ui.recordings`, 34), and
  `PageHostTest`, `TopBarTitlesTest`, `TopBarBackTest`, `MonitorLanguageTest` and `MonitorWindowTest`
  (20), passed with both changes, on one pane.

In screenshots on an API 37 emulator shaped as the test phone, 1080 by 2340 px at 420 dpi with its camera
made by two overlays as in decision `0134`, each window above set by `wm size` and `wm density`, the
app fed by the fake sensor, before this change and after it (2026-12-11):

- The test phone, upright and on its side, and the Fold 8's inner screen upright: a recording's page and
  the viewer the same pixel for pixel; Main and the monitor differing only where they show the running
  recording, its trace, readings and clocks, and in Main's day headings, which crossed midnight between
  the two runs. The monitor's labels, bars and rows are where they were.
- The Fold 8's inner screen on its side: Main's list and the recording's page side by side, the chosen
  row edged in steel blue. The first build wrote that row's time in grey: the highest surface container
  is the same grey as the surface variant in the app's scheme, and Material's `contentColorFor` compares
  the variant before the containers and gave it the variant's text colour (material3-android 1.5.0, its
  class file, read 2026-12-11). The row now sits on the high container, which no colour compared before
  it matches.
- The Fold 8 Ultra's inner screen either way up, the tablet either way up and a 1920 by 1200 dp desktop
  window: Main's list and the page side by side, the empty pane's line before a page is chosen. On the
  tablet and the desktop window the monitor's labels, scales, clocks and the bars' words are larger, live,
  in replay and in playback, with its layout and rows as they were. The heart rate's number, at 44 sp
  already the largest, grows least, as Android 14's nonlinear scaling has large text grow "not ... at the
  same rate as smaller text" (developer.android.com/about/versions/14/features, read 2026-12-10).

In screenshots on the same emulator, the same windows set the same way, before the row's tap put a page
beside the list and the panes filled the window, and after (2026-12-11):

- After a row's tap and Back from the monitor, on the tablet either way up, the Fold 8 Ultra's inner
  screen either way up and the desktop window: that recording's page beside the list, its row edged in
  steel blue, where before the pane still said where a page comes from. The monitor opened by the tap the
  same pixel for pixel on the tablet on its side and the Fold 8 Ultra upright.
- On the tablet and the desktop window, the list at the window's start, the rows 16 dp in, and the page
  where it stood before, in the middle of the rest: 472 dp after the list and 449 dp before the window's
  edge on the tablet on its side. On the Fold 8 Ultra's inner screen the page fills what the list
  leaves, as before.
- The test phone upright: Details and the viewer the same pixel for pixel; Main differing only in the
  running recording's card, and after Back from the monitor in where a swipe had left the list scrolled,
  with no page beside it, as before.
- The waveforms on a window set smaller than the emulator's screen by `wm density` are not to scale there:
  the app reads the screen's real pixels per inch, which `wm density` does not change. That is the
  emulator's, and the same before and after.
