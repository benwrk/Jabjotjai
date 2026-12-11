---
number: 0133
title: 'A steel-blue bar across the very top says the past is shown, REPLAY or PLAYBACK, its actions real buttons, and the playback bar has no LIVE'
status: Accepted
component: app
area: ui
date: 2026-12-10
---

# 0133 — A steel-blue bar across the very top says the past is shown, REPLAY or PLAYBACK, its actions real buttons, and the playback bar has no LIVE

Amends: `0018`, `0022`, `0062`, `0076`

Corrected: in a window too narrow for the day on a line of its own, the day is drawn smaller, just enough
to fit whole, as decision `0132`, accepted with this one, has every day, where this entry said it wraps:
wrapped, it broke inside its date, "Thu, 10/12" over "/2026", in a window 229 dp wide at a text size of
2.0 (emulator screenshot, 2026-12-11; `ViewingBarTest`).

## Context

Two bars on the monitor say that what it shows is not live, both in the steel blue `MonitorColors.Viewing`
(decision `0062`):

- **The viewer's bar** (`docs/spec.md` 0.8 item 11), across the very top, above the top bar: a text
  button "Back" and the recording's date and time.
- **The replay banner**, while the running recording's monitor shows its past (decisions `0062` and
  `0076`): between the top bar and the chart, "REPLAY" at its start and the words "Go to live" at its
  end, a tap anywhere on it going live.

So the same blue meant the same thing in two places, at the top in one and lower down in the other.
Neither bar's actions looked like controls: Back was a word, and "Go to live" was text on the banner,
which took the tap as a whole.

The first build of this decision moved the banner to the top and gave both bars real buttons, and the
viewer's bar read "Viewing Sat, 28/11/2026 22:11" with the history icon. Seen in its screenshots, on an
emulator shaped as the test phone, the viewer's words broke inside the date, "Viewing Sat," above
"28/11/2026 22:11", right of the camera; and "Viewing" said what the icon already said.

The playback bar had its own LIVE button since 0.2 (`docs/spec.md` 0.2 item 1, which no decision
records), a red dot at live and grey in the past, where a tap went live. With the banner going live from
the top of the screen, there were two buttons for one action at opposite ends of the monitor.

## Decision

The monitor's three states have a word each, added to the words of `AGENTS.md` (decision `0022`):
**live**, the running recording's monitor showing now; **replay**, the running recording's monitor
showing its past, from which it can go live; and **playback**, a finished recording shown in the
monitor, which has no live. The code's `Playback` and `PlaybackBar` are older names that cover all
three, and keep them: renaming them would touch most of the monitor for no change in what it does.

The steel-blue bars:

- **The banner moves to the very top**, where the viewer's bar is, above the top bar. It keeps its
  height, at least 48 dp as every target on the monitor is, its steel blue, and its tap anywhere that
  goes live. One rule covers both bars: a steel-blue bar across the top of the screen means the past is
  shown.
- **Back is Android's back arrow, drawn as Material's top app bar draws its navigation icon**
  (`NavigationIconButton`): an icon button of at least 48 dp, in the colour Material gives a top app bar's
  navigation icon, `TopAppBarDefaults.topAppBarColors().navigationIconContentColor`, the colour scheme's
  `onSurface` (`AppBarTokens.LeadingIconColor`), as Back is on every other screen; named "Back" for a
  screen reader, and showing that word in a tooltip when held, as every icon-only control does
  (`docs/rules/ui.md`).
- **The steel-blue bar's parts stand where Material's top app bar puts its own**: Back 4 dp in from the
  bar's start, and PLAYBACK's icon 4 dp after Back's target, where that bar's title starts after its
  navigation icon; REPLAY 16 dp in, where that bar starts a title that has no navigation icon; Go to live
  4 dp in from the end, as that bar's actions are. Material keeps those values private
  (`TopAppBarHorizontalPadding`, 4 dp, the navigation icon's padding and the title's on either side, and
  `TopAppBarTitleInset`, 16 dp less that padding; material3-android 1.5.0 sources, `AppBar.kt`, read
  2026-12-11), so the theme holds them as `AppBarSpacing`. Between the other parts is the design system's
  medium step, 12 dp.
