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
change, as are the layouts that keep a date whole and the recording page's medium top app bar, added
after a check of every page at many window sizes found the page's title cut and dates broken inside.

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
- **A date, a day and a time are each one word, never broken inside and never cut.** Broken, "28/11/20"
  over "26" reads as another date. Their own spaces, as between "Sat," and its date or "10:11" and "pm",
  are written as no-break spaces (`RecordingText`), as the monitor's clock already wrote its own
  (`MonitorTopBar.clockFormat`), so a line breaks between a date and its time or not at all. Where the
  room is narrower than one of them whole, as a window 229 dp wide at a large text size gives, the text
  is drawn smaller, in steps, just enough for each word to fit a line (`UnbrokenText`), down to two
  fifths of its size; it is never broken to keep its size. Where a layout has a choice, it gives the
  words their room first:
  - **A recording's page is named in Material's medium flexible top app bar**, Back and the page's two
    actions on its first row and the day and time on a row of their own below them, the page's width,
    in the headline style Material gives that bar: on one line where they fit, and otherwise the day
    above the time, so two lines at most and never cut. The bar is as tall as its title and stays so as
    the page scrolls.
  - **A recording's facts all go under their labels together** where the column left beside the widest
    label is narrower than the widest word of any fact's value, a day, a time, a length or the sensor's
    address, and all stay beside them otherwise, as decision `0135` has every other word kept whole: the
    panel has one layout, never some facts beside their labels and some under.
  - **A recording's row puts the bin's two buttons, or Main's ⋮, under it** where beside them it is
    narrower than its date, its times or its length whole.
  - **The monitor's top bar gives its clock a row of its own**, the device's battery under it, where the
    two have no room beside each other: squeezed there, the clock broke inside its time in a window
    229 dp wide at a larger text size. Where no plan of the bar's rows fits, it takes the one whose rows
    are together the least too long, rather than always the last, so the extra row comes only where the
    clock would otherwise be squeezed.

### The recording page's title

Material 3's guidance for app bars (m3.material.io/components/app-bars/guidelines, read 2026-12-10):

- "Headline text should be brief enough to easily fit in the app bar."
- "In medium flexible and large flexible app bars, the headline can wrap to a second line."
- "Don't truncate the headline text."
- "If headline text is long, use a medium flexible or large flexible app bar and wrap the headline to
  two lines maximum", and, of the small app bar, "Don't wrap text in a small app bar".
- The headline's style: "Small: Title large", "Medium flexible: Headline medium", "Large flexible:
  Display small".
- "Medium flexible: Use to display a larger headline. It can collapse into a small app bar on scroll."
  "Large flexible: Use to emphasize the headline of the page."

Its specifications say the baseline medium and large app bars "are no longer recommended in M3
Expressive, and should be replaced with medium flexible and large flexible app bars, which are similar
visually, but have multi-line support, a shorter height", and that the flexible ones "hug the text
contents" (m3.material.io/components/app-bars/specs, read 2026-12-10). In Compose, `MediumFlexibleTopAppBar`
lays the title out "in a second row under the navigation and actions", and its layout makes that row as
tall as the title, `max(height, titlePlaceable.height)` (material3-android 1.5.0 sources, `AppBar.kt`, read
2026-12-10).

"Sat, 28/11/2026 22:11" is too long for the small app bar on the test phone at the default text size: the
title had 259 of its 411 dp beside Back and the two actions, and was cut to "Sat, 28/11/2026 22…" (page
check screenshot, branch head 5aab4a78). In the medium flexible bar's own row it has the window's width
less 24 dp, and in the headline style the day and the time fit on one line there, on two at the largest
text size, and the day alone is drawn smaller only in a window too narrow for it, as one 229 dp wide.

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

Before the layouts that keep a date whole, on the API 37.0 emulator against the branch they were built
on (2026-12-11), in British English on the 12-hour clock:

- On a recording's page 229 dp wide at the default text size, the small top app bar cut its title to one
  line, "Sat, 28/11/2026 10:11 pm" ellipsized (`WholeDatesTest`).
- On the bin's row, in the list's margins beside its two buttons, the date broke inside its year,
  "28/11/2" above "026" (`WholeDatesTest`).
- The monitor's top bar in US English, its clock squeezed beside the device's battery, broke inside the
  time, "11/28/26", "10:11:48 P", "M" (`MonitorTopBarTest`); where no plan of its rows fitted, the plan
  taken put the clock beside the battery though a row of its own was free (`TopBarPlanTest`).

