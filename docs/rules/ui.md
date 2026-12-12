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
that signal. Alarm red goes only on an alarm and a destructive action, one that cannot be undone, as
Delete permanently and Empty the bin: Move to bin, which can be, takes the controls' own colours. Warning
amber goes only on a warning, a technical fault among them: the app has no third colour for faults
(decision `0043`).
The one other red is the live mark, a dot wherever a recording is shown live or live is where a
control goes: before LIVE in the monitor's playback bar's time at live and on the REPLAY banner's
button that goes live, and, flashing, before the start time on Main's panel for the running
recording (`MaterialTheme.liveStyle`). The one other use of a signal's green is the connection's
icon on that panel while the sensor is connected, as the monitor draws it, so the icon reads the
same on both. Everything a user operates takes the scheme's own
control colours.

**Choose a button by emphasis.** One filled button carries a screen's main action. Tonal or
outlined buttons carry the others, and text buttons the least important ones and a dialog's
actions. Two to five exclusive choices are a segmented button row, and more are a menu. An
on/off setting is a switch. Back is a top app bar's navigation icon.

**Show what is unavailable, greyed, and say why when it is tapped.** A disabled Compose control
receives no taps, so it is drawn with the disabled colours while still taking the tap that
explains. A screen reader hears it as unavailable, with the reason.

**Write every duration through `ui/Durations.kt`, in d, h, m and s.** That means the three largest
units written together with no space, each after the first with two digits ("2h15m08s", "1d02h15m",
"1m05s", "39s"), and below a second, tenths after a point ("0.4s"). Units at the end are left out
when zero ("2h15m", "1h"), and a zero between two units is kept ("1h00m08s"). A length that counts up
while it is watched, as the running recording's on Main and in its notification, keeps the zeros at
its end too ("2h15m00s", `Durations.counting`), so it does not shorten for a second at each whole
minute. With no space, a duration never breaks across two lines. Give a screen reader its spoken form
(`Durations.spoken`), since "4m" can be read as metres, in a snackbar too (`SpokenSnackbar`). Two kinds
of time are not durations and keep their own forms. A position on a timeline is a timecode, as the
playback bar's "0:00:14" is. A physiological interval keeps its clinical unit, as an RR interval
keeps ms.

**Never break an identifier, an address, a timecode, or a number with its unit or percent sign, and
never cut one short** (decision `0135`): a sensor's id, a Bluetooth address, the playback bar's
"−0:00:19", "249 kB", "90%". Join a number to its unit with a no-break space. Where one does not fit,
what is around it gives way: a row of readings wraps onto another line, a value goes under its label, a
part of a bar takes a row of its own. Test it at the narrowest window and the largest text size it has
to work in (`assertUnbroken`).

**Never cut a top app bar's title short.** Material 3 says "Don't truncate the headline text" and
"Don't wrap text in a small app bar" (m3.material.io/components/app-bars/guidelines, Headline, read
2026-12-10). Where a title does not fit whole, a shorter one stands in for it, heard as the whole one
(`shortTitle`, on `ScreenTopBar` and on the medium `HeadlineTopBar` alike), and what stands beside it
is left out before the title is touched. A title with no shorter one that fits is drawn smaller, just
enough to fit whole (`OneLineTitle`), as Main's name is beside the bin and the settings at 229 dp.

**Build to accessibility standards as a matter of course.** Every control is named, every target is
at least 48dp, text and symbols meet WCAG's contrast minimum (4.5:1 for text, 3:1 for large text and
icons), and what a screen reader would misread gets a spoken form. Trying a screen with TalkBack is
not part of finishing it: the monitor's traces are what it is for, and they cannot be read aloud.

**Plan by the room the window gives, never by the device.** A phone, a foldable's screens, a tablet, half
of any of them in split screen and a desktop's window are each only a size (decisions `0133`, `0136`,
`0137`). Lay a page out by the window's class (`WindowClass`), never by which way up the device is held,
and keep a phone either way up as it is: where there is room for two panes (`WindowClass.twoPanes`), a
recording's page stands beside Main's list, and every page but the monitor keeps to a readable width in
the middle of any window wider than it (`readableWidth`, decisions `0136` and `0143`). Where the window's
height is compact, under 480 dp, a page's small top app bar scrolls away with its content: give its
`ScreenTopBar` the behaviour of `rememberPageTopBarScroll()` and what holds it `topBarScroll`, and keep it
shown while selecting (`ShowTopBarWhileSelecting`); a page's medium bar, `HeadlineTopBar`, collapses to
its first row instead, its title on one line and never cut (`rememberHeadlineTopBarScroll()`). The
monitor's chart keeps a row of ECG at least `LEAST_ROW` tall in any window, and what does not fit beside
it gives way in the order decision `0137` sets; a chart row's label never runs over what is written at
the row's end, and where it does not fit whole at its smallest a shorter one stands in, never one cut
inside a number.

**Expect two pages to be composed at once** (decision `0055`): while one gives way to another, and
while a back gesture previews the one it leads to. Whatever only one page may do at a time, such as
asking something of the window, showing a notice or opening a page by itself, checks
`LocalPageShown` first.

## Icons, lists, selecting and asking first

These follow Material 3's guidelines, read on 2026-12-01 (decision `0037`, which quotes them).

**Name every icon-only control.** Its accessibility label says what it does, and on a row, to which
item. Holding it shows what it does in Material's plain tooltip, as Material 3 asks for icon-only
buttons on a touch screen; a row's tooltip leaves the item out, since the finger is already on it.
`IconActionButton` does both, so draw an icon button through it, and Back, or the cross that stands
in for it, through `NavigationIconButton`, which does both in the colour Material gives a top app
bar's navigation icon.

**Use Material's filled icons, in one style.** An icon button takes the filled icon; an outlined one
only marks a toggle that is off. Every icon is credited in the third-party notices, and an icon
means one thing across the app.

**A list item's tap does what the item is for; the rest goes in a menu at its end.** A recording's
tap opens it in the monitor, and where there are two panes also puts its page beside Main's list
(decision `0136`); Details and Move to bin sit in the ⋮ menu at the end of its row. Every target is at
least 48dp.

**A top app bar holds at most two icon actions**, each acting on the whole screen, and no ⋮ menu.

**Selecting several follows Material 3 exactly** (decision `0037`): holding an item chooses it and
starts selecting, a tap chooses or unchooses each further one, and there is no Select action.
While selecting, the top bar shows a cross in place of Back, a checkbox that chooses every item and
shows a dash when only some are, how many are chosen, and the actions on them. Each item shows a
checkbox, its whole row chooses or unchooses it, and its own actions are hidden. Unchoosing the
last one, the cross, Back or an action ends it. Nothing moves on the screen when it starts.

**Ask first only before what cannot be undone.** Deleting permanently, emptying a bin, stopping a
recording and restoring the defaults ask in a dialog whose headline names the action, never "Are you
sure?", with two buttons: Cancel, and the action named as a verb on the outer edge, the app's own
buttons (`TextActionButton`, and `DestructiveTextButton` for the verb); the question is kept as the device
is turned (`rememberSaveable`). What can be undone is done at once and says so in a snackbar with Undo.

**A row that opens and closes with a tap has Material's expand icon at its end**, saying which a tap will
do, and is heard as open or closed (`ExpandIcon`, `openState`), never an arrow drawn in its text.
