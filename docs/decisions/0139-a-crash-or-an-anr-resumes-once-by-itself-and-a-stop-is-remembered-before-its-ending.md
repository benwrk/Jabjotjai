---
number: 0139
title: 'A crash or an ANR resumes once by itself, and a Stop is remembered before its ending'
status: Accepted
component: app
area: capture
date: 2026-12-12
---

# 0139 — A crash or an ANR resumes once by itself, and a Stop is remembered before its ending

Amends: `0013`, `0044`, `0058`

## Context

Since `0013`, a recording stopped by a crash, a native crash or an ANR has been offered, never resumed
by itself, "where resuming by itself could repeat the crash"; `0044` held the watchdog to the same, and
`0058` kept it. The capture service runs in the app's process with the screens (decision `0119`, and
the backlog's "Decide whether capture runs in a process of its own"), so any crash of a screen ends the
recording with it, and so does an ANR that the user closes through Android's dialog, which ends the
process. Overnight nobody answers the offer, and the recording stays stopped until morning, though
the operating system creates the capture service again seconds after a crash (`docs/spec.md` 0.13 item
12) and could have resumed it.

What a crash loop looks like in the files: each segment ends in a crash soon after it starts, and
continues one that ended in a crash too. The ending note beside each segment's file holds the
operating system's record of how its process ended (decision `0013`), so whether the segment a stopped
one continues also crashed can be read from the files alone.

A Stop's ending runs on the capture thread after the Stop is asked (decision `0119`). A process that
ends during it, by a crash or the operating system, left the segment remembered without its `end`
record, and recovery took it for a stop nobody chose: resumed by itself after the operating system's
stop, and, with crashes now resumed, after a crash too, though the user had asked for the recording
to end.

## Decision

- **After an exit recorded as a crash, a native crash or an ANR, the recording resumes by itself
  once**: by the capture service the operating system creates again and by the watchdog, as for a stop
  the operating system made, and only where the app may start capture from the background (decision
  `0045`). An ANR closed through Android's dialog resumes too; the user taps Stop to end the recording.
- **Never if the segment it continues also ended by a crash or an ANR**, as its ending note says: two
  crashes in a row are taken as a loop, and the second is offered as before. A crash after a segment
  that ended any other way resumes again, so "once" counts consecutive crashes, not crashes per
  recording.
- **Nor where a resume of it never made its segment**, as when the resumed start crashed before its file
  held its first line: the same segment is then remembered again (decision `0111`), with nothing in the
  files to count a second crash by, and it would be resumed at every start of the service. It is said as
  not resumed, with Resume, as such a resume is.
- **Everything else keeps its rule.** The boot receiver says a crash before a restart rather than
  resuming it, the update receiver resumes only an update's recent stop, Main offers what it finds, a
  failed write ends the recording and offers it (decision `0081`), and a start without Bluetooth says
  it could not resume.
- **A Stop is remembered on disk before its ending starts**, beside the segment the app remembers,
  written at once, and the watchdog is disarmed. A segment so marked whose process ended before the
  ending was done is taken as stopped by the user: never resumed, never offered, its file noted as any
  segment without its `end` record is (decision `0013`), and the count of start-ups kept for it
  forgotten, as a Stop forgets it (decision `0120`). Where the ending ran and only its `end` record
  could not be written, the mark goes, and the segment stays offered as before.

## Rejected

**Resuming every crash.** A crash that comes back at each start would resume all night, each segment
seconds long, and the notice and the offer would never stand still.

**Counting crashes per recording in what the app remembers.** What is remembered goes when the offer is
answered or the recording resumed, and with the app's data; the ending notes already say how each
segment ended, beside it, for good.

**A time limit between resumes**, such as none within ten minutes of the last. Another threshold to
choose, and a crash an hour into each segment would still loop all night; two crashes in a row is what
a loop leaves in the files.

**Leaving a Stop to the `end` record alone.** A crash during the ending, which a resume after a crash
now acts on, would resume a recording the user stopped.

## Consequences

- `docs/spec.md` 0.14 gains the item; 0.3 item 3 and 0.13 item 12 point at it.
- A recording that crashes again straight after its resume is offered after two segments, the second
  seconds or minutes long.
- The tests that pinned a crash as offered now pin a first crash as resumed and a second in a row as
  offered; those that used a crash as a stop that does not resume use a crash straight after a crash.
- A crash in a screen still ends the segment, and the time until the operating system creates the
  service again is an interruption. Whether capture runs in a process of its own stays open in the
  backlog.
