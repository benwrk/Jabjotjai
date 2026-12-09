---
number: 0115
title: 'The emulator job drives the release APK the build job made, rather than building its own'
status: Accepted
component: repo
area: tooling
date: 2026-12-09
---

# 0115 — The emulator job drives the release APK the build job made, rather than building its own

Amends: `0048`, `0059`, `0060`, `0073`, `0091`
Amended by: `0129`

Corrected: as first built, the emulator job took any `release-apk` its run listed, and a run lists the
artifacts of all its attempts, an expired one included. So a re-run of all jobs could drive an earlier
attempt's APK rather than the one a tag's release attaches, and a re-run of the emulator job alone
after a day failed in `gh run download` without saying why. It now takes only an APK uploaded since
the build job started, by its id, and says when that one has expired (attempt 2 of run 48206738651
listed attempt 1's artifacts, and kept attempt 1's build job with its start, read 2026-12-09). That
run was such a re-run of the emulator job alone, not one whose build job started 20 minutes before
it, as Evidence said.

## Context

A tag's draft release waits for the emulator job (decision `0091`), but the release APK it attached
was the build job's, signed with the stable key, while the emulator job drove its own build of the
same commit through `scripts/interruptions.sh`, signed with a key made for its run. So the APK
released had been through the interruptions only if the two builds gave the same code, R8's output
included, which nothing checked (`0091`'s correction). The backlog asked how a release's APK is to be
known to be the one the emulator job drove.

The answer: the two builds differing is not a correctness problem, only a cost, since the emulator
job runs R8 a second time on the same commit; it should take the build job's APK if that saves CI
wall-clock time.

It does. The emulator job is the longer of the two in every run, and its own Gradle step, not the
emulator booting beside it, is what its instrumented tests wait for; the release build took about a
minute of that step after the debug APKs were ready. The build job has checked its release APK
minutes before the emulator job reaches the script. The numbers are under Evidence.

## Decision

It is in `.github/workflows/ci.yml`.

- **The build job hands on its release APK once it has checked it**, as an artifact named
  `release-apk` kept for a day, the least GitHub allows. Every run does, a pull request's signed with
  its run's key.
- **The emulator job no longer builds the release variant.** It builds the debug APK and its
  instrumented tests while the emulator boots, as before, and takes the build job's APK just before
  the script. The script drives the APK the build job checked, and on a tag the one the release
  attaches.
- **The two jobs still start together.** The emulator job does not `need` the build job: it waits for
  the APK only where it uses it, asking every 15 s, and fails as soon as the build job has ended
  without handing it on, or after 20 minutes. It takes only an APK uploaded since the build job
  started, so never an earlier attempt's, and fails when that one has expired.
- **The emulator job's token can read the run's Actions data** (`actions: read`), to list the run's
  artifacts and jobs.

## Rejected

**The emulator job needing the build job** (`needs: build`), as the backlog's first option had it on a
tag. It would start only once the build job had finished, 4.9 to 8.4 minutes later than now, to
save about one.

**Taking the debug and test APKs from the build job too.** That job hands them on only after its lint
and unit tests: in each of the 11 runs where both were read, later than the emulator job had built
its own, by 7 s to 4 minutes. And the instrumented tests run through Gradle, which builds what it
installs.

**The release job comparing the two builds.** It keeps both R8 runs, the cost to be saved, and adds a
check of whether R8 gives the same output twice, which has not been looked into.

**Leaving it**, as a fault in `docs/wont-fix.md`. About a minute of every run for a build the build
job has already made.

## Consequences

- The emulator job, and with it every run, should end about a minute sooner: by the 55 to 102 s
  below, less the few seconds the download takes. Not yet run on GitHub.
- Every run keeps its release APK for a day. A pull request's is signed with that run's key, so it
  installs over no one's app; decision `0059`'s "neither is kept" and `0073`'s "keeps no APK" hold
  but for that day. A master run's sits beside its debug APK, which is kept longer and installs over
  the app the same way.
- When the build job fails before it hands the APK on, at lint or a unit test, the script does not
  run. The run has failed already.
- A re-run of all jobs drives the new attempt's APK. A re-run of the emulator job alone keeps the
  build job of the attempt before, and drives that attempt's APK; once its day has passed, it fails,
  saying to re-run all jobs.
- Decisions `0048`, `0059`, `0060`, `0073` and `0091` gain `Amended by: 0115`.

## Evidence

From the jobs and logs of the CI runs on master on 2026-12-08 and 09 (`gh run view --json jobs` and
`--log`, read 2026-12-09):

- In the 21 runs whose two jobs passed, 48063869409 to 48245085843, the emulator job took 13.4 to 25.4
  minutes and the build job 4.9 to 8.4. The emulator job's wait for the boot, after its Gradle step,
  took 1 to 3 s every time.
- In the 12 of them from 48167609965 on, the emulator job's Gradle step had assembled the debug and
  test APKs 99 to 154 s in, and the release APK 158 to 256 s in: 55 to 102 s later, 74 s in the
  middle.
- The emulator, booting beside that step, said "Boot completed in" 74 to 98 s, in its own log as the
  reports of the 7 failed attempts from 48098364889 to 48242651549 kept it.
- In 20 of the 21, the build job had checked its release APK 287 to 502 s after the emulator job
  started, and the emulator job began the script 685 to 1383 s in. The other, 48206738651, had its
  emulator job re-run alone about 20 minutes after its first attempt began.

The new step's script, as the workflow has it, was run on 2026-12-09 against finished runs of the
repository with another artifact's name, by a probe that is not kept: it took an artifact that was
there, by its id, in run 48206738651 too, where the build job is attempt 1's; failed at once where the
run's build job had completed without one; and failed on the API's 404 rather than waiting. With a
stand-in for `gh` that applied the step's own filters to made-up runs, it waited while the build job
was queued or in progress and went on once the artifact appeared; on a re-run of all jobs it took the
new attempt's APK, not the earlier one still listed, and failed rather than take it when the new
build job ended without one; and it failed, saying so, on an expired APK. With the filter on the
build job's start removed, it took the earlier attempt's APK in both re-runs of all jobs.
