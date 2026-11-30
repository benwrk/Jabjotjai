---
number: 0031
title: "setup-gradle's old cache entries are not restored by the new steps"
status: Accepted
component: repo
area: tooling
date: 2026-12-01
---

# 0031 — setup-gradle's old cache entries are not restored by the new steps

Corrects: `0030`

## Context

Decision `0030` said that the prefix of setup-gradle's own entries, as a further restore key,
would let the first run after the switch start warm. It did not. The first run, 46476349014 on
2026-12-01, logged "Cache not found for input keys: gradle-Linux-X64-3718d4ca…,
gradle-Linux-X64-, setup-java-Linux-x64-gradle-", while an entry
`setup-java-Linux-x64-gradle-3718d4ca…` of 590.66 MiB, saved by setup-gradle 17 minutes earlier,
was listed by `gh cache list`.

The likeliest explanation is that `actions/cache` restores only entries saved with the same
paths, and setup-gradle saved its entries with other paths. Mechanism unconfirmed: no
documentation read says so.

## Decision

- **The restore key for setup-gradle's entries is removed.** CI restores only entries its own
  save step wrote.
- Everything else in `0030` stands. The first run started empty, passed without meeting a 429,
  and saved the first such entry, so later runs whose build files change restore from it.

## Rejected

**Keeping the restore key until setup-gradle's entries are evicted.** It matched nothing, so it
only made the step's configuration claim something it did not do.
