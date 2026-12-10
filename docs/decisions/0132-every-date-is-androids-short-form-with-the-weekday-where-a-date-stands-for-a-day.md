---
number: 0132
title: "Every date is Android's short form, with the weekday where a date stands for a day"
status: Proposed
component: app
area: ui
date: 2026-12-10
---

# 0132 — Every date is Android's short form, with the weekday where a date stands for a day

Proposed, not accepted: chosen by the owner in conversation, built, and waiting for the owner to see it
in before and after screenshots. Where each form goes, as marked below, was the agent's pick, open to
change.

## Context

The app wrote a date in three forms:

- the monitor's clock: Android's short form, "28/11/2026 23:12:41" in British English
  (`MonitorTopBar.clockFormat`);
- the viewer's bar, a recording's page, the bin, and the notices and the notification that say when a
  recording stopped: the medium form, "28 Nov 2026" (`RecordingText.date`);
- Main's day headings: the full form, "Saturday, 28 November 2026", and the fast scroller's bubble the
  medium one.

`DateFormat.getDateFormat` gives "the date in short form according to the context's locale", the short
`java.text.DateFormat` instance for the configuration's locale; `getMediumDateFormat` the medium one
(`android.text.format.DateFormat`, API 37.0 sources, read 2026-12-10).

## Decision

- **Every date is the short form for the device's language and region**, the date the monitor's clock
  writes.
- **Where a date stands for a day, its weekday is abbreviated before it**, as the language puts the two
  together: Main's day headings and the fast scroller's bubble, "Today", "Yesterday" or "Tue,
  08/12/2026"; and, the agent's default, the viewer's bar and a recording's page, which give the day and
  time a recording started, and its page its last moment, "Sat, 28/11/2026 22:11".
- **A date that is a moment, not a day, has no weekday**, the agent's default: the bin's rows and their
  "Binned … · kept until …", the dialog before deleting permanently, and the offer to resume, the
  suggestion after a stop and the notification of a stop, "on 28/11/2026 at 23:50". The monitor's clock
  is as it was.
- **The weekday is put with the date by CLDR, not by hand.** The short form's pattern is read back as a
  skeleton, its fields and their widths (ICU's `DateTimePatternGenerator.getSkeleton`), the abbreviated
  weekday is added, and `DateFormat.getBestDateTimePattern` gives that skeleton's pattern for the
  language. Android documents that it "will automatically correct for grammatical necessity", that
  "Lengths are preserved where meaningful", and that it "will only return patterns that are in CLDR"
  (`android.text.format.DateFormat`, API 37.0 sources, read 2026-12-10). The date then reads the same
  with or without its weekday.

## Evidence

What the API 37.0 emulator writes for Saturday 28 November 2026 at 22:11 and Main's heading for Tuesday
8 December, in Bangkok's time zone on the 24-hour clock (`RecordingDatesTest`, 2026-12-10):

| Language        | Date         | Day and time              | Tuesday's heading   |
| --------------- | ------------ | ------------------------- | ------------------- |
| British English | 28/11/2026   | Sat, 28/11/2026 22:11     | Tue, 08/12/2026     |
| US English      | 11/28/26     | Sat, 11/28/26 22:11       | Tue, 12/8/26        |
| Hebrew (Israel) | 28.11.2026   | שבת, 28.11.2026 22:11     | יום ג׳, 8.12.2026   |
| Arabic (Egypt)  | ٢٨‏/١١‏/٢٠٢٦ | السبت، ٢٨‏/١١‏/٢٠٢٦ ٢٢:١١ | الثلاثاء، ٨‏/١٢‏/٢٠٢٦ |
| Thai (Thailand) | 28/11/26     | เสาร์ 28/11/26 22:11 น.  | อังคาร 8/12/26      |

The Arabic date keeps the right-to-left marks its short form has after the day and the month. The
monitor writes its dates in the digits 0 to 9 and without those marks (decision `0054`, `MonitorText`),
as before.

On the API 36 image CI runs the instrumented tests on, the English, Hebrew and Arabic forms were the
same, and Thai's day was "ส. 28/11/26" (2026-12-10): the weekday's name is the device's CLDR data's, and
the two images name Thai's abbreviated Saturday differently. So the test checks every language but
English against the device's own name for the weekday, and checks where the app puts it.

## Rejected

**The weekday put before the short pattern by hand**, as "EEE, " and the pattern. It would read wrong
wherever a language joins the two otherwise than English does, as Arabic does with its own comma, "،",
and Thai with none (above).

**A skeleton of its own for the weekday's date**, such as "yMdEEE". US English would write the year in
four digits beside a clock that writes two, so the same date would read two ways on one screen.

**`java.time`'s localized short style.** It is not the form the monitor's clock writes, which is
`java.text`'s through Android's `DateFormat`, so the two could differ.

**A weekday on every date.** The bin's dates and the notices' are moments, read beside a time, where the
weekday only lengthens the line.

## Consequences

- `RecordingText.date` and `dateAndTime` write the short form; `weekdayDate` and `weekdayDateAndTime`
  are new; `dayHeading` writes the weekday's date, and the scroller's `dayShort` goes, the bubble naming
  a day as its heading does.
- `docs/spec.md` 0.14 item 1, with notes on 0.8 item 11 and 0.9 item 10.

## Open

- English's comma after the weekday, which CLDR gives, "Tue, 08/12/2026", where the owner's example had
  none, "Tue 08/12/2026".
- Whether the notification, which gives only times of day today, should give a day where a stop was not
  today.
