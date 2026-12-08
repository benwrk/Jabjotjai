---
number: 0088
title: 'The offer to keep data on uninstalling stays Android 15 and later'
status: Accepted
component: app
area: storage
date: 2026-12-08
---

# 0088 — The offer to keep data on uninstalling stays Android 15 and later

## Context

Uninstalling the app deletes its data, every recording with it. With `hasFragileUserData` the operating
system's uninstall dialog offers to keep the data instead ("Whether to show the user a prompt to keep the
app's data when the user uninstalls the app", developer.android.com/guide/topics/manifest/application-element,
read 2026-12-05), and the app asks for it only from Android 15 (`values-v35/bools.xml`, `docs/spec.md`
0.13 item 17).

On Android 13 and 14, installing the app again over the data kept counts as a new install, not an update,
and Android restores a new install from the app's cloud backup if there is one, clearing all the app's
data first. The backup holds only the display settings (`data_extraction_rules.xml`, decision `0019`), so
every recording kept would go. From Android 15 the same install is an update, which is restored only when
the app was installed archived. Both read in AOSP on 2026-12-05 (`values/bools.xml` names the classes and
branches), and the Android 15 and later half seen on an API 37 emulator the same day: installed again
after keeping its data, the app was updated, nothing was restored and its recordings were still there.

Two ways were found to make the offer on Android 13 and 14 too, each changing how backup works: the app's
own backup agent, so that a restore does not clear its data first; or no cloud backup of the display
settings, so that a reinstall has nothing to restore.

## Decision

**The offer stays as built: from Android 15 only.** Android 13 and 14 keep their uninstall dialog without
it, and backup stays as decision `0019` has it.

## Evidence

On the test phone (Galaxy S25, One UI 9, Android 17), on 2026-12-08, uninstalling the copy of the app in
One UI's Dual Messenger space, apart from the copy that holds the recordings
(`docs/memories/a-dual-messenger-copy-cannot-ask-for-permissions.md`), showed One UI's own dialog:
"Delete this app clone?", "This app is a clone of Jabjotjai", a "Keep app data" box with the size of the
data, 139 kB, unticked, and Cancel and Delete. It was cancelled. So One UI makes the offer, unticked by
default, as the emulator's dialog did. Keeping the data and installing again has not been tried there.

## Rejected

**The app's own backup agent**, so that a restore does not clear the app's data first. The app would take
over from Auto Backup what a restore does, for Android 13 and 14 alone, neither of which has been tried on
a device.

**No cloud backup of the display settings**, so that a reinstall has nothing to restore. A new phone would
then start with the default chart and display settings, which decision `0019` has the backup carry over.

## Consequences

- The backlog's "Decide whether Android 13 and 14 get the offer to keep data" is done.
- From Android 15 a restore can still reach a device whose data was kept, where the app had been
  archived. The display settings are read defensively: `DisplaySettingsForm.read` falls back to each
  setting's default for anything missing, of another type or no longer offered (`DisplaySettingsTest`),
  so settings restored from another version of the app cannot keep it from starting.
