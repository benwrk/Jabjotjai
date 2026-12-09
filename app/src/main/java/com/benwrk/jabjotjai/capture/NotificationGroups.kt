package com.benwrk.jabjotjai.capture

import android.app.Notification
import android.os.Build

/**
 * Before Android 16 QPR2 (API 36.1), puts the notification posted under [id] in a group of its own, with
 * no summary, so that the operating system never groups the app's notifications under a summary of its
 * own as one is posted (decision `0131`).
 *
 * Before Android 16, the system groups an app's notifications that are in no group of the app's once two
 * show, under a summary it posts, and leaves alone any that is in one (`GroupHelper.onNotificationPosted`:
 * `sbn.isAppGroup()`, AOSP android13-release to android15-release, read 2026-12-10). The status bar shows
 * a group's summary's icon in place of its notifications' (`NotificationIconAreaController
 * .updateIconsForLayout`, `GroupEntry.getRepresentativeEntry`, android14-release;
 * `ActiveNotificationsInteractor.topLevelRepresentativeNotifications`, android15-release), and that
 * summary's icon was not the recording's heart: on Android 14 it is the icon of the notification whose
 * post made the group, a notice's; on Android 15 the icon the notifications shared when the system last
 * looked at them, which for the recording's notification is the one it was first posted with, before any
 * heart rate; on Android 13 the heart as it was when the group was made, its number no longer changing
 * (`NotificationManagerService.createAutoGroupSummary`, `GroupHelper.getAutobundledSummaryAttributes`, same
 * branches). A group the app names but posts no summary for is shown as its notifications, each with its
 * own icon (`ShadeListBuilder.pruneIncompleteGroups`, SystemUI, same branches). Seen on emulators of API 33
 * to 35 on 2026-12-10.
 *
 * On Android 16's first release the system also grouped a notice posted while another showed, as it was
 * posted, and marked it silent, so it was not heard (`NotificationManagerService.addAutogroupKeyLocked`,
 * android16-release; seen on the API 36 image `BE2A.250530.026.D1`). It leaves a notification in a group of
 * the app's to the end of the post, and groups it with the others 3 s later, when it has sounded
 * (`GroupHelper.onNotificationPostedWithDelay`, `NotificationManagerService.DELAY_FORCE_REGROUP_TIME`,
 * android16-release; seen on the same image). QPR1 reports API 36.0 as the first release does, so it is
 * treated the same. From 36.1 the system marks silent only what it groups out of the app's own groups
 * (commit `831d5dc`, android17-release), so there the notifications are posted in none, as before.
 */
fun Notification.Builder.inAGroupOfItsOwn(id: Int): Notification.Builder {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) return this
    return setGroup("notification-$id")
}
