---
number: 0098
title: 'The pause before connecting again for a missing stream grows to a minute at most'
status: Accepted
component: app
area: capture
date: 2026-12-09
---

# 0098 — The pause before connecting again for a missing stream grows to a minute at most

Amends: `0080`

## Context

Decision `0080` gets a missing stream back by disconnecting the sensor and connecting it again, after
a pause of 5 s that doubles each time up to 10 minutes, and goes back to 5 s for a stream that goes
missing a minute or more into a connection. So the pause grows only while a stream goes missing again
within a minute of each connection, and each disconnection costs every stream a few seconds: the
gym session of 2026-12-08 lost 10 s to one disconnection with a failed connection in it
(`docs/observations/updates-during-a-recording.md`).

A review found the pauses growing four times each time instead of twice: the link took the next
pause as it asked for each disconnection as well as before it. The question then was whether they
should grow that far at all, since getting every stream back soon matters more than keeping the
others recording through it (`0080`).

## Decision

**The pause grows to a minute at most**: 5, 10, 20 and 40 s, then a minute each time, still going back
to 5 s for a stream that goes missing a minute or more into a connection. Each disconnection the link
makes takes one pause, and only one.

## Rejected

**Up to 10 minutes, as `0080` chose.** A stream that could come back would wait up to 10 minutes to.

**Two minutes.** Half the cost to the other streams of a stream that never comes back, for twice the
wait for one that does.

**No growing: 5 s each time.** A stream that fails on every connection would cost the others a few
seconds every few seconds, about half of all they record.

## Consequences

- A stream that fails on every connection costs the others a few seconds a minute, about a tenth of
  what they record, for as long as it keeps failing.
- `docs/spec.md` 0.13 gains item 70, in place of item 63's 10 minutes.
- `StreamFailuresTest` checks the pauses, and `KeepsConnectingTest` the time from each connection to
  the disconnection that follows, so pauses that grow four times each time fail it.
