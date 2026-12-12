---
number: 0058
title: 'Any end but Stop can be resumed, and only a recent stop resumes by itself after an update'
status: Accepted
component: app
area: capture
date: 2026-12-05
---

# 0058 — Any end but Stop can be resumed, and only a recent stop resumes by itself after an update

Amends: `0013`, `0044`, `0045`

Amended by: `0111`, `0120`, `0139`

## Context

A review of the app on 2026-12-05 found stops after which a recording did not go on, and the app did not
offer it, or went on when nobody wanted it. Traced from the code, except where said:

- A segment the app ended itself, because capturing failed or because the operating system stopped its
  service, was forgotten as one Stop ended. Its notice had no Resume and Main offered nothing, so going
  on meant a new recording with no link to the first. One UI's Restricted battery setting ends a
  recording this way (decision `0047`, Evidence).
- When only Android's system process restarts, as after a crash of its own, every app ends, every alarm
  goes and the boot broadcast comes again, but the device's uptime runs on. Going by that uptime, the app
  took the stop for one made since the start-up and did nothing. Seen on an API 37 emulator on 2026-12-05,
  the system process restarted with `am hang --allow-restart`: no exit was recorded, the broadcast came
  about a minute later, and the recording stayed stopped with nothing said.
- A recording waiting for its sensor writes nothing, so a restart after 10 minutes of waiting read as a
  stop long before it, and was said, at the wrong time, where it should have resumed.
- After a restart, a recording of which the app could not tell whether it stopped, as on a device still
  full, read as nothing having stopped.
- After an update, any remembered stop that resumes by itself was resumed, and on opening the app any an
  update had made, however long before. A recording stopped a day ago, said and left, went on by itself
  with the strap off, and the day between counted towards its length for good.

## Decision

- **A segment stays remembered unless Stop ended it.** One the app ended itself, with an `end` record
  whose reason is `error` or `service_destroyed`, is offered as any other stop is, in its notice and on
  Main, and its recording goes on in a new segment that continues it. It never resumes by itself.
- **A start-up is told by Android's count of them** (`Settings.Global.BOOT_COUNT`), which counts a restart
  of only the system process too, and not by the uptime. The count is remembered with the segment when it
  starts and when its stop is first noticed, so each stop is acted on in one start-up, and the boot
  broadcast that follows a force-stop is told apart.
- **The app notes every minute that it is still capturing**, beside what it remembers of the segment and
  not in the raw file. That, or the last line if later, is when the recording stopped.
- **A stop that cannot be told is said once after a restart**, as the watchdog says it.
- **After an update, the app resumes by itself only a recording that an update stopped within the last
  hour.** An hour leaves room for an update whose broadcast never came and an app opened soon after; past
  it, the recording is offered.
- **A stop found by the service Android re-creates is said at once**, rather than by the watchdog some
  minutes later.
- **A resume that cannot make its segment leaves the recording offered.** The segment remembered before
  it is remembered again, and a new file whose first line could not be written whole is deleted at once:
  it holds nothing recorded, and kept it could only be listed as unreadable, or be continued by a later
  resume, which would split its recording for good. A file whose header reached it stays.

## Open

Whether a recording goes on by itself after a failed write, in the same file or in a new segment, and
for how long it is tried: a device that is full fails the next write too.

## Rejected

**Telling a force-stop's boot broadcast by `ApplicationStartInfo.wasForceStopped`.** It exists only from
Android 15, and does not tell whether a stop was already said.

**An event in the raw file every few minutes of waiting.** A change to the format, for something only the
next start of the app needs.

**Remembering a new segment only once its header is written.** A kill between the two would leave the
stopped segment remembered while a new one already continues it, so a later resume would make two
segments that continue it, listed apart.
