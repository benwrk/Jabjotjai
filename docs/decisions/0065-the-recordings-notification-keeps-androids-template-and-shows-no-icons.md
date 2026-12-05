---
number: 0065
title: "The recording's notification keeps Android's template and shows no icons"
status: Proposed
component: app
area: capture
date: 2026-12-05
---

# 0065 — The recording's notification keeps Android's template and shows no icons

## Context

The recording's notification says its readings in words: the heart rate, the last RR interval and the
connection on its first line, the gap count, the sensor's battery and skin contact on its second
(`docs/spec.md` 0.3 item 9). Main's card and the monitor show the same readings with icons beside
them, and the question was whether the notification should too.

Android's template has no place for an icon beside a value, so icons need a layout of the app's own,
a custom view. A custom view rules out a Live Update:

- `Notification.hasPromotableCharacteristics()` requires `!containsCustomViews()`, and "if this
  returns `false`, it will not" be promoted (SDK 37 source, `android-37.0`, read 2026-12-05).
- Android's guide lists among a Live Update's requirements "Must NOT have any customContentView set
  (no RemoteViews)", and answers why: "Custom notifications make consistent testing and UX difficult as
  their behavior differs significantly across Android versions and device manufacturers. Avoid custom
  notifications using RemoteViews" (developer.android.com/develop/ui/views/notifications/live-update,
  read 2026-12-05). Its overview "strongly recommend[s] using system templates for proper design
  compatibility on all devices" (developer.android.com/develop/ui/compose/notifications, read
  2026-12-05).

On the test phone (Galaxy S25, One UI 9), promotion kept the notification open in the shade with its
Stop showing, where without it One UI folded the notification to one line; it drew no status-bar chip
and did not keep the notification first (seen 2026-11-27, in `CaptureService`'s comment on the
request).

## Decision

Taken by an agent while the owner was away, so proposed, not accepted.

**The notification stays on Android's own template, with no custom view, so it shows no icons.** Its
readings stay in words, and its one icon is the status-bar icon it already has, the heart with the
heart rate in it, which the template draws from `setSmallIcon`. It keeps asking to be a Live Update.

An instrumented test checks that the notification as posted has the characteristics promotion needs.

## Rejected

**A custom layout with icons for RR, gaps, battery and contact.** It loses promotion, so on the test
phone the notification would fold to one line, and the folded custom view's room for a row of icons
was never seen. Android's guide advises against it for how differently devices draw it.

**`MetricStyle`, new in Android 17** (`Notification$MetricStyle`, since API 37.0 in the SDK's
`api-versions.xml`). It keeps a notification promotable, but each of its at most three metrics is a
value and a label, with no icon (`Notification.Metric(MetricValue, CharSequence)`, same file), and
the app runs from Android 13. It is a lead for showing values more plainly on Android 17, not for icons.

## Not known

What promotion does on devices other than the test phone, and how One UI would draw a custom layout
folded and open.

## To undo it

Draw the notification with `setCustomContentView` and `setCustomBigContentView`, after seeing both
views on the test phone beside the current notification, and write a new entry. The request to be a
Live Update then does nothing, and the instrumented test that checks the notification can be promoted
has to go with it.
