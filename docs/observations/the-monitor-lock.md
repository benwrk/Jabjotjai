# The monitor lock on the test phone and an emulator

How the lock against stray touches (`docs/spec.md` 0.8 item 10) behaved, and the device makers'
gestures and notices that shaped it. Moved here from the backlog on 2026-12-01; what is written
below was seen on the dates it gives.

The lock against stray touches (`docs/spec.md` 0.8 item 10) was tried on the test phone over adb
on 2026-11-28, in both orientations: locked, taps on Stop and the cog, Back, slides in from either
side edge and a single slide up from the bottom edge all did nothing; two slides up in quick
succession went home and the monitor was still locked on return; a touch darkened the monitor and
showed the track, the ring and the hint for three seconds; a slide let go short sprang back; a
slide down from the lock, or from just below it, into the ring unlocked; and with dimming chosen
the display went to a tenth of full brightness (`dumpsys display`, `Display Brightness=0.1`) and
back on unlocking.

Three findings shaped it, as the code's comments record. A slide from the top bar's corner towards
the middle opened the app as a pop-up window instead, a device maker's corner gesture that
excluding the spot from the back gesture did not stop (One UI 9), while slides straight down did
not, so the lock slides straight down. A slide starting in the top edge's gesture area was once
taken to show the status bar, so a finger may take the lock just below it. App pinning worked (the
operating system asked "App is pinned", and unlocking unpinned it), but the owner chose hiding the
navigation instead, as games do, so leaving takes two slides and no question.

On stock Android the first lock brings up the operating system's one-time "Viewing full screen"
notice, "To exit, swipe down from the top of your screen", over the top of the monitor, since the
navigation is hidden; until it is dismissed with "Got it", a slide from the lock lands on the
notice (an API 37 emulator, 2026-11-30; its window is `ImmersiveModeConfirmation` in
`dumpsys window`). One UI 9 did not show it on the test phone.
