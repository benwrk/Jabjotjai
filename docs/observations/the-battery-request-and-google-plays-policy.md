# The battery request and Google Play's policy

What Google Play's policy and Android's documentation say, read on 2026-12-09, about three things: the
app's request to run unrestricted (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, decisions `0017`,
`0040`, `0041` and `0047`, `docs/spec.md` 0.11 item 5), its capture service's type, `connectedDevice`,
and what Play asks of a health app. It also covers how Android vitals counts the capture's wake lock.
Nothing was submitted to the Play Console, since the app is not published there, so no reviewer's
answer is known. This note is the reference for the backlog's "Check the battery request against
Google Play's policy before publishing there".

In short:

- **The request is allowed only where Doze or App Standby break the app's core function.** Play has
  no declaration for it. Its Device and Network Abuse policy gives an app "not eligible for
  allowlisting" that bypasses power management as an example of a violation, and Google decides what
  is eligible. Android's table of acceptable uses has no row that fits the app.
- **What the app shows of Doze argues against eligibility.** A night held with battery optimisation
  on, and Android's source keeps a foreground service's wake lock in Doze. What the exemption buys
  the app is recovery after a stop: the watchdog's exact alarm, its right to start the capture
  service from the background, and, on One UI, leaving the sleeping lists. Whether Play's review
  counts that as the core function is unconfirmed.
- **The list of apps, `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, needs no permission.** Android
  says "Most apps can invoke" it, and Play's policy does not restrict it. It puts the app on the
  same allowlist, and the allowlist is all the app checks.
- **The capture service's type fits Play's listed use case for `connectedDevice`.** Play would ask
  for a declaration with a description, the impact if the system defers or interrupts the service,
  and a video of the sensor being chosen and connected inside the app.
- **As a health app, it needs Play's Health apps declaration and a privacy policy.** The policy must
  be linked in the Play Console and inside the app, and the app has none. The store description
  needs Play's own disclaimer wording.
- **Android vitals counts the capture's wake lock.** Every recording over 2 hours is an excessive
  session. Since 1 March 2026, Play may keep such an app out of recommendations or warn on its
  listing. That is a matter of visibility, not a refusal.

## How it was looked at

The pages were read on 2026-12-09, as fetched (`curl`, and a fetching tool that renders the page to
text). The page's "Last updated" date is given where it shows one. Play's help pages show none,
only "©2026 Google". The quotes below are from the text the pages served on that day.

## The request to run unrestricted

### What Android's documentation says

**developer.android.com/training/monitoring-device-state/doze-standby**, "Last updated 2026-10-22
UTC", under "Support for other use cases":

- "Most apps can invoke an intent that contains the `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`."
- "Apps that satisfy an acceptable use case can instead invoke an intent that contains the
  `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` intent action to let the user add the app to the
  exemption list directly, without going to system settings."
- "Note: Google Play policies prohibit apps from requesting direct exemption from Power Management
  features—Doze and App Standby—in Android 6.0 and above unless the core function of the app is
  adversely affected."

Under "Acceptable use cases for exemption": "In general, your app doesn't meet these exceptions
unless Doze or App Standby breaks the core function of the app or there is a technical reason why
your app can't use FCM `RemoteNotification` messages." The rows other than messaging apps are these:

| Type | Use case | Exemption acceptable? |
| --- | --- | --- |
| Safety app. | Apps that keep their users and their families safe. | Acceptable |
| Task automation app. | App's core function is scheduling automated actions, such as for instant messaging, voice calling, or new photo management. | Acceptable |
| Peripheral device companion app. | App's core function is maintaining a persistent connection with the peripheral device for the purpose of providing the peripheral device internet access. | Acceptable |
| Peripheral device companion app. | App only needs to connect to a peripheral device periodically to sync, or only needs to connect to devices, such as wireless headphones, connected via standard Bluetooth profiles. | Not Acceptable |

**developer.android.com/reference/android/provider/Settings**, "Last updated 2026-12-04 UTC":

- `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`: "Ask the user to allow an app to ignore battery
  optimizations (that is, put them on the allowlist of apps shown by
  `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`). For an app to use this, it also must hold the
  `Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` permission." And: "most applications
  should *not* use this ... This is only for unusual applications that need to deeply control their
  own execution, at the potential expense of the user's battery life. Note that these applications
  greatly run the risk of showing to the user as high power consumers on their device."
- `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`: "Show screen for controlling which apps can ignore
  battery optimizations." Its entry names no permission.

**developer.android.com/docs/quality-guidelines/core-app-quality**, "Last updated 2026-12-02 UTC",
under Battery, T-Power_Management: "App properly supports power management features Doze and App
Standby. Apps can request a power maintenance exemption. See Support for other use cases in Optimize
for Doze and App Standby."

### What Play's policy says

**Device and Network Abuse**, support.google.com/googleplay/android-developer/answer/9888379:

- "Apps on Google Play must comply with the default Android system optimization requirements
  documented in the Core App Quality guidelines for Google Play."
- Under "Examples of common Device and Network Abuse violations": "Apps that are not eligible for
  allowlisting and attempt to bypass system power management." Both of its links lead to the Doze
  page above, "eligible for allowlisting" to its table (the anchor `#whitelisting-cases`, an older
  name for it).
