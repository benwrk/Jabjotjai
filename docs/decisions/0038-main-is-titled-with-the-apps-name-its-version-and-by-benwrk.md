---
number: 0038
title: 'Main is titled with the app''s name, its version and "by benwrk"'
status: Accepted
component: app
area: ui
date: 2026-12-01
---

# 0038 — Main is titled with the app's name, its version and "by benwrk"

Amends: `0018`
Amended by: `0141`

## Context

Main's top bar said "Recordings". Once the running recording had a card of its own above the
list, the bar no longer had to say what the screen held: the card and a heading over the list do.
Decision `0018` puts the credit in the app in one place, the monitor's playback bar, as one faint
line with the app's name and version, and adds nothing else personal. That line shows only where
it fits whole, which on the test phone is landscape, so in portrait no screen of the app showed
its version: a tester's screenshot could not say which build it was.

## Decision

- Main's top bar is titled "Jabjotjai", and beside it, small and in the grey of secondary text,
  are the version running and under it "by benwrk": two lines of Material's smallest type, the
  version read from the installed app.
- The list on Main is headed "Past recordings", under the running recording's card.
- The monitor's credit stays as `0018` sets it. "by benwrk" on Main is the credit's second place,
  under the same exception to `AGENTS.md`'s rule against personal details; nothing else personal
  is added with it.

## Rejected

**Keeping "Recordings" as the title.** The heading over the list says it, and the running
recording is not one of the list's.

**The whole credit line on Main**, "Made with ♥ in Bangkok" included. It does not fit beside the
title and the bin in portrait, and the monitor already carries it.
