---
number: 0064
title: 'The gap count is the recording''s dropouts, each counted once as it begins, and a recording says what they lost'
status: Accepted
component: app
area: ui
date: 2026-12-05
---

# 0064 — The gap count is the recording's dropouts, each counted once as it begins, and a recording says what they lost

Amended by: `0078`
Resolved by: `0078`, `0079`

Settled at the owner's request that a backlog question with a clear winner be settled and noted down
for review: `docs/backlog.md`, "Decide what the gap count counts".

## Context

The gap count on the monitor's top bar, in the notification and on Main's card ("Gaps N") was the
number of `gap` records in the segment being written. That said less than it seemed to:

- A `gap` record is one stream's, so one disconnection added up to three, for ECG, motion and heart
  rate. On the test phone on 2026-12-01, two Bluetooth trials left the count at 6
  (`docs/observations/scrubbing-the-monitor-on-the-test-phone.md`).
- A record is written when its stream resumes, so the count did not move during an outage, and a
  dropout still open at Stop, listed only in the end record's `open_gaps`, was never counted. On the
  test phone on 2026-11-28, Bluetooth switched off for 6 s moved the count from 0 to 3 only once the
  streams resumed (`docs/backlog.md`).
- It started again at 0 in each segment of a resumed recording, though its tip said "Gaps in this
  recording", and it did not count interruptions. On 2026-12-01 a test recording resumed into seven
  segments was "interrupted 6 times, 20s not recorded" on Main while the card and the monitor showed
  a count of 0.
- A record's `reason` is whichever the SDK reported first for that stream. In
  `raw-reference/2.1/20261130T160236Z-f075.jsonl` ECG and motion failed 23 ms before the disconnection
  was reported the first time, so their gaps say `stream_error`, and after it the second time. Seen in
  that one recording; why the SDK's order varies is unconfirmed.

A review of the app on 2026-12-05 found two more things about what a recording is said to have lost:

- A finished recording's row on Main and its page said only its interruptions. A night with four
  hours out of the sensor's range, the app running throughout, read as whole: eight hours, nothing in
  amber, "Interrupted: Never". The raw file held the right gap records; nothing read them, since Main
  reads only each file's first and last lines.
- The time an interruption lost ended at the next segment's header, but nothing is received until
  the sensor is connected again, and no gap record covers that wait, since a gap opens only for a
  stream that has delivered in its segment. In the repository's reference pair
  (`raw-reference/1.2/`, `3af1` and `5794`) the interruption read 173,939 ms where nothing was
  received for 178,608 ms; a recording resumed while its sensor was off until Stop five hours later
  read as about a second lost.

`AGENTS.md` and decision `0022` define the words: a gap is any time not recorded; a dropout is the
connection lost, or a stream failed, while the app went on capturing, stored as `gap` records; an
interruption is the app stopped between two segments. Decision `0022` rejected "gap" alone, "with
no word for its causes: an interruption and a dropout are found, counted and fixed differently".

## Decision

- **The count is the recording's dropouts.** A dropout begins when the first stream goes out, at the
  `disconnected` event or the `stream_error` that opens a gap, and ends when the last stream is back,
  at its `gap` record or its next frame. Streams out together are one dropout, whatever the order the
  SDK reported them in, and a stream that fails alone is one too. It is counted as it begins, so a
  dropout still going on, or open at Stop, is in the count, and the count moves when the connection is
  lost rather than when it comes back.
- **Across the whole recording**: every segment's dropouts, on the monitor, in the notification and on
  Main's card alike. In the past, the monitor shows the recording's dropouts up to the playhead, the
  earlier segments' included.
- **Interruptions apart.** They are not in the count; Main's card and rows go on saying them, with the
  time they lost.
- **Called "Dropouts"**: "Dropouts 2" in the notification and as a screen reader hears the card, and
  "Dropouts in this recording: 2" in the monitor's tip. The icon stays, amber while the count is above
  0.
- **A recording says what its dropouts lost**, beside its interruptions and in amber, on Main's rows,
  the running recording's card, the bin and its page: "dropped out 2 times, 4h00m not recorded". The
  time runs from the last frame before the dropout of the first stream to go out to the first frame
  after it of the last to come back, so streams out together are counted once; one open at a segment's
  end runs to its last line, and one still going on to now.
- **An interruption lasts until the resumed segment's first frame**, or to its end if it never
  received one, rather than until its header.
