---
number: 0037
title: "Screens follow Material 3's guidelines for icons, lists, selecting and asking first"
status: Accepted
component: app
area: ui
date: 2026-12-01
---

# 0037 — Screens follow Material 3's guidelines for icons, lists, selecting and asking first

## Context

Decision `0026` set the design system: colours, buttons by emphasis, unavailable controls shown.
It said nothing about icons, list items, selecting several items or when to ask first, so each
screen settled these its own way. The monitor's icons name themselves when held (`docs/spec.md`
0.1), Main's row icons did not; the bin's first rework used a bin-shaped icon for restoring beside
one for deleting, and asked before restoring several.

Material 3's guideline pages, which render only in a browser, were read on 2026-12-01; Android's
design guides on developer.android.com hold no pages of their own on these and link to Material 3.
What they say:

- Tooltips: plain tooltips are "best used for labelling UI elements with no text, like icon-only
  buttons"; "Use plain tooltips to label icon-only buttons"; "To show a tooltip, hover on the parent
  element on desktop, or tap and hold the element on mobile"
  (m3.material.io/components/tooltips/guidelines). An icon button's tooltip describes "its action,
  rather than the name of the icon itself", and "The accessibility label for icon buttons describes
  the action the button is executing" (icon-buttons guidelines and accessibility).
- Icons: "Default icon buttons should use filled icons. Toggle buttons should use an outlined icon
  when unselected, and a filled version of the icon when selected"; "Their meaning should be clear
  and unambiguous"; "Only use a few icon buttons at once" (icon-buttons guidelines). "Don't mix
  different weights" (styles/icons/applying-icons).
- Lists: "The primary action should take up the majority of the space in the leading and content
  positions. Place supplementary actions, like a bookmark or menu, in the trailing position"; on a
  compact window, "Selecting a list item should open a page with the details"; targets "must be at
  least 48x48dp" (components/lists guidelines and specs).
- Top app bar: "Up to two icon buttons can be placed after the headline"; "Avoid placing an
  overflow menu in the app bar when possible" (components/app-bars/guidelines).
- Selecting: "To select an item and enter selection mode, long press the item or use a shortcut,
  such as tapping the item's avatar. To select additional items, tap each of them", and "To exit a
  selection mode, tap each selected item until they're unselected, or tap an action on the toolbar"
  (foundations/interaction/selection); multi-select items "Can't have secondary nested actions"
  (lists guidelines); "A parent checkbox allows for easy selection or deselection of all items. If
  some, but not all, child checkboxes are checked, the parent checkbox becomes an indeterminate
  checkbox" (checkbox guidelines). Android: "Don't rely on gestures to complete all actions"
  (developer.android.com/design/ui/mobile/guides/foundations/accessibility).
- Asking first: "Dialogs are purposefully interruptive, so they should be used sparingly"; a dialog
  holds at most two actions, "The confirmation button is always closest to the edge", and headlines
  avoid "ambiguity ("Are you sure?")" (components/dialogs/guidelines). "To allow users to amend
  choices, display an "Undo" action" (components/snackbar/guidelines).

No page names an icon for restoring from a bin, puts a Select action or a select-all control on
the top app bar, says how a selection mode's top bar looks, or covers empty states.

## Decision

- **The rules in `docs/rules/ui.md`, "Icons, lists, selecting and asking first"**, bind every screen
  but the monitor, as `0026`'s do.
- **Icon buttons name themselves** with an accessibility label and, when held, Material's plain
  tooltip, through `IconActionButton`.
- **Icons are Material's filled ones**, in one style; restoring uses `restore_from_trash`, the icon
  set's own icon for it, tried first on the owner's word.
- **A recording's tap opens it in the monitor**, and Details and Delete go in a ⋮ menu at the end of
  its row, so watching a recording takes one step and its page, with room for details that may
  become editable, is one more.
- **Selecting several follows Material 3 exactly**: holding an item chooses it and starts
  selecting, a tap chooses or unchooses each further one, and selecting lasts while anything is
  chosen, so unchoosing the last one ends it, as the cross, Back and an action do. There is no
  Select action, so nothing on the screen says that holding selects. The chosen are counted on the
  top bar beside a select-all checkbox, with a dash when only some are.
- **Only what cannot be undone asks first**: deleting permanently and emptying the bin. Restoring,
  one or several, happens at once and says so with Undo.

## Rejected

**Rows that expand in place to show a recording's details.** Material 3 opens a page for an item's
details on a phone, and a row opening pushes the list down under the finger.

**Checkboxes always shown on every row.** Material 3 keeps them for desktop, "when selection is the
primary activity"; on a phone they crowd rows that already end in their actions.

**A Select icon on the top app bar**, so that holding is not the only way in, as Android's gesture
guidance would have it. Select starts with nothing chosen, so selecting would have to last until
the cross, Back or an action, against Material 3's way out by unchoosing the last item; or keep two
rules for the same empty selection, depending on how it was reached. Tried on the test phone, and
turned down by the owner in favour of Material 3 as it stands.

**A dialog before restoring several.** Restoring can be undone, and dialogs are to be used
sparingly; Undo in a snackbar is Material 3's way to amend such a choice.

**Material's `select_all` icon, a dotted square.** The parent checkbox is the documented control,
and the same control as each row's.

**Outlined icons, or a mix.** Against the icon-button guidance, and the app mixed them.
