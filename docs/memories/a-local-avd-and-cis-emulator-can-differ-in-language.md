# A local AVD and CI's emulator can differ in language

A local AVD set to British English and a 24-hour clock runs the app in them. CI's emulator is US
English, which writes a day differently: "Mon, 12/28/26" where British English writes
"Mon, 28/12/2026" (`ViewingBarTest`, `BRITISH`). A test that reads text the app formats, or lays out
around it, can pass on one and fail on the other.

CI run 48642690051 failed `ViewingBarTest.theDayAndTimeBreakBetweenThemAndNowhereElse`
and `ViewingBarTest.theBarsGoBesideACameraInTheMiddleWithNothingUnderIt` on its API 36 emulator, both of
which had passed in local runs on such an AVD. Each found the viewer's day by looking for "2026", which US English's
short date leaves out, and at a text size of 2.0 the shorter day fitted beside the camera. Commit
`2c384f0d` lays the bar out in British English whatever the device's language, and CI run 48647615576
passed.

So, before trusting a local pass of a test that depends on language or the clock:

- **Pin them in the test** where it can: the language with a configuration context, as
  `ViewingBarTest`'s `BRITISH` and `RecordingDatesTest`'s `inLanguage` do, and the clock with
  `settings put system time_12_24`, put back afterwards, as `MonitorTopBarTest` and
  `RecordingDatesTest` do.
- **Otherwise run it in both**: in the language and clock the local AVD has, and in US English, as
  CI's emulator is.
