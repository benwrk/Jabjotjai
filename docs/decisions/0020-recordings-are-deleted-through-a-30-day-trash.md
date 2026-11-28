---
number: 0020
title: 'Recordings are deleted through a 30-day trash'
status: Accepted
component: app
area: storage
date: 2026-11-28
---

# 0020 — Recordings are deleted through a 30-day trash

Amended by: `0022`

## Context

Until 0.8 the app had no list of recordings and no way to delete one: every file stayed in
`files/raw/` until the app was uninstalled. On the test phone, 90 files had made 31 recordings by
2026-11-28, once each file was joined to the one it continues; 11 of them ran under two minutes,
and two recorded nothing, one whose strap never connected in 3 minutes and one stopped 11 s after
starting, while still connecting.

The owner (2026-11-28): deleting should be allowed from the list, with some degree of
recoverability, and asked whether a 30-day trash is the usual. It is a common default:

- Android's own trash for shared media keeps a trashed item until its `DATE_EXPIRES`, 30 days by
  default (developer.android.com's `MediaStore.MediaColumns` reference and XDA's article on Android
  11's trash, as summarised by a web search, 2026-11-28; not read word for word).
- Google Photos cut its trash from 60 days to 30 (9to5google.com, 2026-09-08).

The owner's first thought for a recording with nothing in it was not to save it at all; on the
options below, the owner chose that it goes straight to the trash, and that the user is told.

## Decision

- **Delete moves a whole recording to the trash**: every file it was resumed into, with their
  ending notes, as `files/trash/<session>/`, named by the recording's first file. The files are
  moved, not rewritten, so their bytes and checksums stay as they were; a small note beside them
  records when they were deleted.
- **The trash restores a recording or deletes it for good**, the latter after asking. A recording
  is deleted for good when the app is opened 30 days or more after it went to the trash; nothing
  runs in the background for it.
- **The recording being captured cannot be deleted.** Deleting one that the app is offering to
  resume withdraws the offer, since resuming would name a file that is no longer there.
- **A recording in which nothing was recorded goes to the trash when it stops**: no ECG,
  accelerometer or heart-rate frame in any of its files. Main says so, with Restore.
- **The trash is in neither the cloud backup nor a phone-to-phone transfer**, which take only
  `files/raw/` and the display settings (decision `0019`).

## Rejected

**No deleting at all.** `AGENTS.md`'s "keep everything" binds what the app throws away while
writing, not what the user may remove. Without deleting, test captures crowd the list and a night
of about 300 MB stays on the phone for good.

**Deleting at once.** One mistaken tap would lose a night irreversibly; health data is not something
to lose to a slip.

**Android's media trash** (`MediaStore.createTrashRequest`). It is for items in the media store,
the index of shared storage; recordings are in the app's private storage, which the media store
does not index, and moving them out to use it would hand health data to shared storage.

**Deleting single files of a recording.** The files after it name one that is gone, so the
recording's start, and its heart-rate and RR history before that point, would be lost from view
(`earlierCaptures` stops where the chain breaks).

**Not saving a recording that captured nothing.** The file is started at Start, before anything is
known to arrive, so that connection attempts are written through like everything else; holding them
in memory until a frame came would lose them to a crash. And an attempt that never connected is
itself evidence: a file that silently never existed reads as no recording having been tried.

## Consequences

- A recording in the trash still takes its space until it is deleted for good, which the free-space
  warning in `docs/backlog.md` has to count.
- A delete interrupted part-way, by the app being killed between moving two files, leaves the
  recording split between `files/raw/` and the trash. Nothing is lost: the part left in the list
  shows as a shorter recording, and restoring the trashed part joins it again.