- Under Key Considerations, "Don't": "Don't bypass System power management unless eligible."

**Permissions and APIs that Access Sensitive Information**,
support.google.com/googleplay/android-developer/answer/9888170: its sections cover restricted
permissions, SMS and call log, location, package visibility, accessibility, installing packages,
body sensors, Health Connect, VPN, exact alarms, full-screen intents, and age signals. **None covers
battery optimisation**, and no Play Console declaration for `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
was found on this page or elsewhere. There is nowhere to argue eligibility in advance.

**Lint**: the `BatteryLife` check warns that the permission "violates the Play Store Content Policy
regarding acceptable use cases" (AGP 9.5.3, decision `0017`).

**An old report**: commonsware.com/blog/2015/11/11/google-anti-trust-issues.html, posted 2015-11-11,
reports apps "banned for requesting the `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` permission in the
manifest", not for showing the dialog. It also says that "Google's opinion of what 'the core function
of the app' is that matters". This is one secondary report from 2015, and a search found nothing
newer either way. How Play's review treats the permission today is unconfirmed.

### Where the app stands against it

**No row of the table fits.** The app is not a messaging app, nor one that schedules automated
actions. It is not a safety app either: the README says it "is not intended to diagnose, treat or
monitor any medical condition". The acceptable companion-app row is for giving a peripheral
"internet access". The unacceptable one is for apps that connect "periodically to sync" or to
devices served by "standard Bluetooth profiles". The app keeps one connection open for the whole
recording, and takes the ECG through Polar's own measurement service
(`the-h10s-ecg-loses-whole-frames-while-connected.md`). So the general rule decides: whether "Doze or
App Standby breaks the core function of the app".

**Doze did not break capture on the test phone.** A recording of 7h01m held with battery
optimisation at its default, unplugged, with the screen off and Doze at `IDLE` for over three hours,
and it had no gap (decision `0040`, 2026-12-01). The Doze page lists "Ignores wake locks" among
Doze's restrictions, with no exception for a foreground service. That gap in the documentation is
why the source was read. In AOSP `android17-release`, read 2026-12-09,
`PowerManagerService.setWakeLockDisabledStateLocked`
(`frameworks/base/services/core/java/com/android/server/power/PowerManagerService.java`) disables a
partial wake lock in Doze only when three things hold:

- the app is on neither the power-save allowlist nor the temporary allowlist;
- its process exists;
- `state.mProcState > ActivityManager.PROCESS_STATE_BOUND_FOREGROUND_SERVICE`.

`FOREGROUND_SERVICE` is 4 and `BOUND_FOREGROUND_SERVICE` is 5
(`core/java/android/app/ProcessStateEnum.aidl`). So, in Android's source, a process running a
foreground service keeps its wake lock in Doze without the exemption. Whether every vendor's build
keeps this rule is unconfirmed; One UI kept it on the one night seen.

**What the exemption does buy the app is recovery from a stop:**

- **The watchdog's alarm is exact** only through the allowlist, since the app holds neither
  exact-alarm permission. Otherwise it fired 4 to about 9 minutes after the stop on the test phone,
  and fires later in Doze (`Watchdog.arm`, `docs/spec.md` 0.12 item 7).
- **The watchdog starts the capture service from the background only on the allowlist**
  (`Watchdog.mayStartCapture`). The documented exemption is "The user turns off battery
  optimizations for your app" (developer.android.com/develop/background-work/services/fgs/
  restrictions-bg-start, "Last updated 2026-12-04 UTC"). Without it, a stop the watchdog finds is
  said, with Resume, rather than resumed by itself.
- **On One UI, the request took the app out of Sleeping apps and Deep sleeping apps.** Each of those
  ended a recording. Unrestricted or Optimised on the app's own Battery page did the same (decision
  `0047`, test phone, 2026-12-01).

None of these is Doze or App Standby stopping a recording. The first two follow a stop made for some
other reason. The third is the vendor's battery management, which Play's note does not name. Whether
a reviewer would count losing them as "the core function of the app is adversely affected" is
unconfirmed: the policy does not say, and it gives no way to ask.

### The way that needs no permission

The Settings reference says the request puts the app "on the allowlist of apps shown by
`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`", and the Doze page says most apps can open that
screen. Nothing in Play's policy restricts it.

The app checks only whether it is on the list, not how it got there.
`PowerManager.isIgnoringBatteryOptimizations` decides whether the suggestion shows
(`BatteryOptimisation.kt`). `AlarmManager.canScheduleExactAlarms` decides the watchdog's exact alarm
and whether it may resume a recording. So everything the request gives the app is kept when the user
adds it to the list by hand. Two things are lost or not known:

- **The cost** is what decision `0017` rejected the list for: the user has to find the app in a long
  list and change it there.
- **Not seen**: what that screen shows on One UI 9, and whether being added there also takes the app
  out of Sleeping apps and Deep sleeping apps, as the request did. Both are unconfirmed.

## The capture service's type

The manifest declares `CaptureService` with `android:foregroundServiceType="connectedDevice"` and the
permission `FOREGROUND_SERVICE_CONNECTED_DEVICE`. Android requires at least one of a list of
conditions to be true for that type. One of them is being granted `BLUETOOTH_CONNECT`, which the app
asks for. The type's description is "Interactions with external devices that require a Bluetooth,
NFC, IR, USB, or network connection"
(developer.android.com/develop/background-work/services/fgs/service-types, "Last updated 2026-12-04
UTC"). The same page points apps that target Android 14 or later to Play's declaration.

**What Play asks**, from "Understanding foreground service and full-screen intent requirements",
support.google.com/googleplay/android-developer/answer/13392821. Apps targeting Android 14 and above
declare each type on the App content page. For each type:

- "Provide a description of the app functionality that is using each foreground service type."
- "Describe the user impact if: the task is deferred by the system (does not start immediately);
  and/or the task is interrupted by the system (paused and/or restarted)."
- "Include a link to a video demonstrating each foreground service feature. The video should
  demonstrate the steps the user needs to take in your app in order to trigger the feature."
- "Choose your specific use case for each foreground service type."

**Play's listed use case for the type.** For `TYPE_CONNECTED_DEVICE`, the use case is "Continuous
Data Transfer to an External Device": "Interactions with external devices including data transfer
that require a Bluetooth, NFC, IR, USB, or network connection. For example, wearable, baby monitor,
headset, car." The video must "Show the user pairing and connecting to an external device directly
inside the app. The video must show the in-app setup and subsequent device interaction, not system
settings." The page adds: "All foreground service types are subject to review."

**Play's conditions on the service.** The Device and Network Abuse policy (the same page as above)
allows a foreground service permission only if the use:

- "provides a feature that is beneficial to the user and relevant to the core functionality of the
  app";
- "is initiated by the user or is user perceptible (for example, audio from playing a song, cast
  media to another device, accurate and clear user notification, user request to upload a photo to
  the cloud)";
- "can be terminated or stopped by the user";
- "can't be interrupted or deferred by the system without causing a negative user experience or
  causing the user anticipated feature to not work as intended";
- "runs only for as long as necessary to complete the task".

**How the app meets them:**

- The sensor is chosen in the app's own picker, and a recording starts with New recording.
- The recording's notification shows throughout, and its Stop ends it.
- A deferral or interruption is a gap in the recording.
- The service runs for as long as the recording does.

The service is also started without a tap: after a restart of the device, after an update, and by
the watchdog. Each of those starts shows the same notification, which the policy's "user perceptible"
example covers.

**The `health` type is not the fit.** Play maps it to "Health Data Sync", for "apps in the fitness
category", with the examples "step counter, exercise tracker". Android requires
`HIGH_SAMPLING_RATE_SENSORS` or one of `BODY_SENSORS`, `READ_HEART_RATE`, `READ_SKIN_TEMPERATURE`,
`READ_OXYGEN_SATURATION` and `ACTIVITY_RECOGNITION`, and the app holds none of them. Android suggests
the companion device manager as an alternative for continuous transfer to an external device, with
"consider". The type itself does not need to change. Whether a reviewer accepts an overnight
recording under "Continuous Data Transfer to an External Device" is unconfirmed, though "wearable" is
its first example.

## As a health app

**Health Content and Services**, support.google.com/googleplay/android-developer/answer/16679511:

- "All developers must complete the Health apps declaration form on the App content page (Monitor &
  Improve >Policy > App content) in Play Console."
- "Your app must post a privacy policy link in the designated field within Play Console, and a
  privacy policy link or text within the app itself."
- "Apps that connect to external hardware or devices (e.g., blood glucose monitors) to perform their
  medical function, must clearly disclose these external hardware requirements in the app
  description. The app must not imply that it can function independently of the required external
  hardware."
- "Apps that are regulated because they are a medical device must be declared as such ... These apps
  will be identified as a “Medical Device” on Google Play. Apps that are regulated as a medical device
  must provide proof of approval, clearance or certification by the relevant authority upon request.
  Other health and medical apps must include a clear disclaimer in their app description indicating
  that the app is “not a medical device and does not diagnose, treat, cure, or prevent any medical
  condition.”"
- "Apps must also remind users to consult a healthcare professional for medical advice, diagnosis,
  or treatment."

**Provide information for the Health apps declaration form**,
support.google.com/googleplay/android-developer/answer/14738291:

- "All developers that have an app published on Google Play must complete the Health apps
  declaration", including apps without health features, since 31 August 2024.
- Its categories include **Activity and Fitness**, which mentions heart rate, and **Sleep
  Management**.
- They also include **Medical Device Apps**, which take in "any software interfacing with medical
  device hardware".

**Permissions and APIs that Access Sensitive Information**, under Body Sensor Permissions: "Access to
data from sensors that measure physical parameters of the body (such as heart rate, SpO₂, and skin
temperature) is considered personal and sensitive user data". The section's review applies to "requests
for android.permission.BODY_SENSORS and android.permission.BODY_SENSORS_BACKGROUND" and the granular
`health.*` permissions. The app requests none of these, since it reads an external sensor over
Bluetooth.

**Where the app stands:**

- **It has no privacy policy**, in the app or in the repository.
- **The README has a disclaimer, but not Play's wording.** It says "Not a medical device. Jabjotjai is
  not intended to diagnose, treat or monitor any medical condition". A store description would need
  Play's own phrase and the reminder to consult a healthcare professional.
- **Whether the app is regulated as a medical device in any market is unconfirmed.** That is a legal
  question, which the policy leaves to "the relevant authority".
- **Which category the declaration should name is a choice still to make.**

## Android vitals and the capture's wake lock

**developer.android.com/topic/performance/vitals/excessive-wakelock**, "Last updated 2026-12-01 UTC":

- "Android vitals reports partial wake lock use as excessive when all of the partial wake locks,
  added together, run for 2 or more hours in a 24-hour period. Android vitals tracks wake lock
  duration only if the wake lock is held when the app is in the background or is running a
  foreground service. Currently, Android vitals exempts wake locks created by audio, location, and
  JobScheduler user-initiated APIs from the wake lock calculation."
- "If excessive partial wake locks occur in more than 5% of app sessions across all devices in a
  28-day period, it can affect your app's visibility on Play."

**android-developers.googleblog.com/2025/11/raising-bar-on-battery-performance.html**, posted
2025-11-10:

- "Starting March 1, 2026, if your title does not meet this quality threshold, we may exclude the
  title from prominent discovery surfaces such as recommendations."
- "In some cases, we may display a warning on your store listing to indicate to users that your app
  may cause excessive battery drain."

The capture service holds the partial wake lock `Jabjotjai:capture` for as long as a segment is
captured (`CaptureService`), while running a foreground service. A `connectedDevice` service is not
among the exemptions. So every recording over 2 hours is an excessive session, and an app used mostly
for overnight recordings would cross the 5% line.

Whether capture needs its own wake lock is untried. Android's page on identifying wake locks says
"The platform Bluetooth APIs mainly hold kernel wake locks while Bluetooth actions occur, which are
not attributable to the application"
(developer.android.com/develop/background-work/background-tasks/awake/wakelock/identify-wls, "Last
updated 2026-12-08 UTC"). Whether frames would still arrive and be written on time without the app's
own lock is not known. That is a lead, not a finding.

## Not done

- **Nothing was submitted to the Play Console**, so no review's answer is known for the request or
  for the `connectedDevice` declaration.
- **`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` was not opened on the test phone.**
- **Some Play pages were not read**: the Data safety section's rules, the User Data policy in full,
  and "Health app categories and additional information".
