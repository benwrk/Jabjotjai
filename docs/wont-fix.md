# Won't fix

Faults found and deliberately left as they are, so the next review does not report them again as
new. **Curated, as the backlog is**: delete an entry once it is fixed or stops being true, and move
it to `docs/backlog.md` once what would change the answer happens.

An entry says what is wrong, why it is left, what would change that, and who closed it when. A
choice between options with a real tradeoff goes in `docs/decisions/` instead.

## A recording binned while the device's clock was wrong can be deleted early

A recording moved to the bin while the clock is wrong, such as set back before network time
arrives after a start-up, gets a `deleted_wall_ms` in the past, and the bin deletes it permanently
the next time the app opens with the right clock (`RecordingBin.purge`). Left because it needs the
clock wrong at the moment of binning, which network time corrects soon after start-up, and the
owner chose to bin it, so only the 30 days to change their mind are lost. Would change if a binned
recording is ever found deleted early. Found by a review of the capture code, traced from the code,
not seen; closed by the owner on 2026-12-01.

## A cut-short ending note is never written again

Recovery writes the ending note with a plain `writeText` (`CaptureRecovery.inspect`), so a process
killed or a power cut in that instant leaves a torn note, and a note that exists is never written
again: that segment stays "cannot tell" for good, never offered, and the watchdog says only that it
cannot tell. Left because the note is a few hundred bytes written once per stopped segment, the
recording itself is untouched and listed, and what is lost is the one-tap resume. Would change if a
torn note is ever found. Found by the same review, traced from the code, not seen; closed by the
owner on 2026-12-01.

## A resume whose file is never made loses the offer for the segment it continued

Resuming saves the new segment as the running one before its file exists (`CaptureService.start`);
if the file is never made, as when `RawWriter.create` throws, recovery clears what it remembered,
and the segment it continued is no longer offered. Left because the failure is said, in a
"Recording stopped" notice with its reason (decision `0045`), and the earlier segment's file stays
and is listed; only the one-tap resume is lost.
Would change if it is ever seen. Found by the same review, traced from the code, not seen; closed
by the owner on 2026-12-01.

## Two files with the same segment id are listed as one, silently

`RecordingIndex.join` drops a second file whose header names the same segment id, without saying
so. Left because the app cannot write one: a segment id is its start time plus a random suffix.
Would change once the app reads files it did not write itself, such as from an import or a sync.
Found by the same review, traced from the code; closed by the owner on 2026-12-01.
