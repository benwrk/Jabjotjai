---
number: 0091
title: 'A release is drafted only once the emulator job has driven its release build through the interruptions'
status: Accepted
component: repo
area: tooling
date: 2026-12-08
---

# 0091 — A release is drafted only once the emulator job has driven its release build through the interruptions

Amends: `0011`, `0048`, `0060`

Corrected: this entry spoke of the release APK a draft carries and the one the emulator job drives as
one. The draft's is the build job's, signed with the stable key; the emulator job drives its own build
of the same commit, signed with a key made for its run. That the draft's APK has been through the
interruptions therefore assumes the two builds give the same code, R8's output included, which nothing
checks (`.github/workflows/ci.yml`, the release job). It would not have changed what was decided: the
emulator job's APK, signed with a key made for its run, could not be the one released, and the draft
still waits until a release build of its commit has passed the interruptions. Closing the gap is the
backlog's "Decide how a release's APK is known to be the one the emulator job drove".

## Context

Decision `0048` has the emulator job run "beside the build job, needing nothing from it", and says
"The release job does not wait for it". The job then ran only the debug build. Decision `0060` gave
`scripts/interruptions.sh` the release APK, so the emulator job became the only run of the release
build, the one users install and whose libraries R8 rewrites, short of a recording on the test
phone.

The release job still needed the build job alone. On a version tag it could draft the release, with
the release APK attached, before the emulator job had finished, or after it had failed on the same
commit. And `README.md` had a tag pushed once master's CI run "has finished", not once it had
passed.

In GitHub Actions, "If a job fails or is skipped, all jobs that need it are skipped unless the jobs
use a conditional expression that causes the job to continue" (docs.github.com/en/actions/reference/
workflows-and-actions/workflow-syntax, `jobs.<job_id>.needs`), and "A default status check of
`success()` is applied unless you include one of these functions" in an `if` (docs.github.com/en/
actions/reference/workflows-and-actions/expressions), each read 2026-12-08. The release job's `if`,
`github.ref_type == 'tag'`, has no status check of its own.

## Decision

- **The release job needs both the build job and the emulator job** (`needs: [build, emulator]` in
  `.github/workflows/ci.yml`), so a tag's draft release exists only once the tag's own run has
  passed the instrumented tests and driven its release build through the interruptions.
- **The emulator job still runs beside the build job and needs nothing from it**, on every push and
  pull request, as `0048` has it.
- **`README.md`'s release steps push the tag once master's CI run has passed.**

## Rejected

**The release job on the build job alone, with the tag's run read before the draft is published.**
Publishing is a step by hand (`0011`), so the emulator job's result could be checked then, but
nothing makes anyone check it, and the draft would carry a release APK that failed the only check
that runs it.

## Consequences

- A tag's draft appears later than before, by however long the emulator job outlasts the build job.
- A tag whose emulator job fails, from a fault or a flaky run, gets no draft from that run.
- Decisions `0011`, `0048` and `0060` gain `Amended by: 0091`.
