---
number: 0060
title: 'CI drives a recording through its interruptions on the release build, not the debug one'
status: Accepted
component: repo
area: tooling
date: 2026-12-05
---

# 0060 — CI drives a recording through its interruptions on the release build, not the debug one

Amends: `0011`, `0048`
Amended by: `0091`, `0115`

## Context

Users are told to install the release build, in which R8 rewrites `androidx`, `kotlin` and `kotlinx`,
and with them the libraries that write every raw line and queue every frame. Every test ran the debug
build, which R8 leaves alone, so a library update whose release build broke would have passed every
check: decision `0011` says such a release "is caught only on a device".

`scripts/interruptions.sh` runs an APK without a test runner, so it can run the release build too. It
read the app's files through `run-as`, which works only on a debuggable build.

## Decision

**CI gives the script the release APK**, and the script reads the app's files as root, which it
already needed on the emulator. The instrumented tests go on running the debug build.

The release build passed the script on local emulators of CI's API 36 image and of API 37
(2026-12-05). The change to the workflow has not run on GitHub yet.

## Rejected

**Both builds through the script.** A run took about four minutes on a local emulator, and the
instrumented tests already record with the debug build.

**The instrumented tests against the release build** (`testBuildType`), which would feed it the fake
sensor's frames. R8 removes from the libraries what the app does not use and the tests may, so the
tests would need keep rules, and the build tested would not be the one released. Not tried.

## Consequences

- What the release build does with a sensor's frames is still seen only with a sensor, since none
  sends anything on the emulator. A short recording with the release build before publishing covers it.
- The emulator job builds the release variant too, which costs it an R8 run. It leaves out lint's
  check of the release build, which building it would also run, since the build job runs that
  check on the same commit.
- Decisions `0011` and `0048` gain `Amended by: 0060`.
