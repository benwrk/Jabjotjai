---
number: 0143
title: "Every page but the monitor keeps to 640 dp in any window, and a recording's page's bar collapses where the height is compact"
status: Accepted
component: app
area: ui
date: 2026-12-12
---

# 0143 — Every page but the monitor keeps to 640 dp in any window, and a recording's page's bar collapses where the height is compact

Amends: `0136`, `0137`
Resolves: `0137`

## Context

Decision `0136` kept every page that covers the window to 640 dp in its middle only where there is room for
two panes. In a window wider than 640 dp without that room, as a phone on its side, a window wide and short,
or a foldable's inner screen upright at 734 dp, Main, the bin, the picker, the licences and a recording's page
ran across the whole window: a row's time at one edge and its ⋮ at the other, and lines of text too long to
read easily. Decision `0137` let a page's small top bar scroll away where the window's height is compact, and
left a recording's page's medium bar as it was, open: collapsed, Material shows its title on one line beside
Back and the actions, where the day and time could be cut, which decision `0135` does not allow. In a window
wide and short, 891 by 305 dp, the bar's two rows and the status bar above them took 136 dp of the page's 305
(357 pixels at 2.625 to the dp, in a screenshot on an emulator). And where a page did keep to 640 dp, it stood at
the window's start, not in its middle as decision `0136` has it: the page host gives a page no least
width, and `wrapContentWidth` centres only within one (the bin on an emulator shaped as a tablet, 2026-12-12).

## Decision

- **Every page but the monitor keeps to 640 dp in the middle of any window wider than that**, its top bar with
  it (`readableWidth`): Main on one pane, a recording's page, the bin, the picker, the settings page and the
  licences. Narrower windows are as before, and where two panes show, they are as decision `0136` has them.
  The monitor and the viewer keep the whole window.
- **Where the window's height is compact, a recording's page's medium bar collapses to its first row as the
  page is pulled up, and opens out again once the page is back at its top**, Material's exit-until-collapsed
  behaviour, which Material shows its medium flexible bar with: "A medium flexible top app bar that uses an
  ExitUntilCollapsedScrollBehavior to collapse and expand as content is scrolled" (`MediumFlexibleTopAppBar`,
  material3 1.5.0 source, read 2026-12-12; `rememberHeadlineTopBarScroll`). It
  never scrolls away whole: its first row holds Back and the page's actions. Collapsed, the title stands in
  that row on one line, in the small bar's size where it fits beside Back and the actions and otherwise drawn
  smaller, by steps, just enough to fit whole: never cut, as decision `0135` asks. At 480 dp and taller the
  bar is as before.

## Rejected

**640 dp only from a medium width, 600 dp, or only on a phone on its side.** Below 640 dp the limit changes
nothing, so the window's width alone decides, as decision `0136` has every layout decided.

**The recording page's bar scrolled away whole, as a small bar does** (decision `0137`). Back and Move to bin
would go with it, where a small bar's are its only content.

**Enter-always, as the small bars have it.** Each pull down would open the bar to its full height again, in a
window where that is close to half the page.

## Consequences

- `docs/spec.md` 0.14; `docs/rules/ui.md`, which said 640 dp where there are two panes.
- `readableWidth` takes no window; `HeadlineTopBar` takes a scroll behaviour and draws its title in the
  collapsed row on one line.
- Decision `0136` gains `Amended by: 0143`; decision `0137` gains `Amended by: 0143` and `Resolved by: 0143`
  for its open question on the recording page's bar.
