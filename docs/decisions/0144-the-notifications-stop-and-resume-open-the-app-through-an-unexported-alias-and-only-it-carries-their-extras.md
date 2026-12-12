---
number: 0144
title: "The notifications' Stop and Resume open the app through an unexported alias, and only it carries their extras"
status: Accepted
component: app
area: platform
date: 2026-12-12
---

# 0144 — The notifications' Stop and Resume open the app through an unexported alias, and only it carries their extras

## Context

The recording's notification's Stop opens the app with an extra that has the monitor ask "Stop recording?",
and the stopped recording's notice's Resume opens it with an extra naming the segment to resume (decisions
`0044` and `0045`). Both were intents to `MainActivity`, which is exported, as the launcher's entry must be. So
any app on the device could start it with either extra: put the question to stop over whatever the user was
doing, or resume a stopped recording, starting the capture service and the sensor, with no tap of the user's.
An exported activity can be started by "any app" (developer.android.com/guide/topics/manifest/activity-element,
`android:exported`, read 2026-12-08).

## Decision

- **The two actions open the app through `.NotificationAction`, an `<activity-alias>` of `MainActivity` that is
  not exported**: only the app, through its own notifications' pending intents, and the operating system can
  start it, since an unexported component "can be launched only by components of the same application,
  applications with the same user ID, or privileged system components" (same page).
- **`MainActivity` takes `EXTRA_ASK_TO_STOP` and `EXTRA_RESUME` only from an intent whose component is the
  alias**, and drops them from any other, as from another app's intent to the activity's own name.
- The notification's own tap, which only opens the app, stays an intent to the activity.

## Rejected

**An activity of its own for the two actions**, which would start `MainActivity`. It would be a second entry
to keep in step with the first, as for Recents and for the app's own Back, where an alias is the same activity
under another name.

**A permission of the app's own guarding the activity.** The launcher must be able to start it without one.

**Checking who sent the intent** (`Activity.getReferrer`, `getCallingPackage`). The referrer is what the
sender says it is, and the calling package is known only to an activity started for a result.

## Evidence

- `NotificationActionTest`, on an API 37 emulator: the Stop's extra through the alias asks, and through the
  activity's own name does not; the Resume's extra through the alias is taken, and through the activity's own
  name is not, whether the activity is started afresh or handed the intent while it shows, as the operating
  system hands a tap on a notification to the activity already open (`singleTop`).

## Consequences

- `AndroidManifest.xml`; `MainActivity.NOTIFICATION_ACTION` and `notificationAction`, which the capture
  service's notification and `StoppedNotification` build their pending intents from.