- **Go to live and the bars' words take Material's measures for a button of their height**, 40 dp, with
  something before and after its word: its padding (`ButtonDefaults.contentPaddingFor`, 16 dp either
  side), its icon's size (`iconSizeFor`, 20 dp) and the space after the live mark and after LIVE
  (`iconSpacingFor`, 8 dp). The history and page icons before REPLAY and PLAYBACK, a word of the same
  14 sp, are as big and as far before it.
- **The banner says REPLAY after Material's history icon**, which the top bar's clock already shows in
  the past (decision `0062`).
- **The viewer's bar says PLAYBACK after Material Symbols' filled "draft" icon**, a blank page with a
  folded corner. The icon is the history icon's size and colour, and PLAYBACK is set exactly as REPLAY
  is, in `titleSmall`, bold, in capitals, in the monitor's text colour. "Viewing" goes.
- **The viewer's day and time follow PLAYBACK**, "Sat, 28/11/2026 22:11" (decision `0132`), from their
  start, never right-aligned. Where they do not fit on one line, they break between the day and the
  time, the time under the day from the same left edge, and never inside the day. Where even the day
  does not fit after PLAYBACK, the two go under PLAYBACK, from its icon's left edge. Only in a window
  too narrow for the day on a line of its own does the day wrap; none of the phones and windows in the
  screenshots below was, at the default text size.
- **A screen reader hears the viewer's bar as Back, then "Playback" and the day and time in words**,
  "Playback, " then the weekday, the day, the month and the year in words and the time, as the language
  writes them, in place of the capitals and the short form's digits; the notes of what could not be read
  stay on the bar, read as they are.
- **Go to live is a tonal button**, by its emphasis (`docs/rules/ui.md`): the banner's one action, not
  the screen's main one. It shows the red live mark and LIVE, where it goes, and, a default, Material's
  `skip_next` icon after them, as a player's skip to the end. A tap on it goes live, as a tap anywhere
  else on the banner does.
- **A screen reader hears the banner as before**, one button, "Replay", that goes to live (decision
  `0076`): the button drawn on it is not a second stop.

The banner and the viewer's bar are one layout (`StateBar` in `ViewingBar.kt`): what goes at its start,
what goes at its end, and, for the viewer, its parts between them, one after another. Where each goes
beside a camera is decision `0134`'s.

The playback bar:

- **It has no LIVE button.** Going live from the past is the banner's, by its button or a tap anywhere on
  it, or a drag of the timeline to its very end, as before.
- **At live, the upper of the two lines right of the transport, the playhead's time, is the live mark
  and LIVE**: the red dot, `MonitorColors.Alarm`, which does not flash, as the LIVE button's did not, and
  LIVE in the monitor's text colour. In the past it is the time, behind live or from the start, as before.
  The lower line, how long the recording has run, is unchanged and keeps the column as wide at live as in
  the past.
- **At live the time takes no tap**, neither going live nor switching between behind live and from the
  start, which would change nothing shown there. In the past it switches as before; a finished
  recording's time is no control, as before. A screen reader hears it at live as "Live, in a recording of
  2 minutes".
- **Where the controls take two rows, the time stands at the end of the upper row**, its digits ending
  where the cog's icon does below, and the transport stays at the row's start. There it is under the
  timeline's live end, so at live the live mark is under the knob, and it balances the transport across
  the row. Where the controls take one row, the time stays beside the transport. The rows are planned
  from the widths the parts need in the window as it is, never from the device or which way it is held.
  In a window too narrow for the transport and the time side by side, narrower than about 230 dp at the
  default text size and 300 at the largest, the time takes a row of its own above the transport, still
  at the end: squeezed after the transport in what was left, it broke (decision `0135`).
- **The credit stands where the controls leave room** (decision `0018`): between the time and the
  volume on one row, and between the volume and the speed on the lower of two, where it fits whole.

