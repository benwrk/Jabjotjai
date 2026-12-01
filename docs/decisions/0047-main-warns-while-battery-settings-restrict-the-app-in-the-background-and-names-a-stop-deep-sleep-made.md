---
number: 0047
title: 'Main warns while battery settings restrict the app in the background, and names a stop deep sleep made'
status: Accepted
component: app
area: ui
date: 2026-12-01
---

# 0047 — Main warns while battery settings restrict the app in the background, and names a stop deep sleep made

## Context

On the test phone (Galaxy S25, Android 17, One UI 9) on 2026-12-01, three of One UI's battery
settings ended a recording, each by setting the app op `RUN_ANY_IN_BACKGROUND` to `ignore`:

- **Deep sleeping apps** (Settings, Battery, Background usage limits), with the app in the
  background: within 0.4 s the foreground service was stopped and the process killed, exit reason
  15, `PACKAGE_STATE_CHANGE`, described as "change com.benwrk.jabjotjai". No end record was
  written and the recording's notification went with nothing in its place. The watchdog's alarm
  (decision `0044`) was held until the app was taken out of deep sleep 12 minutes later, and only
  then said "Stopped unexpectedly (cause unknown)". One UI adds apps to this list by itself too
  ("Automatically added", 150 apps on the test phone) and suggests it for an app it finds using
  much CPU. Opening the app did not take it out of the list when the user had added it, despite the
  list's "They will become active when opened"; an app One UI had added by itself, AfterShip, left
  the list when opened, as the owner expected. While the app was in deep sleep its Battery page
  showed Restricted, and the operating system's request to stop optimising battery (decision
  `0017`), Unrestricted and Optimised each took it out of the list. With the app in deep sleep beforehand, a recording started with the app in
  front ran, and leaving the app or turning the screen off ended it as Restricted does (below);
  after leaving the app, the process was then killed with the same reason 15.
- **Restricted** (Settings, Apps, Jabjotjai, Battery): the foreground service was demoted at once,
  went on recording as a plain background service, and was stopped by the operating system as idle
  60 s later, writing its `end` record with `service_destroyed` and saying "Stopped unexpectedly
  (the app's service ended)". With the app in front a recording started and ran; leaving the app,
  or turning the screen off with it in front, ended it the same way about 61 s later.
- **Sleeping apps** (the same page as Deep sleeping apps), with the app in the background: the
  foreground service was demoted at once and the process frozen 10 s later, so capture stopped
  there; the operating system stopped the service as idle 60 s after the demotion, but the app
  wrote its `end` record and said "the app's service ended" only when One UI thawed it, 87 s after
  the freeze. The app's Battery page showed Restricted meanwhile.

`ActivityManager.isBackgroundRestricted` tells an app that "the user has enabled background
restrictions" for it, in which case "jobs and alarms will not execute and foreground services
cannot be started unless an app activity is in the foreground" (SDK 37 source, read 2026-12-01).
Exit reason 15 is documented as "killed because the app was disabled, or any of its component states
have changed without DONT_KILL_APP" (`ApplicationExitInfo`, same); the app changes no component
state of its own.

## Decision

The owner chose this on 2026-12-01.

- **Main warns for as long as the app is restricted in the background**, recording or not: a panel
  titled in amber, "Recordings stop when you leave the app", first among Main's warnings, saying
  what the restriction does and that running unrestricted, or an Optimised battery setting, lifts
  it, with Let it run unrestricted, the operating system's request, and no Not now. It shows above
  New recording and above the running recording alike.
- **Meanwhile the battery suggestion and the offer's line about battery optimisation are not
  shown**: the warning already says what the battery settings must be.
- **A stop recorded as `PACKAGE_STATE_CHANGE` is named "put to sleep or disabled"**, in a
  recording's row, in the notice that it stopped and in the offer to resume, in place of "cause
  unknown", and it is offered rather than resumed by itself.
- A stop Restricted makes keeps its wording, "the app's service ended": the app writes the `end`
  record and says it at once, and naming its cause would need a new reason in the raw format.

## Rejected

**Refusing to start while restricted.** A recording with the app in front still runs, and the
warning already stands above New recording.

**Only naming the cause afterwards.** The first recording the restriction ended would be lost
without any warning, and deep sleep is not said until the app is opened.

**Leaving it until the other battery settings had been tried.** Deep sleep was seen ending a
recording silently, which `AGENTS.md` asks the app to guide the user out of.
