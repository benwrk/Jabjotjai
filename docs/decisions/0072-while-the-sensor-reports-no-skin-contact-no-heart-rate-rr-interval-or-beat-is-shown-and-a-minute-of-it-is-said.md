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
Amended by: `0095`

Corrected: 19,597 µV is not the H10's ceiling, as this entry called it without a source. It is
code +8191, the top of the 14-bit codes the H10 sends its ECG in, at a scale of 19,600 µV for code
8192. That scale changes between recordings and within one, so the codes' limits run from ±19.1 to
±21.6 mV, near the "Dynamic input range = +- 20 000 µV" of Polar's H10 specification (polar-ble-sdk,
`technical_documentation/H10_ECG_Explained.docx`, read 2026-12-09). Which stage saturates first is not
known (`docs/observations/the-h10s-ecg-and-rr-against-polars-specification.md`). What was decided does
not rest on it; an ECG pinned at that limit, as the open question has it, is a code, not a fixed
number of microvolts.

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

- **While the sensor reports no skin contact, no heart rate and no RR interval are shown**: a dash in
  their place, with the no-contact indication, on the monitor, Main's card and the recording's
  notification. This replaces `docs/spec.md` 0.13 item 45's dimming for those readouts. The heart-rate
  and RR rows keep leaving such values out by default.
- **The beat beep and the heart's flash stop while there is no contact**, and come back with the first
  beat after contact returns.
- **The ECG trace is drawn as received**, its noise included, neither dimmed nor hidden, with or
  without contact.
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

With this decision built, on the same phone the same day, the H10 unclipped at about 18:55:01 and
clipped back on at about 18:59:22 (segment `20261208T115402Z-9553`, whose raw file is kept outside the
repository; `docs/observations/the-0.13-build-on-the-test-phone.md`):

- **The screens went by the contact reported.** From 18:55:17 the monitor read "No skin contact" and
  "No heart rate", and the notification "— bpm"; "No skin contact since 18:55" came at 18:56:17 and
  went when contact returned, at 18:59:29.
- **The H10 reported the loss of contact about 10 s late.** From 18:55:01 to 18:55:10 every ECG sample
  was 19,597 µV, the top of its codes at the scale then in force, while its `hr` records still said
  contact and repeated the last heart rate, 79 bpm. From 18:55:11 they said no contact, and the ECG
  fell from that value into noise of 8 to 15 mV peak to peak.
- **It took time to recover.** Contact was reported again at 18:59:23. The ECG swung between both ends
  of its range for about 3 s and was clean from 18:59:26, but the heart rate the H10 reported stayed at
  148 bpm, its RR intervals giving about 80, until 18:59:36, and was 87 by 18:59:41, so the monitor
  showed 148 for 13 s. Its first RR intervals, until 18:59:32, were 270, 2144, 1541 and 4739 ms.
- **Once, at 18:57:03, the monitor's accessibility tree read "Skin contact" and "Heart rate 79"**, while
  the file had no contact and 133 bpm at that second.

## Rejected

**Keeping them dimmed** (`docs/spec.md` 0.13 item 45). A dimmed 167 still reads as a heart rate, and the
notification, its icon and its chip cannot be dimmed.

**Telling a strap that is off by frames alone**, as `0052` did. The sensor sends frames throughout.

**A delay of its own for no contact.** Decision `0071` chose one delay, a minute, for every case.

**Leaving values without contact out of the raw file**, or marking them there. The raw file keeps what
was delivered, as delivered (`AGENTS.md`, "The raw data"), and its `contact` field already says which
they are.

**Dimming or hiding the ECG trace while there is no contact.** It is drawn as the sensor sent it, as
everything on the monitor's traces is, and the contact shown beside it already says what it is.

## Open

Each is to be settled when the signals get processing of their own, with a filter for noise and
artifacts, rather than in what the readouts show now.

- **What to show while the H10 recovers after contact returns.** The heart rate it reported stayed far
  from the heart's for 13 s after it reported contact again, and its RR intervals for 9 s, while the
  ECG was clean after 3 (Evidence). The options:
  - keep the heart rate and the RR interval at a dash, and the beep and the heart's flash silent, until
    the heart rate the H10 reports agrees with the rate from its RR intervals, within 10%;
  - the same for a fixed time after contact returns;
  - show them from the first record with contact, as now.
- **The ECG pinned at the limit of its codes before the H10 reports no contact.** For about 10 s after
  the strap came off, the H10 still reported contact and repeated its last heart rate while every ECG
  sample was 19,597 µV (Evidence). The options:
  - count an ECG pinned at the limit of its codes as no contact, whatever the `hr` records say;
  - leave it to analysis alone;
  - go by the contact the H10 reports alone, as now.
- **The reading at 18:57:03 that showed contact and a heart rate** while the file had no contact
  (Evidence): one reading of the accessibility tree, not explained. The 79 bpm it read was the last
  heart rate reported with contact, at 18:55:10, about two minutes before; mechanism unconfirmed.
  Next time, take a screenshot with the tree, and note whether the monitor showed live or the past.

## Consequences

- `HeartRate.bpmToShow` and `HeartRate.lastRrMsToShow` are the one place the readouts leave out values
  without contact; the monitor's top bar, Main's card and the notification read them.
- `MonitorSnapshot.noContactSinceMonoNs` is when the stretch without contact began, which
  `NothingReceived` says once it has lasted `SAY_AFTER_NS`.
- The sensor stays awake, on its own battery, for as long as a recording runs with the strap off, since
  the app keeps it connected. Nothing here changes that.