Both bars follow the room the window has, never the device or which way it is held: the steel-blue bar
from its width and where the camera is, the playback bar from its width and the rows its parts then need.
A phone, a foldable's cover and inner screens, a tablet either way up, half of any of them in split screen
and a window of any shape in a desktop or windowing mode are each only a width here. What the platform does
with the window, for this app's target, API 37:

- "For apps targeting Android 17 (API level 37) or higher, orientation, resizability, and aspect ratio
  restrictions no longer apply on displays whose smallest width is greater than 600dp", with the temporary
  opt-out of API 36 removed (developer.android.com/about/versions/17/changes/ff-restrictions-ignored, read
  2026-12-10). The app's manifest restricts neither, so it is resizable everywhere.
- "Configuration changes such as orientation changes and window resizing cause activity recreation (by
  default)" (developer.android.com/develop/ui/compose/layouts/adaptive/app-orientation-aspect-ratio-resizability,
  read 2026-12-10). The activity declares no `configChanges`, so a resize recreates it, and the monitor
  keeps where it was in its view model.
- A resizable window can be as small as `default_minimal_size_resizable_task`, "The default minimal size
  of a resizable task, in both dimensions", 220 dp (`core/res/res/values/dimens.xml` of AOSP's
  `frameworks/base`, its main branch as github.com/aosp-mirror has it, read 2026-12-10;
  developer.android.com documents the manifest's `minWidth` and `minHeight` but no default). In desktop
  windowing, "the minimum window size is 386 x 352 dp" (Android Developers Blog, "Enhanced Android
  desktop experiences with connected displays", 2025-06-10, read 2026-12-10).

The skip icon is Material Icons' `skip_next`, as Android Studio ships it (`plugins/android/lib/android.jar`,
`images/material/icons/materialicons/skip_next/baseline_skip_next_24.xml`, Android Studio build
262.10968.63.2622.17032966, read 2026-12-10). The page icon is Material Symbols' `draft`, outlined and
filled, `symbols/android/draft/materialsymbolsoutlined/draft_fill1_24px.xml` in
github.com/google/material-design-icons, whose licence is Apache 2.0 (read 2026-12-10). Both are
credited in the third-party notices, as every icon is.

## Evidence

- The live mark's red on the tonal button's grey, the colour scheme's `secondaryContainer`, is 3.2:1,
  above WCAG's 3:1 for a graphic, and the back arrow on the bar's blue 12.47:1 in `onSurface`, the
  navigation icon's colour, where it was 5.2:1 in an icon button's grey (`ContrastTest`).
- On the API 37.0 emulator (2026-12-11), `ViewingBarTest`: Back's arrow is the colour Material's top app
  bar gives its navigation icon, and PLAYBACK starts where that bar's title does, 56 dp in. On the first
  build the arrow was 0.604 of white against 0.929, and PLAYBACK started at 64 dp. The same tests' sweep of
  the viewer's bar now starts at 220 dp: from 280 dp, the day fitted beside PLAYBACK at every width.
- Screenshots of the viewer's and the banner's top, on an emulator shaped as the test phone at the default
  text size and the largest, and with Android's emulated hole at the top left: Back white and PLAYBACK
  nearer it; beside the test phone's camera PLAYBACK still left of it and the day right of it, at the
  largest text size the bar below it as before, and past the top-left hole Back still moves past it.
- Instrumented tests, on an API 37 emulator: the banner and the viewer's bar are each the topmost thing
  on the monitor, wholly above the top bar's sensor (`MonitorTopEdgeTest`); Back is a button named
  "Back"; the banner is one button, "Replay", whose click is labelled "Go to live", and a tap on its LIVE
  button and one left of REPLAY each go live (`ViewingBarTest`).
