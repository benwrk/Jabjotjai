---
number: 0133
title: 'A steel-blue bar across the very top says the past is shown, in the viewer and in the replay, its actions real buttons'
status: Proposed
component: app
area: ui
date: 2026-12-10
---

# 0133 — A steel-blue bar across the very top says the past is shown, in the viewer and in the replay, its actions real buttons

Amends: `0062`, `0076`

Proposed, not accepted: chosen by the owner in conversation, built, and waiting for the owner to see it
in before and after screenshots. What is marked a default below was the agent's pick, open to change.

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

## Decision

- **The banner moves to the very top**, where the viewer's bar is, above the top bar. It keeps its
  height, at least 48 dp as every target on the monitor is, its steel blue, and its tap anywhere that
  goes live. One rule covers both bars: a steel-blue bar across the top of the screen means the past is
  shown.
- **Back is Android's back arrow**, an icon button of at least 48 dp, drawn through the app's icon
  button (`IconActionButton`), so it is named "Back" for a screen reader and shows that word in a tooltip
  when held, as every icon-only control does (`docs/rules/ui.md`).
- **REPLAY and the viewer's title each have Material's history icon**, which the top bar's clock already
  shows in the past (decision `0062`). The icon keeps the one meaning it has on the monitor, that the
  moment shown is past, and both bars say exactly that. The viewer's title reads "Viewing Sat,
  28/11/2026 22:11" (decision `0132`).
- **Go to live is a tonal button**, by its emphasis (`docs/rules/ui.md`): the banner's one action, not
  the screen's main one. It shows the playback bar's red live mark and LIVE, where it goes, and, a
  default, Material's `skip_next` icon after them, as a player's skip to the end. A tap on it goes live,
  as a tap anywhere else on the banner does.
- **A screen reader hears the banner as before**, one button, "Replay", that goes to live (decision
  `0076`): the button drawn on it is not a second stop.

The banner and the viewer's bar are one layout (`StateBar` in `ViewingBar.kt`): what goes at its start,
what goes at its end, and, for the viewer, the title between them, in as many lines as it needs.

The skip icon is Material Icons' `skip_next`, as Android Studio ships it (`plugins/android/lib/android.jar`,
`images/material/icons/materialicons/skip_next/baseline_skip_next_24.xml`, Android Studio build
262.10968.63.2622.17032966, read 2026-12-10), credited in the third-party notices as every icon is.

## Evidence

- The live mark's red on the tonal button's grey, the colour scheme's `secondaryContainer`, is 3.2:1,
  above WCAG's 3:1 for a graphic, and the back arrow's grey on the bar's blue 5.2:1 (`ContrastTest`).
- Instrumented tests, on an API 37 emulator: the banner and the viewer's bar are each the topmost thing
  on the monitor, wholly above the top bar's sensor (`MonitorTopEdgeTest`); Back is a button named
  "Back"; the banner is one button, "Replay", whose click is labelled "Go to live", and a tap on its LIVE
  button and one left of REPLAY each go live (`ViewingBarTest`).

## Rejected

**The banner kept between the top bar and the chart.** The same blue would mean the past in two
places, and the eye would find the viewer's statement at the top and the replay's lower down.

**Go to live as a filled button.** A filled button is a screen's main action; on the monitor that is
the chart, and the banner's action is secondary to it. A text button would look no more tappable than
the words it replaced.

**A separate icon for the viewer's title**, such as the recording page's monitor icon, or a film or
play icon. Each would be a second icon for one meaning, and the monitor icon already means "open in the
monitor" on a recording's page; the history icon says what both bars say.

**The button as its own stop for a screen reader**, beside the banner. It does what the banner does, so
a second stop would only say the same thing twice.

## Consequences

- `0062` and `0076` each gain `Amended by: 0133`: the banner is at the very top, not across the chart, and
  its action is a button. The rest of each stands.
- The banner still takes its height from the chart, now by moving the top bar down rather than by
  standing over the rows, so `0107`'s open question about that height stands as it was.
- `docs/spec.md` 0.14 item 2. The README describes 0.13 and is left as it is until a release.

## Open

- Whether the viewer's title keeps the word "Viewing" beside its icon, which says it too. Without it the
  title is shorter, and takes one line at more text sizes.
- Whether Go to live's skip icon stays, or the dot and LIVE alone say enough.
