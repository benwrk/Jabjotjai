---
number: 0043
title: 'Amber marks a technical fault as it marks a warning, with no light blue'
status: Accepted
component: app
area: ui
date: 2026-12-01
---

# 0043 — Amber marks a technical fault as it marks a warning, with no light blue

Amends: `0026`

## Context

Decision `0026` took a bedside monitor's alarm colours for every screen but the monitor: red for an
alarm, amber for a warning, and light blue for a technical fault, as the Philips IntelliVue manual
it quotes has them ("Most INOPs [technical alarms] are light blue"). On 2026-12-01 light blue was
on five things, none on the monitor: why the picker's scan or the last recording failed, the
recovery failure's title, Main's line when a recording could not start, the running recording's
card when its file could not be read, and a row whose ending note could not be read.

The owner's view, 2026-12-01: nobody would know what light blue means. On a bedside monitor the
split tells a trained clinician whether to look at the patient or at the equipment. The app's user
is both, untrained in the code, and does the same either way: reads the words, which say what is
wrong. Light blue also sits close to the steel blue of the app's controls, so a fault read like a
link.

## Decision

The owner's choice, 2026-12-01:

- A technical fault takes warning amber, as a warning does. The theme has no colour for faults, so
  none can be picked up again by a new screen.
- Red stays for an alarm and a destructive action, and the live mark keeps its own red.
- The monitor is unchanged: it never used light blue.

## Rejected

**Keeping light blue with a legend or words that name it.** The words already say what is wrong; a
colour that needs explaining adds nothing to them.