- `ViewingBarTest`: from 280 to 900 dp wide and at a tablet's 1230, the day and time are on one line after
  PLAYBACK, or broken between them with the time under the day, or under PLAYBACK, and the day is never
  broken; each of those is seen; a screen reader hears "Playback, " and the day and time in words, and
  nothing that is drawn; at the default text size and the largest, on phones from 360 to 891 dp, every
  word is whole, only the notes of what could not be read wrapping.
- `PlaybackBarLiveTest` and `PlaybackBarTargetsTest`: no control on the playback bar says LIVE or goes
  live, at live or in the past; at live the time shows LIVE, in the past "−0:01:00", the column as wide
  in both; a tap on the time at live switches nothing, one in the past switches it; on a phone held
  upright the time's digits end over the cog's icon, above it, and on its side it is beside the
  transport; a drag of the knob from the past to the timeline's end seeks to what `Playback.seek` takes
  as live, also with the bar's clock more than a second behind the player's.
- `PlaybackBarTest` on the JVM: on one row the time is beside the transport; on two at the upper row's
  end, its digits ending where the cog's icon does; too narrow for both, on a row of its own above the
  transport.
- Screenshots, before and after, on an emulator shaped as the test phone (API 37, 1080 by 2340 px at 420
  dpi, its camera made as in `0134`): the viewer, live and the past, upright and on its side, at the
  default text size and the largest, with the setting to use the space around the camera on and off.
  Upright at the default size with the setting on, PLAYBACK stood left of the camera and the day and
  time on one line right of it; at the largest, the bar went below the camera, PLAYBACK on one line and
  the day and time under it. At live the time read LIVE under the knob at the end of the upper row; on
  its side the controls took one row and the time stood beside the transport.
- At sizes simulated on that emulator with `wm size` and `wm density`, each density the screen's pixel
  density as its maker gives it, standing in for a default density no page gives: the Galaxy Z Fold8's
  cover, 1248 by 1972 px at 428 dpi, 466 dp across, and the Fold8 Ultra's, 1080 by 2520 at 422, 409 dp,
  each with a punch hole near the top's middle; their inner screens, 1848 by 2448 at 403 and 2256 by
  2504 at 422; a Galaxy Tab S12 Ultra's 1848 by 2960 at 240 either way up; half the test phone's height
  and half that tablet's width, as split screen leaves; a window 229 dp across and 891 tall; and the
  smallest desktop window, 386 by 352 dp. PLAYBACK, the day and time and the banner's parts went where
  the room allowed, beside the camera on the covers; the playback bar took two rows in windows narrower
  than about 446 dp at the default text size and one in wider, the time at the upper row's end or beside
  the transport. In the window 229 dp across, too narrow for the transport and the time side by side,
  the time squeezed in after the transport broke its digits over two lines in the past ("−0:00:1" above
  "5"); before this decision the time was the last part of the transport's row, given what was left of
  it the same way. Resized with `wm size` while the past was shown, paused, to half the height and back,
  and from a tablet's shape to a wide short one and back, the monitor kept the moment shown, its pause
  and the banner, across the resizes, each of which recreates the activity by default (above). Resized
  the same way to 220 by 220 dp, the smallest a resizable window can be, the app stopped: the timeline's
  target, laid out 24 dp shorter than it is (`reachingUp`), was given less height than that and asked
  for a negative one, "Size(578 x -63) is out of range". Since fixed: given less height than that, the
  target takes none (`PlaybackBarWithoutRoomTest`).
- A drag of the knob from the past to the timeline's end, sent to that emulator as separate motion
  events ending at the line's end, went live at both text sizes and either way up, before the change
  below and after it. Sent with `input swipe`, it often stayed in the past a little behind live, the
  knob short of the line's end, before the change and after it (mechanism unconfirmed). The bar used to
  seek to the end its own clock gave, a clock read once a second; in `PlaybackBarLiveTest`, with that
  clock more than a second behind the player's, the seek landed in the past. It now asks for the end
  itself (`TIMELINE_END`), which a seek takes as live whatever the clock says. That failure was shown by
  the test, not seen on the emulator.

## Rejected

