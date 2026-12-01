# The monitor at larger text sizes

How the monitor and the viewer lay out at the default and the largest text size. The reference for
the backlog's "Fit the monitor at the default text size and larger", from which it moved on
2026-12-01.

The test phone (Galaxy S25, Android 17, One UI 9) runs at a font scale of 0.8 and a display density
of 420, so 411 dp across in portrait (`adb shell settings get system font_scale` and `wm density`,
2026-11-28).

## The top bar on an emulator, 2026-11-30

A fixed 600 dp used to choose one row for the top bar, and the last parts of a row were measured
last, so on an emulator in US English at the default text size (Medium Phone, Android 37,
portrait) the viewer's lock was left 16 px wide, and in `MonitorTopBarTest` the same layout left
Stop 0 dp wide at 411 and 650 dp. The bar has since taken one row only where its parts fit,
measured, giving the warnings, Stop and the lock their room before the sensor and the clock, whose
text wraps when short of it (`planTopBar`).

## On the test phone, 2026-12-01

Seen at 20:03 to 20:07, with the app in US English (`cmd locale set-app-locales`) and battery
optimisation on, at font scale 1.0 and at 2.0, the largest Font size offers (its steps are 0.8,
0.9, 1.0, 1.08, 1.15, 1.3, 1.5, 1.7 and 2.0), from screenshots, which are not kept in the
repository. The beep could not be made to fail from outside the app. Stop and the lock were whole
in every view.

- **At 1.0 nearly everything fits.**
  - In portrait the clock wraps to two lines, date over time, as meant.
  - The bottom bar drops the beep's volume slider in portrait, keeping only the mute icon.
  - In landscape the heart-rate row's "70" sits on its trace, in the monitor and the viewer.
- **At 2.0, in portrait, the monitor:**
  - The clock wraps a few characters a line, "12/", "1/2", "6", "20:", "03:", "45", seven lines
    with the battery.
  - The ECG label wraps onto the trace and the calibration pulse.
  - The accelerometer row is a sliver, its trace drawn through its label.
  - The heart-rate row's "100" and "60" are drawn over each other, with no room for its trend.
  - "1×" wraps to two lines, and the bottom bar loses the volume slider and the display settings'
    cog.
- **At 2.0, in landscape:** the clock fits on one line. The ECG label overlaps its trace, and the
  accelerometer and heart-rate rows are cut to slivers whose labels are clipped, unreadable. The
  heart-rate row's axis shows "60" above "100", or "70" above "110" in the viewer.
- **The viewer at 2.0 in portrait:**
  - Its title is cut to "Back Viewing Dec 1,".
  - The clock wraps "20:06:3" over "6".
  - The accelerometer label's last word is clipped.

From the code, not seen: the calibration pulse keeps below the label by `LABEL_SPACE = 20.dp`, but
the label is 11 sp text on a 16 sp line with 2 dp of padding, so from a font scale of about 1.15
the pulse's top passes the label's bottom.