- **Not counted**: samples lost while a stream stayed connected, a stream that falls silent while
  connected (decision `0028`, which stays as it was: a silence may end with every sample arriving
  late), the wait for a recording's first frame after Start, and a stream that never delivered in
  its segment while another did, such as ECG found unavailable from a resumed segment's start with
  heart rate going on (decision `0057`): no gap opens for a stream that has not delivered
  (`SegmentCapture.openGap`). A silent stream that is started again, after 20 s silent while
  another delivers (decision `0057`), is written as a `stream_error` and gets a gap from its last
  frame, as a stream that fails does, so that one is a dropout, its silence included.
- **Each finished segment's dropouts are counted once**, by reading its whole file, and the count is
  kept in the app's cache (`cache/dropouts/<segment>.dropouts.json`), used only while the file has
  the length it had when counted and the counting rules have not changed. Android "will automatically
  delete files in this directory as disk space is needed elsewhere on the device" (`Context.getCacheDir`,
  SDK 37 source, read 2026-12-05); a count deleted is worked out again. Nothing in the raw format
  changes.

## Rejected

**Counting `gap` records**, as before: three for one disconnection, only once it was over, and none for
one open at Stop.

**Counting `disconnected` events, or gaps whose reason is `disconnected`.** A stream that fails while the
connection holds is a dropout too, and the reason is only whichever the SDK reported first: in the 2.1
reference, counting by reason would have taken the first disconnection for heart rate's alone.

**Counting interruptions into the same number.** One number for two things the words keep apart, and the
interruptions are already said with the time they lost wherever the recording is.

**Keeping the name "Gaps"** for a count that leaves out interruptions. A gap is any time not recorded,
interruptions included, so "Gaps 0" on a recording interrupted six times reads as nothing missing, as on
2026-12-01.

**The time lost, in place of the count, on the monitor's top bar and in the notification**, the backlog's
other candidate. It grows every second of a dropout, where the bar keeps each number to a fixed width and
the notification is posted again only when what it says changes; the card, the rows and the page give the
time.

**Each segment's own count in the past**, as `docs/spec.md` 0.13 item 20 had it. The live count is the
whole recording's, and the same moment has to read the same live and rewound.

**Keeping each segment's count beside it in `files/raw/`**, as `<segment>.dropouts.json`. It would move
with the recording to the bin and in a transfer, but it is worked out from the raw file and can be again,
and where files derived from a recording are kept is not yet settled (`docs/backlog.md`, "Shape how
recordings are stored and described").

**Reading every file at each listing, keeping nothing.** A night is about 310 MB, read at 60 to 70 MB a
second on the test phone (`EarlierTrends.kt`, 2026-11-27), so seconds a night every time Main is opened.

**Writing the count into the raw file or its ending note.** A change to the format, for what can be read
from the file as it is.

## Consequences

- `docs/spec.md` changes: 0.1 item 4, 0.2 item 3, 0.3 items 8 and 9, 0.8 items 4 and 6, 0.10 items
  10 and 11, 0.12 items 2 and 4, and 0.13 items 20 and 23 name the gap count or what a recording lost.
- The first time Main is opened after this, every finished segment is read once in the background,
  newest recording first; its row says what its dropouts lost once that is done.
- An earlier segment of the running recording that cannot be read is left out of the count the
  monitor and the notification show, which hold the most that is known, while Main's card and the
  recording's page say its dropouts are not known, as a finished recording's row does. One whose
  file is not on the device is left out as a recording's missing beginning is, without a failure.
- `README.md` names the gap count, and changes with the release that brings this.

## Undoing it

Nothing stored changes, so undoing it is a change of code alone: count `GapRecord`s again in
`CaptureStateTracker`, give the count back its name in `strings.xml`, drop the dropouts from the rows'
details and the page, and end an interruption at the next header again. The kept counts in
`cache/dropouts/` can be deleted with nothing lost.

## Open

- Whether a silence (`stream_silent` to `stream_heard`) counts as time not recorded. Decision `0028`
  says it is not a gap; whether samples were lost in it is read from the sensor timestamps either side.
- Whether the wait for a recording's first frame after Start counts as time not recorded, as it now
  does after a resume.
- Whether a stream that never delivers in a segment while another does counts as time not recorded:
  a resumed segment whose heart rate comes back but whose ECG stays unavailable for hours says an
  interruption of a few seconds and no dropout.
- The words "dropped out 2 times" and "Dropouts", which are the owner's to judge.
