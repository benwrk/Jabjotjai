---
number: 0141
title: "A settings page reached from Main holds About, and the licences move there from the monitor's cog menu"
status: Accepted
component: app
area: ui
date: 2026-12-12
---

# 0141 — A settings page reached from Main holds About, and the licences move there from the monitor's cog menu

Amends: `0018`, `0038`, `0135`

## Context

The app had no page for itself. Its version showed only beside Main's title, where it fits (decision
`0038`), and the credit on the monitor's playback bar, where it fits (decision `0018`); the licences of the
software it includes were opened from the foot of the monitor's cog menu (`docs/spec.md` 0.13 item 30),
among settings for the chart and the screen, where nobody looking for them would look. Decision `0018`
rejected "a screen of its own, such as an About page", since the app had none; a page for settings of the
whole app, which later versions will need, now gives About a place.

## Decision

- **Main's top bar has a cog, Settings, beside the bin**: its two actions, as the rule allows
  (`docs/rules/ui.md`). The cog is always there; the bin shows as before.
- **Where the window is too narrow for the app's name beside the bin and the cog, as one 229 dp wide, the
  name is drawn smaller just enough to fit whole** (`OneLineTitle`), as decision `0135` draws a value that
  has no shorter form; its version and credit are already left out at that width (decision `0135`).
- **The settings page is titled Settings and built from sections under headings**, each on a panel, as the
  cog menu groups its own settings, so that a setting for the whole app is a section added above About.
  The monitor's settings stay in its cog menu, beside what they change.
- **About holds the app's name, the version running, the credit and Third-party licences**. The credit is
  decision `0018`'s, "Made with ♥ in Bangkok by benwrk", its heart followed by the text presentation
  selector as the playback bar's is, the same in every language; the name and the version stand above it on
  lines of their own, "Jabjotjai" and "Version 0.14.0", rather than in the playback bar's one line. Third-party
  licences is a row with a chevron that opens the licences page, over the settings page, so Back returns to it.
- **The licences leave the monitor's cog menu.** Everything else in the cog menu stays, Hide heart rate on
  the lock screen among it.
- The credit's places are now three: the playback bar and Main's top bar, as decisions `0018` and `0038` set,
  and About. It stays the second exception to `AGENTS.md`'s rule against personal details; nothing else
  personal is added with it.

## Rejected

**The cog left out where the name does not fit beside it.** A narrow window, as a phone's screen split in
two, would have no way to the settings.

**About in the cog menu, at its foot**, where the licences were. The cog menu is the monitor's and shows its
settings; the app's name, version and licences belong to the whole app, and are looked for from Main.

**The playback bar's single line, "Jabjotjai 0.14.0 by benwrk · Made with ♥ in Bangkok", on the page.** On a
page with room for lines of their own, the name, the version and the credit read apart.

**An About page of its own, with no settings page.** A page for one section would need moving again once the
app has a setting of its own.

## Consequences

- Decisions `0018`, `0038` and `0135` gain `Amended by: 0141`.
- `docs/spec.md` 0.14, and the note on 0.13 item 30 that the licences moved.
- `Page.Settings` in the page stack, kept as the activity is recreated as every page is.
