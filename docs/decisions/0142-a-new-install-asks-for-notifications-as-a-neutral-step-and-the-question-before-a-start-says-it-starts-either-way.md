---
number: 0142
title: 'A new install asks for notifications as a neutral step, and the question before a start says it starts either way'
status: Accepted
component: app
area: ui
date: 2026-12-12
---

# 0142 — A new install asks for notifications as a neutral step, and the question before a start says it starts either way

Amends: `0046`

## Context

Decision `0046` has Main say that notifications are off, in a panel titled in amber, for as long as they are.
On a new install the permission has not been asked for yet, so the first thing Main showed was a warning,
"Notifications are off", about a choice nobody had made. And the question before a start said what is lost,
with Allow and Not now, but not that the recording starts either way, which both buttons did: Not now read as
declining the recording too.

## Decision

- **Until notifications have been answered, Main's panel is a neutral step**: "Allow notifications", what
  they are for, "They show a recording while it runs, and tell you if one stops.", and Allow, tonal, which
  shows the operating system's dialog. Its title is in the text's own colour, not amber.
- **Answered means** the permission refused when the app asked (the refusals decision `0046` counts), or seen
  given since, as the permission taken back in the settings later is a refusal too, or a channel turned off.
  From then on the panel is `0046`'s warning, as before.
- **The question before a start says the recording starts either way**, after what is lost, and its buttons
  say what each does: Start without, and Allow and start. What each does is as before (decision `0046`).
- **Dismissing the question, by Back or a tap outside it, still starts nothing**, as decision `0046` has it.
  The words "either way" are about the two buttons. The dialog adds no line about dismissing it: closing with
  nothing done is what Back and a tap outside do to every dialog in the app.

## Rejected

**The neutral step with Not now**, as the battery suggestion has (decision `0040`). Decision `0046` turned
that down for the warning: a stop not said can lose a night, and nothing would bring the panel back. The same
holds before the first answer.

**Asking with the operating system's dialog as Main first opens.** The dialog carries no reason (decision
`0046`), and two refusals end it for good.

**`shouldShowRequestPermissionRationale` to tell a refusal**, as `0046` already turned down: what it returns
is not set out in the documentation. The app keeps its own count and its own record of the permission seen
given.

## Consequences

- `docs/spec.md` 0.14.
- `NotificationsOff.answered`, from the refusals counted and the permission once seen given
  (`NotificationRefusals`).
