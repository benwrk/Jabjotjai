---
number: 0040
title: 'Battery optimisation is suggested once and when a recording is ended, not warned of throughout'
status: Accepted
component: app
area: ui
date: 2026-12-01
---

# 0040 — Battery optimisation is suggested once and when a recording is ended, not warned of throughout

Amends: `0017`
Resolves: `0017`
Amended by: `0041`

## Context

Decision `0017` put the operating system's request to let the app ignore battery optimisation
behind the monitor's amber battery icon, shown during every recording while battery optimisation is
on (`docs/spec.md` 0.3 item 2 and 0.7 item 3). It left open whether allowing it there also sets One
UI's own battery setting for the app to Unrestricted. It does: on the test phone on 2026-11-28 the
setting read Unrestricted after Allow, and the icon went (`docs/backlog.md`, "Walk the user through
exempting the app from battery management").

On 2026-12-01 a recording of 7h01m held on the test phone with battery optimisation at its default,
unplugged, its screen off and Doze at `IDLE` for over three hours, with no gap (`docs/spec.md` 0.1).
On that phone, that night, the exemption was not needed. Whether other devices, or One UI's other
battery management, end a recording is not known.

## Decision

The owner's choice, 2026-12-01:

- The monitor's amber battery icon goes.
- Main suggests letting the app run unrestricted the first time it opens while battery optimisation
  is on, once, with the request dialog of decision `0017` or Not now. An install updated to the
  version that has it counts as a first run.
- The offer to resume says the same, with the same request, when the recording was ended by the
  operating system or for a cause unknown and battery optimisation is still on: the moment the user
  has a reason to change it.
- Neither shows once the app runs unrestricted. The request itself, the permission it needs and the
  fallback to the list of apps stay as decision `0017` has them.
- A notification at the moment a recording is ended, which the owner also asked for, waits for a
  watchdog: nothing of the app runs once the operating system has ended it (`docs/backlog.md`, "Tell
  the user when the operating system ends a recording"). Until then the offer to resume says it.

## Rejected

**Keeping the amber icon through every recording.** It showed in warning amber on every recording,
for a danger the test phone's night did not show.

**Asking before the first recording can start.** The app records without the exemption, as that
night showed; making it a step would hold up first data for a setting that may not matter on the
device.
