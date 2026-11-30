# Building screens

Applies to: `app/src/main/java/com/benwrk/jabjotjai/ui/**`, `app/src/main/res/values/themes.xml`

The design system is decision `0026`. The monitor is still drawn from `MonitorColors`; until it is
moved onto the tokens, the rules below bind every other screen and the cog menu.

**Read colour, type, shape and spacing from the theme.** Use `MaterialTheme.colorScheme`,
`MaterialTheme.typography`, `MaterialTheme.shapes`, and the app's own tokens in `ui/theme/` for
the colours and sizes Material has no role for. Never write a colour value, `MonitorColors`, or a
size or alpha picked on the spot in a screen. A value the theme lacks is added to `ui/theme/`
first, under a name that says what it is for.

**Keep colour for meaning.** A signal's colour goes only on its data and on a control that names
that signal. Alarm red, warning amber and technical light blue go only on an alarm, a warning or
a technical fault, and red on a destructive action. Everything a user operates takes the
scheme's own control colours.

**Choose a button by emphasis.** One filled button carries a screen's main action. Tonal or
outlined buttons carry the others, and text buttons the least important ones and a dialog's
actions. Two to five exclusive choices are a segmented button row, and more are a menu. An
on/off setting is a switch. Back is a top app bar's navigation icon.

**Show what is unavailable, greyed, and say why when it is tapped.** A disabled Compose control
receives no taps, so it is drawn with the disabled colours while still taking the tap that
explains. A screen reader hears it as unavailable, with the reason.

**Write every duration through `ui/Durations.kt`, in d, h, m and s.** That means the two largest
units written together with no space, the second with two digits and left out when zero ("1d02h",
"14h04m", "1m05s", "39s", "1h"), and below a second, tenths after a point ("0.4s"). With no space,
a duration never breaks across two lines. Give a screen reader its spoken form
(`Durations.spoken`), since "4m" can be read as metres. Two kinds of time are not durations and
keep their own forms. A position on a timeline is a timecode, as the playback bar's "0:00:14" is. A
physiological interval keeps its clinical unit, as an RR interval keeps ms.
