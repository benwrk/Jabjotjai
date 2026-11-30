---
number: 0029
title: 'The README screenshots show every recording up to a night, and are chosen for what the version adds'
status: Accepted
component: repo
area: process
date: 2026-11-30
---

# 0029 — The README screenshots show every recording up to a night, and are chosen for what the version adds

Amends: `0024`

## Context

Decision `0024` took the README's pictures from one night, 28 November 2026, and named the
segments the script copies. 0.9 adds a fast scroller to Main, which shows only on a list longer
than the screen; that night's five recordings do not fill one. 0.9 also adds a list of traces,
buttons on each recording's row, end times and a design for every screen around the monitor, and
0.8's pictures showed none of these.

The owner asked on 2026-11-30 for the pictures to be thought out again for 0.9 rather than 0.8's
pages retaken, left the choice of what to show to the agent cutting the release, and allowed any
of the owner's recordings for it.

## Decision

- **The data is every recording from the first, on 27 November 2026, up to the night of 30
  November**, copied from the owner's recordings folder with the sensor's identity replaced, as
  `0024` does. The script lists every segment that started before the night, so no segment names
  are kept in it. Every one must be of the night's sensor, or the script fails: schema 1.0 headers
  name no address, so the identity is read from the night's header.
- **The night of 30 November is cut at 06:30 and resumed live**, in place of 28 November's at
  05:30.
- **The viewed recording is the treadmill run of 28 November**, so the README shows exercise as
  well as sleep, which the line under its title names.
- **The pictures are chosen for what the version adds.** For 0.9: the offer to resume, the list
  of traces, one ECG drawn two ways, an hour of heart rate and RR in portrait, Main with the
  running recording and its rows, the fast scroller as a clip, and the treadmill run's page and
  viewer. The sensor picker is left out; the hero clip, the readout, the five-row ECG, rewinding
  and the lock are kept.

## Rejected

**Keeping 28 November's night and adding days to it.** The live recording must be the newest:
the emulator's clock is set to its break, so a later recording on Main would have started in the
future.

**Writing recordings to fill the list.** Made-up rows on Main would show the app holding data
it never recorded, in a README about keeping data honestly.

**Retaking 0.8's pictures.** The owner asked for the set to be thought out again.

## Consequences

- About 1 GB is copied to the emulator, from 186 files, which takes minutes, not seconds.
- Main shows the early test captures of 27 November, made with 0.1 to 0.5, as they are.
- The next release chooses its pictures again for what it adds, with the owner's say-so for any
  other recordings.
