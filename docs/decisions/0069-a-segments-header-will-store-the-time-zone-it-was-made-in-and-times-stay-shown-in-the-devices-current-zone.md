---
number: 0069
title: 'A segment''s header will store the time zone it was made in, and times stay shown in the device''s current zone'
status: Accepted
component: app
area: storage
date: 2026-12-08
---

# 0069 — A segment's header will store the time zone it was made in, and times stay shown in the device's current zone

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

- **Each segment's header will store the zone the device was in when the segment started**: the
  zone's id, such as `Asia/Bangkok`, and its offset from UTC at that moment. The offset says what
  the local time was without a time zone database; the id says which zone it was, which an offset
  alone does not. It is an optional field, so a minor schema change, made as
  `docs/rules/raw-format.md` says.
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

**An offset alone, as Health Connect stores.** It cannot tell two zones with the same offset
apart, or say which zone's rules applied.

## Consequences

Every recording made before it is built stays without its zone. A segment that runs across a change
of zone records only the zone at its start, unless the open question below adds a record for the
change.

## Open

- Whether a change of the device's zone during a segment gets a record of its own, or the zone at
  the start is enough.
- When it is built. It can share its schema change with storing the build's commit, if the owner
  chooses that (`docs/backlog.md`, "Decide whether a segment's header names the commit of the build
  that wrote it").