With them, on the same emulator (2026-12-11):

- `WholeDatesTest` passes at 229, 360, 411 and 466 dp and text sizes 1.0, 1.3 and 2.0: on the recording's
  page every text whole and broken only between words, the title on two lines at most, and on the bin's
  row the date, the time and the length whole. `MonitorTopBarTest` likewise for the clock, from 229 to
  891 dp and text sizes 0.8 to 2.0.
- Screenshots, in British English on the 24-hour clock: on the test phone's shape at the default text
  size the title "Sat, 28/11/2026 22:11" on one line, and the facts beside their labels as before; at the
  largest, the title the day above the time and the facts under their labels; on a Galaxy Z Fold8's cover
  screen, one line; in a window 229 dp wide, the day drawn a little smaller to fit whole above the time,
  the facts under their labels with the sensor's address whole, and in the bin the date and time on one
  line with the two buttons under the row.
- The text a test reads back through the semantics' `GetTextLayoutResult` is the layout drawn, but its
  `layoutInput.style` is the node's own, so a text drawn smaller still reports its style's size. The
  medium flexible bar also composes its collapsed title, hidden while the page is not scrolled, which the
  unmerged semantics tree holds; at 229 dp it is too narrow for the day even at two fifths of its size, so
  the tests check
  what the merged tree holds, as a screen reader has the page.
- With each fact placed on its own, at a text size of 2.0 on the test phone's shape the dates and the
  sensor went under their labels and the length, the interruptions and the dropouts stayed beside theirs
  (screenshot, 2026-12-11), and `RecordingFactsTest`, in a panel as wide as the test phone's 411 dp gives,
  failed at 2.0 on the length's value, beside its label. With every fact going under together, it passes:
  every value beside its label at 1.0 and under it at 2.0, and the screenshot shows every fact under its
  label.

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

**The recording page's title on the small top app bar's one line, cut with an ellipsis**, as it was.
Material says not to truncate a headline, and the cut took the time, half of what names the recording.

**The small top app bar's title wrapped to two lines.** Material says not to wrap text in a small app bar,
and beside Back and two actions its title has the least width of any of the bars.

**The large flexible top app bar.** It is for emphasising a page's headline, which this page does not
need, and its headline, display small at 36 sp against the medium's 28, needs a third more width for the
day whole, so the day would be drawn smaller in more windows.

**The day as the title and the time as a subtitle.** The time is half of the recording's name, and a
subtitle's smaller style reads as secondary to it.

**A title that does not name the recording**, such as "Recording", with the day only among the facts.
Every other page is named by what it shows, and the day and time are how one recording is told from
another.

**A line break between the weekday and its date** in a narrow window, "Sat," over "28/11/2026". The day
reads as one thing, and the viewer's bar keeps it whole (decision `0133`).

**The day and time drawn smaller wherever they do not fit on one line.** Two lines keep the headline's
size and the text size the user chose; smaller is only for a word that has no line wide enough for it.

**A date broken rather than drawn smaller**, where one word is wider than the line, as Compose does by
default. It is the misreading this guards against.

**Each fact under its label or beside it on its own**, by whether that fact's words fit beside it. At the
largest text size on the test phone's shape the dates and the sensor went under their labels while the
length, the interruptions and the dropouts stayed beside theirs, the dropouts over four lines in the
narrow column: the panel read as two layouts at once.

## Consequences

- `RecordingText.date` and `dateAndTime` write the short form; `weekdayDate` and `weekdayDateAndTime`
  are new; `dayHeading` writes the weekday's date, and the scroller's `dayShort` goes, the bubble naming
  a day as its heading does. `date`, `weekdayDate` and `time` each write one word.
- `UnbrokenText` draws a text broken only at its spaces, smaller where a word has no line wide enough:
  the recording page's title and facts, the bin's dates, Main's day headings and the scroller's bubble.
  `HeadlineTopBar` is the medium flexible top app bar, for the recording's page.
- The monitor's top bar has a plan with the clock and the battery on a row each, five rows, and one
  with decision `0135`'s sensor on a row of its own as well, six.
- `docs/spec.md` 0.14 item 1, with notes on 0.8 item 11, 0.9 item 10 and 0.13 item 23.

## Open

- English's comma after the weekday, which CLDR gives, "Tue, 08/12/2026", where the example this form was
  chosen from had none, "Tue 08/12/2026".
- Whether the notification, which gives only times of day today, should give a day where a stop was not
  today.
