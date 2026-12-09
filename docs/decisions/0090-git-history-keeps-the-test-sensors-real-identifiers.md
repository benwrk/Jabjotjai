---
number: 0090
title: "Git history keeps the test sensor's real identifiers"
status: Accepted
component: repo
area: process
date: 2026-12-08
---

# 0090 — Git history keeps the test sensor's real identifiers

Corrected: the test sensor's id gives away its public address, not every address it is reached at,
which this entry said of every H10 without a source. Its public address is Polar Electro's registered
prefix, `A0:9E:1A`, followed by the id's first six hex digits, as an id `A1B2C3D4` would give
`A0:9E:1A:A1:B2:C3`; a second bond the phone holds with the same strap, at a static random address,
shares nothing with the id. Seen on that one H10 alone, in the headers of its segments copied off the
test phone, compared on 2026-12-09: 200 name the public address and 1 the random one. Whether every
H10's id gives its address the same way is not known. The prefix is Polar Electro Oy's in IEEE's registry,
as Wireshark's list of it gives it (wireshark.org/download/automated/data/manuf, read 2026-12-09). No
Polar document found says so: its page on where to find a device's id and serial number names no
address (support.polar.com/en/support/where_can_i_find_the_serial_number_of_my_polar_device, read
2026-12-09).

## Context

The repository is public (decision `0014`). The tree now names the test sensor only by placeholders,
`A1B2C3D4` and `00:11:22:33:44:55` (`AGENTS.md`, "What committed artefacts may not contain"), and the
recordings kept as test references have its identifiers replaced (decision `0035`). Git history, the
release tags and every clone still hold its real id and Bluetooth addresses from before that, and its
id gives its public address away.

Taking them out means rewriting the history: every commit after the first that held them gets a new
hash, the branch is force-pushed, every release tag is moved to a commit that is not the one its release
was built from, and every clone has to be made again.

## Decision

**The history is left as it is.** The identifiers stay in commits made before the rule, and the rule
keeps them out of every commit from now on.

## Rejected

**Rewriting the history to take them out.** It would force every clone to be made again and move every
tag off the commit its release was built from, against `AGENTS.md`'s "fix forward rather than
force-pushing", as decision `0035` already holds for a reference recording. And copies made before the
rewrite would still hold the identifiers.

## Consequences

- The backlog's "Decide whether to rewrite history to take out the test sensor's real identifiers" is
  done.
