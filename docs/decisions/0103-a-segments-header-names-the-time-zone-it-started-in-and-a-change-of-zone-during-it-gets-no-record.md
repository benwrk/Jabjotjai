---
number: 0103
title: 'A segment''s header names the time zone it started in, and a change of zone during it gets no record'
status: Accepted
component: app
area: storage
date: 2026-12-09
---

# 0103 — A segment's header names the time zone it started in, and a change of zone during it gets no record

Resolves: `0069`

## Context

Decision `0069` stores in each segment's header the zone the device was in when the segment started,
as the zone's id, and leaves open whether a change of the device's zone during a segment gets a
record of its own. Decision `0079` puts the zone in schema 3.0, with the build that wrote the segment
and `gap` renamed `dropout`, so the question is answered before 3.0 is written: a record added later
is an additive change, a minor version, but a header field's name is fixed once files hold it.

How others keep the zone of an activity:

- Strava's activity has one `timezone`, such as `"(GMT-08:00) America/Los_Angeles"`, beside its UTC
  `start_date` (developers.strava.com/docs/reference, read 2026-12-09).
- A Garmin FIT activity file has one offset, from its activity message's `timestamp` and
  `local_timestamp`: "When both a date_time value and corresponding local_date_time value are
  provided, the time zone offset for the FIT file can be calculated"
  (developer.garmin.com/fit/articles/cookbook/datetime.html and Garmin's FIT SDK forum, read
  2026-12-09). Every FIT file seen from the watch used beside the app holds one activity message.
- Health Connect gives each record a `startZoneOffset` and an `endZoneOffset` (decision `0069`), so
  a record says that its zone changed, though not when.

A zone id already covers a switch to or from summer time within a segment: with a time zone database
it gives the offset at any instant (decision `0069`). A recording resumed after an interruption goes
on in a new segment, whose header names the zone at its own start.

## Decision

- **The zone at a segment's start is enough.** A change of the device's zone during a segment gets
  no record, and the header's zone stands for the whole segment, as Strava's `timezone` and a FIT
  file's offset do for an activity. Every time in the file stays UTC, and the screens keep showing
  times in the device's current zone (decision `0069`).
- **The header's field is `time_zone`**, after `start`: the id `java.time.ZoneId.systemDefault()`
  gives as the header is written, such as `"Asia/Bangkok"`, the id only and no offset (decision
  `0069`). Every 3.0 header holds it; no 1.x or 2.x header does.

## Rejected

**An event for each change of zone during a segment**, naming the new zone. It would place a
segment's later times in the zone the wearer moved into, a flight with the strap on, say, but nothing
the app shows or works out would read it, and neither Strava nor a FIT activity keeps more than one
zone. It can come later as an additive minor version, if something needs it.

**The zone at the segment's end as well**, in its `end` record, as Health Connect keeps an
`endZoneOffset`. It would say that the zone changed but not when, so a reader still could not place
the times between, and a segment the operating system stopped has no `end` record to hold it.

**`timezone` or `zone`** as the field's name. `time_zone` writes the two words the docs use in the
format's snake case, as `sensor_epoch` does.

## Consequences

- A segment during which the device changed zone has its local times worked out in the zone it
  started in, out by the difference between the two zones after the change. Its UTC times are exact
  whatever the zone.
- With this and `0079`, which settled when the zone is built, `0069` has no open question left.
