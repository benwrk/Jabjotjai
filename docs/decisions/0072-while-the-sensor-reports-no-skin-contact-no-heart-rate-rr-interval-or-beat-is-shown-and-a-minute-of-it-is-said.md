---
number: 0072
title: 'While the sensor reports no skin contact, no heart rate, RR interval or beat is shown, and a minute of it is said'
status: Accepted
component: app
area: capture
date: 2026-12-08
---

# 0072 — While the sensor reports no skin contact, no heart rate, RR interval or beat is shown, and a minute of it is said

Amends: `0052`, `0071`

## Context

Decision `0052` has a recording that receives nothing say so, and say it heard after a while, both for
a sensor asleep from the start and for "a strap that slips off at night"; decision `0071` brought that
notice to a minute. Both tell it by frames: the notice comes once no ECG, accelerometer or heart-rate
frame has arrived for a minute.

An H10 taken off its strap while the app is connected keeps sending all three (Evidence). Polar
documents that it shuts down only once it "is detach from the strap and it has no bluetooth
connection" (quoted in `docs/raw-format.md`, "Three clocks"), so while a recording holds the connection,
as the app keeps it (decision `0057`), the sensor does not sleep and its frames keep coming. What
changes is the `contact` field of its heart-rate records, which reads false while `contact_supported`
reads true, and the heart rate and RR intervals it reports then are not the heart's.

Until this decision:

- the monitor's top bar showed that heart rate and last RR interval dimmed, and Main's card, which
  has no RR interval, that heart rate (`docs/spec.md` 0.13 item 45); the notification showed them as
  any other ("167 bpm · RR 690 ms · Connected"), with the heart rate in its icon and chip;
- the beat beep and the heart's flash followed the beats the sensor reported;
- the notice never came, since frames kept arriving. A strap slipping off at night, the case `0052`
  was written for, went unsaid.

The heart-rate and RR rows already leave out values sent without skin contact by default, and draw
them dimmed when set to show them (`docs/spec.md` 0.7 item 5).

## Decision

The owner's choice, 2026-12-08:

- **While the sensor reports no skin contact, no heart rate and no RR interval are shown**: a dash in
  their place, with the no-contact indication, on the monitor, Main's card and the recording's
  notification. This replaces `docs/spec.md` 0.13 item 45's dimming for those readouts. The heart-rate
  and RR rows keep leaving such values out by default.
- **The beat beep and the heart's flash stop while there is no contact**, and come back with the first
  beat after contact returns.
- **A minute without skin contact is said as a minute with nothing received is** (decisions `0052` and
  `0071`): heard, on the same channel, after the same minute, with the cause and since when, as "No
  skin contact since 18:17". It is taken back once contact returns, or, as before, once something is
  received after nothing was.
- **Processing of the signals leaves out the stretches without skin contact**, as analysis leaves out
  gaps (`AGENTS.md`, "The raw data"). The raw file still keeps every value as delivered, its contact
  with it, and nothing is filtered when it is written: what is left out is left out when it is read.

Where the sensor does not report contact (`contact_supported` false), nothing changes: its values show
as before, and it is never said to have none.

What follows from it, chosen in building it:

- **The latest heart-rate record decides.** Only `hr` records carry contact, about once a second
  (decision `0028`); ECG and accelerometer frames do not. So whether the heart rate and RR interval
  show goes by the latest heart-rate record, and once that is stale (5 s, `HR_STALE_NS`) they show a
  dash and contact shows as unknown, as before.
- **In the past, the monitor follows the contact of the moment shown**, as the rest of its top bar does
  (decision `0062`): the heart rate, the last RR interval, the heart's flash and the beep played back
  are the playhead's moment's, read by the same rules as live.
- **A stretch without contact runs from the first heart-rate record in a row that reports none**, and
  ends only at one that reports contact. A dropout inside it does not end it, since nothing reported
  contact across it.
- **One notice at a time, for whichever began first.** A stretch without contact begins no later than
  the last frame, so where both have lasted a minute the notice says no skin contact. It keeps the
  cause it was posted with until neither holds, as the notice that nothing is received already keeps
  whether the sensor is connected (`docs/backlog.md`): the strap off and then the connection lost
  stays "No skin contact since …", which still holds, with the same thing to do. Contact lost during a
  dropout is said as nothing received; once frames come again without contact, that notice is taken
  back, and no skin contact is said a minute later.
- **A record without contact adds no beat, and the first with contact again starts the beats afresh**,
  its newest beat at its arrival, as after a gap. Beats already placed from the records before still
  sound, so the beep can go on for a moment after the first record without contact: a beat is placed
  at most 2 s after the record that reported it arrived (`BeatSchedule.MAX_LEAD_NS`).
- **The last RR interval kept for records that bring none** (`docs/spec.md` 0.13 item 42) is forgotten
  at a record without contact, as at a gap, so the first record with contact again that brings none
  does not show an interval from the stretch without.
- **The notification shows "— bpm" and leaves the RR interval out**, as it does when either is not
  known, with "Contact OFF" on its second line as before; with no heart rate, its icon and chip show
  none.
- **The dimmed green goes**: `Palette.Green58`, `MonitorColors.EcgNoContact` and
  `SignalColors.heartRateWithoutContact` coloured only these readouts. The heart-rate and RR rows dim
  such values with an alpha of their own, which stays.

## Evidence

On the test phone on 2026-12-08, with the H10 unclipped from its strap during a recording: from
18:17:17 every `hr` record has `"contact":false` with `"contact_supported":true`; ECG, accelerometer
and heart-rate frames kept arriving; and the reported heart rate climbed from 81 to 169 bpm in two
minutes, with irregular RR intervals. Why the sensor reports those values is not documented where we
looked: mechanism unconfirmed.

## Rejected

**Keeping them dimmed** (`docs/spec.md` 0.13 item 45). A dimmed 167 still reads as a heart rate, and the
notification, its icon and its chip cannot be dimmed.

**Telling a strap that is off by frames alone**, as `0052` did. The sensor sends frames throughout.

**A delay of its own for no contact.** The owner chose the minute of `0071`, which already chose one
delay for every case.

**Leaving values without contact out of the raw file**, or marking them there. The raw file keeps what
was delivered, as delivered (`AGENTS.md`, "The raw data"), and its `contact` field already says which
they are.

## Consequences

- `HeartRate.bpmToShow` and `HeartRate.lastRrMsToShow` are the one place the readouts leave out values
  without contact; the monitor's top bar, Main's card and the notification read them.
- `MonitorSnapshot.noContactSinceMonoNs` is when the stretch without contact began, which
  `NothingReceived` says once it has lasted `SAY_AFTER_NS`.
- The sensor stays awake, on its own battery, for as long as a recording runs with the strap off, since
  the app keeps it connected. Nothing here changes that.
