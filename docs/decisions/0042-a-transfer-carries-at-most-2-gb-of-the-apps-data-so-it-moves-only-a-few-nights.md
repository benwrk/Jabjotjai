---
number: 0042
title: 'A transfer carries at most 2 GB of the app''s data, so it moves only a few nights'
status: Accepted
component: app
area: storage
date: 2026-12-01
---

# 0042 — A transfer carries at most 2 GB of the app's data, so it moves only a few nights

Corrects: `0019`

## Context

Decision `0019` lets a device-to-device transfer take the recordings, and rested in part on a
transfer having "no stated limit". Android's backup testing guide states one: "transfer has a much
larger data size limit of 2 GB, compared with 2 MB for cloud backup"
(developer.android.com/identity/data/testingbackup, last updated 2026-02-26, read 2026-12-01). The
Auto Backup page `0019` quotes gives cloud backup 25 MB; the two pages disagree there, which does
not matter to the app, whose cloud backup is the display settings, a few hundred bytes.

A night recorded is about 310 MB, so 2 GB is about six nights.

On 2026-12-01 a transfer to a second device was tried on two emulators (Android 17, userdebug):
the local transport flagged as a transfer on one, its backup set moved to the other, which was then
set up from it, and the app installed there. Both segment files arrived byte for byte, with the
display settings and without `capture.xml`, and the app listed both recordings as on the first
device. Only 57 kB was moved: the local transport refuses more than 25 MB for an app whatever the
flag, so a real night, or the 2 GB limit, could not be tried that way.

## Decision

- What `0019` decided stands: a transfer takes the recordings and the display settings, and never
  `capture.xml`.
- A transfer is not relied on to move a user's recordings. Past about six nights they exceed the
  limit, and what Android then does with the app's data, whether it moves part of it or none, is
  not documented on that page and not known. The README does not promise that a transfer moves
  them; keeping recordings past a change of phone is for export or sync (`docs/backlog.md`, "Shape
  how recordings are stored, reach the user's own cloud, and stream live").

## Open

What a transfer does with an app whose data is over 2 GB, and whether Samsung's Smart Switch,
Samsung's own tool for moving to a new phone, goes through Android's transfer at all.
