---
number: 0135
title: 'An identifier, an address or a number with its unit never breaks, and no title is cut short'
status: Proposed
component: app
area: ui
date: 2026-12-11
---

# 0135 — An identifier, an address or a number with its unit never breaks, and no title is cut short

Proposed, not accepted: built, and waiting for the owner to see it in before and after screenshots.

## Context

A check of every page at many screen and window sizes, on an emulator resized with `wm size`, `wm
density` and the text size, found text broken inside a token or cut short:

- in a window 229 dp wide, as a phone's screen split in two the long way gives: the monitor's top bar
  broke the sensor's id into "0FA4" over "E001", squeezed beside Stop and the lock; Main's card for the
  running recording broke the sensor's battery into "90" and "%", with skin contact's OK drawn over it;
  Main's rows broke a size into "249" and, under it, "kB"; the top bars cut their titles with an
  ellipsis, "Jabjo…" beside the bin, "1 se…" while selecting and "Third-party…" on the licences;
  a recording's page broke its facts inside words, "Neve" over "r" and "1h03" over "m58s", in the
  column beside its labels; and the monitor's playback bar, in the past, broke its time after the
  transport, "−0:00:1" over "5" in a screenshot and " −0:01:00" over two lines in `PlaybackBarLiveTest`;
- at a text size of 2.0, on the test phone's 411 dp and a foldable's 466 dp cover screen: a recording's
  page broke the sensor's address into "00:11:22", ":33:44:5" and "5", in the column beside its labels,
  and the licences' title was cut to "Third-party lic…".

Material 3's guidance for app bars, under Headline (m3.material.io/components/app-bars/guidelines, read
2026-12-10 through a text rendering of the page, which draws itself with script):

- "Headline text should be brief enough to easily fit in the app bar."
- "In medium flexible and large flexible app bars, the headline can wrap to a second line."
- "Don't truncate the headline text."
- Do: "If headline text is long, use a medium flexible or large flexible app bar and wrap the headline
  to two lines maximum"
- Don't: "Don't wrap text in a small app bar"

## Decision

**An identifier, an address, a timecode, or a number with its unit or percent sign never breaks
inside, and is never cut short.** A number is joined to its unit with a no-break space. Where one does
not fit, what is around it gives way, in each place as follows.

- **The monitor's top bar** puts the sensor on a row of its own, under Stop and the lock, where it does
  not fit beside them: a fifth row, in the narrowest windows only. The sensor needs its icon, its id and
  its connection's icon, about 115 dp at the default text size, and beside Stop and the lock with the gap
  between the two groups about 250 dp, so the fifth row comes below a window about 275 dp wide, and below
  about 345 dp at a text size of 2.0: estimates from the parts' widths in a screenshot, not measured
  widths at which the bar changed. It used to take four rows at most (`docs/spec.md` 0.13 item 23).
  Where the clock and the device's battery have no room beside each other either, each takes a row of
  its own as well (decision `0132`): a sixth row. Each plan of the bar's rows gives the sensor or the
  clock its own row only where it would otherwise be squeezed, so that plans split one, the other, or
  both.
- **Main's card for the running recording** lets its readings wrap onto another line where they do not
  fit on one beside the heart rate.
- **A recording's size**, on Main, on its page and in the warning about space, keeps its number and its
  unit together.
- **A recording's page** puts its facts' values under their labels, across the panel, where a word, a
  length, an identifier or an address in any of them does not fit in the column beside the labels. Its
  two dates do the same, a date and a time each one word (decision `0132`): where any word of any fact
  does not fit whole beside its label, every fact goes under its label, so the panel never has some facts
  beside their labels and some under. Where the panel itself is narrower than a word,
  as than the address in a window 229 dp wide at a text size above 1.0, the value is drawn smaller just
  enough to fit (`UnbrokenText`, decision `0132`).
- **A top app bar's title is never cut short.** Each bar but a recording page's, which is Material's
  medium flexible app bar (decision `0132`), stays Material's small app bar, so nothing on any page
  moves and selecting still starts with nothing moving (decision `0037`). Where a title does not
  fit whole, a shorter one stands in for it and a screen reader hears the whole one; what stands beside
  it is left out before it is touched:
  - Main: "Jabjotjai" keeps its room, and its version and "by benwrk" (decision `0038`) stand beside it
    only where both fit whole, as they do on a phone at every text size; in a window 229 dp wide with
    the bin showing they are left out.
  - Selecting several: "1 selected", or the count alone, "1", where that does not fit.
  - The licences: "Third-party licences", or "Licences" where that does not fit.

  The medium bar takes a shorter title too, for a title that does not fit whole on two lines; a
  recording's page has none, and its day and time are drawn smaller where they do not fit (decision
  `0132`).
- **The monitor's playback bar** gives its time, a timecode, a row of its own where the transport and the
  time do not fit side by side, as in a window 229 dp wide: above the transport and still at the bar's
  end, its digits over the cog's icon, so at live LIVE is still under the knob. It stayed after the
  transport in what was left (decision `0133`), where it broke.

## Rejected

**A medium flexible app bar where a title is long**, Material's Do, as a recording's page has for its
day and time (decision `0132`). Its headline sits on a row of its own under the icons, and wraps to two
lines: the bar is taller. Selecting several must not move anything as it starts (decision `0037`), so
its bar cannot grow then; and the licences would be the one page with a bar unlike the others, where
Material's first word on headlines, that they be brief enough to fit, is met by a shorter title.

**Wrapping the title in the small bar.** Material says not to.

**Cutting a token with an ellipsis, or letting a line break inside it, where it does not fit.** The id
read as two ids, and an ellipsis hides which sensor or how much.

**Keeping the monitor's top bar to four rows** by squeezing the sensor beside Stop and the lock, as it
was: that is what broke the id.

**Main's version and credit under the title, as a subtitle, where they do not fit beside it.** It keeps
the version in a narrow window, at the cost of a second line in the bar that no other bar has; left out
for now, and open below.

## Consequences

- `docs/rules/ui.md` has the rule, and `assertUnbroken` in the instrumented tests checks a token is
  drawn whole on one line.
- `docs/spec.md` 0.14 item 5 says what is shown.
- The monitor's top bar can take five rows, or six with the clock's row of its own (decision `0132`):
  `TOP_BAR_PLANS` has a plan with the sensor on a row of its own, and one with both the sensor and the
  clock on rows of their own.
- `ScreenTopBar` and `HeadlineTopBar` each take a `shortTitle`.
- The playback bar can take three rows (`planPlayback`).

## Open

- **Where even a line of its own is too narrow, a token still breaks** but on a recording's page, which
  draws a value smaller (above). Main's title beside the bin in a window 220 dp wide at a text size of
  2.0 is wider than its room, and has no fallback yet.
- **Main's version in a narrow window**: left out, or under the title (see Rejected).
