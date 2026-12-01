---
number: 0041
title: 'Battery optimisation is suggested again after any stop it may have caused, not only in the offer to resume'
status: Accepted
component: app
area: ui
date: 2026-12-01
---

# 0041 — Battery optimisation is suggested again after any stop it may have caused, not only in the offer to resume

Amends: `0040`

## Context

Decision `0040` put the second suggestion to let the app run unrestricted in the offer to resume.
That offer shows only when nothing resumed the recording by itself (`docs/spec.md` 0.3 items 2 and
3): when the operating system stops the app, to free memory for instance, the app normally restarts
and resumes the recording, and all the user sees afterwards is "interrupted 1 time" on it. In that
case, the commonest kind of stop, the suggestion would never be seen. A reviewing agent pointed this
out on 2026-12-01, the day `0040` was pushed.

## Decision

The owner's choice, 2026-12-01:

- Main's suggestion, once answered, comes back after the app is stopped during a recording by the
  operating system or for a cause unknown, whether the recording was resumed by itself or not: a
  segment ending noted after the last answer (`BatterySuggestion.of`). It says when the app was
  stopped. Not now hides it until the next such stop.
- When the offer to resume shows, it says it instead, and answering the offer answers it, so the
  panel does not repeat it for the same stop.
- The rest of `0040` stands: the first-run suggestion, no amber icon, nothing once the app runs
  unrestricted.

## Rejected

**The suggestion only in the offer to resume**, as `0040` had it, for the reason above.

**A line on the interrupted recording itself**, in its row and its details: quieter, but seen only
by someone who reads the details, and not at the moment a choice can be made.
