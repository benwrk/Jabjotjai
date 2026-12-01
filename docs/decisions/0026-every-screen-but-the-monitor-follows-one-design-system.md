---
number: 0026
title: 'Every screen but the monitor follows one design system, with colour kept for meaning'
status: Accepted
component: app
area: ui
date: 2026-11-30
---

# 0026 — Every screen but the monitor follows one design system, with colour kept for meaning

Amended by: `0043`

## Context

Until 0.9 the theme was Android Studio's new-project template: placeholder purple colour schemes,
light and dark, with wallpaper colour on Android 12 and later, of which the app used only the dark
purple one (`JabjotjaiTheme(darkTheme = true, dynamicColor = false)`). The screens outside the
monitor mostly did not read it. Main, a recording's page, the bin, the sensor picker, the resume
offer, the permission dialogs and the cog menu named the monitor's palette (`MonitorColors`)
directly, and set their own sizes, spacing and alphas. Buttons were chosen screen by screen: a
"Back" text button standing in for a top app bar, and filter chips for every setting in the cog
menu, whether it had two choices or seven.

On 2026-11-30 the owner asked for the screens outside the monitor, the cog menu included, to
follow the current Material guidelines, use buttons properly and follow the theme, through a
proper design system rather than hard-coded values. The owner named bedside monitors and
defibrillators (Philips IntelliVue, Stryker LIFEPAK and others) as the inspiration, for their look
where it fits as well as their organisation. The monitor itself is left as it is for now.

What the IntelliVue MP20–MP90 Instructions for Use say, read 2026-11-30 (text extracted from the
copy at medaval.ie, `Philips-MP20-MP90-Manual.pdf`):

- Colour carries meaning. "A red alarm indicates a high priority patient alarm", "a yellow alarm
  indicates a lower priority patient alarm", and "Most INOPs [technical alarms] are light blue".
  An alarm message's background "matches the alarm priority", and symbols say the same (`***`,
  `**`, `*`, `!!!`, `!!`), so colour is never the only cue.
- What cannot be changed stays in view: items "visible but 'grayed out' so that you can neither
  select nor change them. These are for your information".
- Controls appear where the task needs them: "Pop-up keys are task-related graphical keys that
  appear automatically on the monitor screen when required."

Material 3 Compose 1.5.0, the version the app builds with, has the Expressive components (button
groups, toggle buttons, segmented list items, flexible app bars) as stable API (sources read
2026-11-30).

## Decision

- **One design system, in `ui/theme/`**, that every screen but the monitor reads, and nothing else:
  - a dark Material colour scheme whose roles every component reads;
  - the app's extra colours, which Material has no role for, as theme tokens: the signals'
    colours, and alarm red, warning amber and technical light blue;
  - a shape scale and a spacing scale;
  - the type scale, still all in the shipped monospaced font (`docs/spec.md` 0.7 item 8).
  A screen names a role or a token, never a colour value, `MonitorColors`, or a size picked on
  the spot.
- **Black with raised panels.** The background is black, as the monitor's is. Lists, sheets,
  menus and dialogs sit on dark grey panels, like a bedside monitor's setup windows.
- **Controls are a neutral steel blue.** Colour is kept for meaning. A signal's colour appears
  only on that signal's data and where a control names the signal. Red, amber and light blue
  appear only for alarms, warnings and technical faults, and red also for a destructive action.
- **Restrained shapes and motion**: Material 3's current components with small corner radii,
  not Expressive's pill shapes and morphing.
- **Buttons by emphasis.** One filled button for a screen's main action; tonal or outlined for
  the other actions; text buttons for the least important ones and in dialogs. Two to five
  exclusive choices are a segmented button row, and more are a menu. An on/off setting is a
  switch. Back is a top app bar's navigation icon.
- **Unavailable is shown, not hidden.** It is greyed with the theme's disabled colours and says
  why when tapped.
- **Dark whatever the device is set to**, as `docs/backlog.md` already asked, so there is one
  scheme to design and check.

## Rejected

**The ECG trace's green as the controls' colour.** The app would match the monitor, but a
button would share the colour that means ECG.

**The wallpaper's colour (Android's dynamic colour).** It differs on every device, can clash
with the signals' colours, and gives no stable design to check.

**Material's standard dark surfaces everywhere.** These are tinted dark greys with no black. The
owner chose black with raised panels, matching the monitor.

**Material 3 Expressive's full shape and motion.** Its pill shapes and morphing on press are
livelier than a clinical instrument; the owner chose restrained shapes.

## Consequences

- `docs/rules/ui.md` holds the rule for every screen.
- `MonitorColors` stays the monitor's palette until the monitor is moved onto the tokens. Its
  values and the tokens come from one place, so the two cannot drift apart.
- The README's pictures of Main, a recording's page, the sensor picker and the cog menu change at
  the next screenshot refresh.
