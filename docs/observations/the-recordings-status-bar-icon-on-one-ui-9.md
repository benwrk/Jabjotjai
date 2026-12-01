# The recording's status-bar icon on One UI 9

Whether a user of the test phone can hide the recording notification's icon from the status bar by
hiding silent notifications' icons, as Android allows. This is the case the backlog's "Decide the
notification channel's importance" raises. The channel is `IMPORTANCE_LOW`, which Android documents
as showing "potentially in the status bar (see shouldHideSilentStatusBarIcons())".

Seen on 2026-12-01 at 20:26 to 20:28, on the test phone (Galaxy S25, Android 17, One UI 9.0), with
Settings read through `uiautomator dump` and `dumpsys notification`:

- **One UI 9 offers no setting to hide only silent notifications' icons.**
  - Settings > Notifications > Status bar has "Notification style": Icons (chosen), Dot or None,
    for every app's notifications at once. It also has "Show battery background".
  - Settings > Notifications > Advanced settings has no such option.
  - Settings' search for "silent" finds only sound settings.
- **`dumpsys notification` reports `hideSilentStatusBar=false`.** That is the state
  `NotificationManager.shouldHideSilentStatusBarIcons()` returns (SDK 37 source: "Returns whether
  the user wants silent notifications ... to appear in the status bar"). How One UI would set it,
  if at all, was not found.
- **With Icons chosen, the recording's icon showed in the status bar all day:** the heart with the
  heart rate in it, in screenshots from 18:31 onwards, with Do Not Disturb on.

So on this phone the icon goes only if the user hides every notification's icon (None) or shows a
dot instead (Dot); neither was tried.
