---
number: 0058
title: 'Any end but Stop can be resumed, and only a recent stop resumes by itself after an update'
status: Accepted
component: app
area: capture
date: 2026-12-05
---

# 0058 — Any end but Stop can be resumed, and only a recent stop resumes by itself after an update

Amends: `0013`, `0044`, `0045`

## Context

A review of the app on 2026-12-05 found ways a recording that stopped was lost to the user though its
file was whole. Where not said otherwise they were traced from the code.

- A segment the app ended itself, because capturing failed or because the operating system stopped
  its service, was forgotten as one Stop ended. Its notice had no Resume and Main offered nothing, so
  going on meant a new recording with no link to the first. One UI's Restricted battery setting ends a
  recording this way (decision `0047`, Evidence).

## Decision

- **A segment stays remembered unless Stop ended it.** One the app ended itself, with an `end` record
  whose reason is `error` or `service_destroyed`, is offered as any other stop is, in its notice and
  on Main, and its recording goes on in a new segment that continues it. It never resumes by itself.

## Rejected

**Resuming by itself after a failed write.** Not decided here: it is the owner's choice. A full disk
would fail the next segment too.