**The banner kept between the top bar and the chart.** The same blue would mean the past in two
places, and the eye would find the viewer's statement at the top and the replay's lower down.

**Back in the grey of a row's actions**, drawn through `IconActionButton` as the first build had it,
154 against the 237 of Back on every other screen. That grey is for an item's actions, such as a row's ⋮;
Back is a bar's navigation icon.

**The bar's 12 dp after Back**, the gap between its other parts, as the first build had it: PLAYBACK's icon
stood 32 dp from the arrow, against a top app bar's title 22 dp from its arrow.

**Go to live as a filled button.** A filled button is a screen's main action; on the monitor that is
the chart, and the banner's action is secondary to it. A text button would look no more tappable than
the words it replaced.

**REPLAY on the viewer's bar too.** The viewer has no live to go back to; REPLAY there would say the two
are the same state when one can go live and the other cannot.

**RECORDING on the viewer's bar.** In capitals it reads as "recording now", the one thing a finished
recording is not.

**RECORDED.** Weighed against PLAYBACK and not taken; no reason beyond the choice was recorded.

**A corner badge on the icon**, to tell the viewer's bar from the banner by the icon. At 20 dp it is too
small to read.

**The page icon on Main's rows too**, to tie the finished recording to its playback. It costs a row 40 dp
of its width and wrapped the longest status lines onto another line.

**The day and time right-aligned**, at the bar's end. They follow PLAYBACK, which they describe, and
broken onto two lines they are to start at the same place, which right-aligned lines do not.

**The LIVE button kept on the playback bar beside the banner.** Going live from the past is the banner's,
by its button and its tap: two buttons for one action stood at opposite ends of the screen. LIVE's grey
in the past was the only sign of the past before the banner (decision `0062`), which the banner now
gives.

**The time kept beside the transport on two rows.** It left the end of the upper row empty, under the
timeline's live end, and the live mark away from the knob it describes.

**A separate icon for the viewer's title** from the monitor's own set, such as the recording page's
monitor icon, or a film or play icon. The monitor icon already means "open in the monitor" on a
recording's page, and a film or play icon would read as a control.

**The button as its own stop for a screen reader**, beside the banner. It does what the banner does, so
a second stop would only say the same thing twice.

**Renaming `Playback` and `PlaybackBar` to match the new words.** They name the state and the controls in
all three states, and a rename would touch most of the monitor for no change in what it does.

## Consequences

- `0062` and `0076` each have `Amended by: 0133`: the banner is at the very top, not across the chart, and
  its action is a button. `0018` has it too: the credit no longer stands "between LIVE and the beep
  volume". `0022` has it for the three words added to `AGENTS.md`. The rest of each stands. `0118` names
  LIVE among the ways back to live; its rule stands for the others, so it has no pointer.
- The banner still takes its height from the chart, now by moving the top bar down rather than by
  standing over the rows, so `0107`'s open question about that height stands as it was.
- `docs/spec.md` 0.14 items 2 and 4, notes on 0.2 item 1, 0.7 item 7, 0.8 item 11, 0.10 item 11 and 0.13
  items 24 and 25, and `docs/rules/ui.md` on where the live mark is. The README describes 0.13 and is
  left as it is until a release.

## Open

- Whether Go to live's skip icon stays, or the dot and LIVE alone say enough.
- The live mark on the banner's button and in the playback bar's time is 6 dp, the monitor's own size
  since 0.13, while the theme's `LiveStyle.markSize`, which Main's panel draws, is 10 dp and says it is
  "as the monitor's playback bar has it". One of the two is to change.
- The bars' colours are still the monitor's own (`MonitorColors.Viewing`, `Text`, `Warning` and `Alarm`),
  as decision `0026` leaves the monitor until it moves to the theme's tokens; Back alone takes Material's.
- The bar is 48 dp tall, the monitor's target size, where Material's small top app bar is 64 dp: it is a
  banner across the top, not the screen's top app bar.
- Whether the live mark should flash on the monitor too, as it does on Main's panel. It did not on the
  LIVE button, and does not in the time.
