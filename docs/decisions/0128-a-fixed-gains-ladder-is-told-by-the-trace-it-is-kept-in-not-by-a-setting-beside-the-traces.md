---
number: 0128
title: "A fixed gain's ladder is told by the trace it is kept in, not by a setting beside the traces"
status: Accepted
component: app
area: ui
date: 2026-12-10
---

# 0128 — A fixed gain's ladder is told by the trace it is kept in, not by a setting beside the traces

Amends: `0117`

## Context

Decision `0117` keeps a fixed gain by its place on ladders that go up in steps of about √2, where 0.12
and earlier kept it by its place on ladders that only doubled. It told the two apart by a setting
beside the traces, `gain_steps_per_doubling`, which builds since write as 2 and earlier ones never
wrote, and rejected marking each kept trace instead, since that setting "says the same once".

It does not. Every build saves its settings by writing each one it knows over what is kept, and removes
nothing else but what 0.8 kept in place of the traces (`DisplaySettingsStore.save`, the same in 0.9.0
to 0.12.0 as now). So a build of 0.12 or earlier installed over one with √2 steps with its data kept, as
`adb install -r -d` allows a debuggable build (and releases carry a debug APK, decision `0068`), keeps the traces again at places on its own ladders and leaves `gain_steps_per_doubling` in
place. Installed again, the build with √2 steps took those places for its own: a fixed ECG gain set to
×4 in the earlier build, kept as step 4 of five, came back as step 4 of nine, ×1. Found in review;
`DisplaySettingsTest` reproduces it, failing on that code with steps 4 and 1 read where 8 and 2 were
kept. `0117` foresaw only the other half, the earlier build misreading what the later one kept.

A trace, unlike a setting beside it, is written whole each time the traces are kept. Every build from
0.9 keeps them as JSON through kotlinx.serialization 1.13.0, reading with `ignoreUnknownKeys`, which
"Specifies whether encounters of unknown properties in the input JSON should be ignored instead of
throwing SerializationException" (kotlinlang.org/api/kotlinx.serialization/kotlinx-serialization-json/
kotlinx.serialization.json/-json-builder/ignore-unknown-keys.html, page of 1.13.0, read 2026-12-10),
and writing back its own `ChartTrace`, which has no field for what it passed over, with every setting
it does have, defaults too (`encodeDefaults`; `ChartTraces.kt` in 0.9.0 to 0.12.0 as now). A trace's
baseline, `0117`'s choice of where a fixed gain's band sits, came in the commit after the √2 steps
(`a9acd04e`, after `1a587ca1`). So every build with √2 steps since writes `baseline` in every trace,
and no earlier build writes it in any.

## Decision

- **A fixed step is a place on the ladders of about √2 if the trace it is kept in has a baseline, and
  a place on the ladders that only doubled if it has none**, in place of `0117`'s setting beside the
  traces. Whichever build kept the traces last, its gains are read as it drew them, however often two
  builds are swapped. `gain_steps_per_doubling` is no longer read.
- **`gain_steps_per_doubling` is still written, as 2**, for the builds made between `0117` and this
  one, none released, which read it: without it, one of them installed over this one, as a build of an
  older branch tried on the test phone would be, takes every step for a place on the doubling ladder.

## Rejected

**Removing `gain_steps_per_doubling` whenever traces are kept without it.** The build keeping them
without it is the earlier one, which cannot be changed, so nothing would remove it when it matters.

**A key of its own for traces kept at √2 steps, with `chart_traces` still written at the doubling
ladder's places for earlier builds.** An earlier build keeps only `chart_traces` and leaves the new key
as it was, so reading would have to tell which of the two is newer by comparing them; and a step
between two doublings has no place on the earlier ladder to be written at.

**A marker of its own in each kept trace or step.** It would be right from now on, but a trace kept by
a build between `0117` and this one has none, and is told from one kept by an earlier build only by its
baseline, so the baseline is needed all the same and a second marker would say what it says.

**A type of its own for a step of about √2,** `"type":"step2"` say. An earlier build cannot read a
type it does not know and falls back to its default traces, so one fixed gain would lose it the whole
chart.

**Writing each step at its place on the doubling ladder for earlier builds, with the √2 step beside
it.** An earlier build would then draw every other step at its gain, but both reading and writing the
traces would need their JSON rewritten, a step between two doublings still has no place on the earlier
ladder, and that downgrade is the half `0117` foresaw and left as it is.

## Consequences

- A fixed gain kept by any build from 0.9 on is read as the build that kept it last drew it, at twice
  its place if that build was 0.12 or earlier.
- The baseline now does two things, and every trace keeps writing it while a step is kept by its
  place. A later version that keeps fixed steps in another form, or stops writing it, needs a marker of
  its own and this rule kept for traces kept with a baseline. `ChartTracesTest` and
  `DisplaySettingsTest` fail if it stops being written.
- Settings kept by a build of `1a587ca1` itself, which had √2 steps but no baseline yet and was never
  released, are read at twice their steps' places: told apart from an earlier build's by nothing.
- `0117`'s other half stands: an earlier build reading traces kept by a build with √2 steps takes each
  step for a place on its own ladder.
- Decision `0117` gains `Amended by: 0128` and a correction; `docs/spec.md` 0.13 item 84 says a gain
  kept by an earlier version installed over this one keeps that version's gain.
