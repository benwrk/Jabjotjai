---
number: 0069
title: 'A segment''s header will store the time zone it was made in, and times stay shown in the device''s current zone'
status: Accepted
component: app
area: storage
date: 2026-12-08
---

# 0069 — A segment's header will store the time zone it was made in, and times stay shown in the device's current zone

Amended by: `0079`
Resolved by: `0079`

## Context

Every wall-clock time a raw file holds is UTC: `wall_ms` counts milliseconds since 1970-01-01 UTC,
and a segment's name is its start time in UTC (`docs/raw-format.md`). The app shows times in the
device's current zone. No file says which zone a recording was made in.

A review of the app on 2026-12-05 found that this cannot be added afterwards. The UTC instants stay
exact, but once the device has changed zone, or the files are read on another device, a recording's
local time of day, and so the day it is listed under, can be worked out only from knowing where
its wearer was.

Others keep the zone beside UTC times, whichever zone they show:

- Health Connect gives each record a `startZoneOffset` and an `endZoneOffset`. Its guide works them
  out from the device's zone at the record's time, `ZoneId.systemDefault()`, and warns against
  defaulting them to UTC
  (developer.android.com/health-and-fitness/health-connect/write-data, "Time zone handling", read
  2026-12-08).
- Strava's activities carry a `timezone`, such as `"(GMT-08:00) America/Los_Angeles"`, and a
  `utc_offset` beside the UTC `start_date`, in the API reference's sample responses
  (developers.strava.com/docs/reference, read 2026-12-08).

## Decision

The owner's, 2026-12-08.

- **Each segment's header will store the zone the device was in when the segment started**, as the
  zone's id only, such as `Asia/Bangkok`. With a time zone database the id gives the offset from
  UTC at any instant of the segment, across a switch to or from summer time too. It is an optional
  field, so a minor schema change, made as `docs/rules/raw-format.md` says.
- **All times in the file stay UTC**, as now.
- **The app keeps showing times in the device's current zone.** The stored zone changes nothing on
  screen.
- **Not built yet.** `docs/backlog.md`, "Store the time zone in a segment's header", holds the work.

## Rejected

**UTC only, with no zone stored.** The owner's first idea, 2026-12-08. Every time would be exact,
but a recording's local time of day would be lost after a change of zone, and could not be added
to recordings already made.

**Showing times in the zone a recording was made in.** The owner prefers the device's current
zone, as the app shows today. Storing the zone leaves this, or noting the zone beside a time, open
for later.

**The offset at the start beside the id**, as Strava stores both. The owner, 2026-12-08: two
values that can disagree are two sources of truth, and the id already gives the offset. They
would disagree only if the device's time zone database and the reader's held different rules
for that moment, and a recording will be read on many devices in many places, so an out-of-date
database on the one that recorded it should not be written into the file.

**An offset alone, as Health Connect stores.** It is right only at the moment it was taken, so a
segment running across a switch to or from summer time would show its later times an hour out, and
it cannot tell two zones with the same offset apart.

## Consequences

The local time a reader works out follows the reader's time zone database. If the device lacked an
update for a change in a zone's rules, its clock showed a local time that differs from the one a
reader with the update works out; the file keeps no record of what the device's clock showed.

Every recording made before it is built stays without its zone. A segment that runs across a change
of zone records only the zone at its start, unless the open question below adds a record for the
change.

## Open

- Whether a change of the device's zone during a segment gets a record of its own, or the zone at
  the start is enough.
- When it is built. It can share its schema change with storing the build's commit, if the owner
  chooses that (`docs/backlog.md`, "Decide whether a segment's header names the commit of the build
  that wrote it").
